package com.chessking.app.online

import com.chessking.app.chess.Color
import com.chessking.app.chess.Move
import com.chessking.app.chess.parseMove
import com.chessking.app.data.ViewMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed interface OnlineEvent {
    data object Waiting : OnlineEvent
    data object Reconnecting : OnlineEvent

    /** The complete match, sent when it starts and again after every reconnect. */
    data class MatchState(
        val gameId: String,
        val color: Color,
        val whiteTimeMs: Long,
        val blackTimeMs: Long,
        val stake: Int,
        val opponent: String,
        val opponentRating: Int,
        val opponentCountry: String?,
        val opponentConnected: Boolean,
        val drawOffered: Boolean,
        val viewMode: ViewMode?,
        val moves: List<Move>,
    ) : OnlineEvent
    data class MoveReceived(val move: Move, val whiteTimeMs: Long, val blackTimeMs: Long) : OnlineEvent
    data class MoveAccepted(val whiteTimeMs: Long, val blackTimeMs: Long) : OnlineEvent
    data class GameFinished(
        val winner: Color?,
        val reason: String,
        val tokenChange: Int,
        val balance: Int,
        /** Null when the match did not count for rating. */
        val ratingChange: Int?,
        val rating: Int,
    ) : OnlineEvent
    data class OpponentConnection(val connected: Boolean) : OnlineEvent
    data object DrawOffered : OnlineEvent
    data object DrawDeclined : OnlineEvent
    data class Notice(val message: String) : OnlineEvent

    /** The connection is over and will not be retried. */
    data class Closed(val message: String) : OnlineEvent
    data class ViewChangeRequested(val requestedBy: Color, val mode: ViewMode, val expiresAtMs: Long) : OnlineEvent
    data class ViewModeChanged(val mode: ViewMode) : OnlineEvent
    data object ViewChangeDeclined : OnlineEvent
    data object ViewChangeExpired : OnlineEvent
}

/**
 * Connection to one online match. It reconnects by itself, because the server
 * holds a dropped player's place for a minute. [scope] must run on the main
 * thread; all state and every event stay on it.
 */
class OnlineClient(
    private val scope: CoroutineScope,
    private val onEvent: (OnlineEvent) -> Unit,
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .pingInterval(10, TimeUnit.SECONDS)
        .build()
    private var socket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var failures = 0
    private var token = ""
    private var joinRequest: JSONObject? = null
    private var gameId: String? = null

    fun join(token: String, timeMs: Long, incrementMs: Long, stake: Int) {
        disconnect()
        this.token = token
        joinRequest = JSONObject()
            .put("type", "join")
            .put("timeMs", timeMs)
            .put("incrementMs", incrementMs)
            .put("stake", stake)
        open()
    }

    fun resume(token: String, gameId: String) {
        disconnect()
        this.token = token
        this.gameId = gameId
        open()
    }

    fun disconnect() {
        reconnectJob?.cancel()
        socket?.close(1000, null)
        socket = null
        failures = 0
        joinRequest = null
        gameId = null
    }

    fun sendMove(move: Move) = send("move") { put("move", move.coordinateNotation) }
    fun resign() = send("resign")
    fun claimDraw() = send("claim_draw")
    fun offerDraw() = send("offer_draw")
    fun respondDraw(accepted: Boolean) = send("respond_draw") { put("accepted", accepted) }
    fun requestViewChange(mode: ViewMode) = send("view_change_request") { put("mode", mode.toServerValue()) }
    fun respondViewChange(accepted: Boolean) = send("view_change_response") { put("accepted", accepted) }

    private fun send(type: String, fill: JSONObject.() -> Unit = {}) {
        val id = gameId ?: return
        socket?.send(JSONObject().put("type", type).put("gameId", id).apply(fill).toString())
    }

    private fun open() {
        val request = Request.Builder()
            .url(ServerConfig.socketUrl)
            .header("Authorization", "Bearer $token")
            .build()
        socket = http.newWebSocket(request, object : WebSocketListener() {
            // Events from a socket that has since been replaced are dropped.
            private fun onMain(webSocket: WebSocket, action: () -> Unit) {
                scope.launch { if (webSocket === socket) action() }
            }

            override fun onOpen(webSocket: WebSocket, response: Response) = onMain(webSocket) {
                failures = 0
                val id = gameId
                val hello = if (id != null) JSONObject().put("type", "resume").put("gameId", id) else joinRequest
                webSocket.send(hello.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) = onMain(webSocket) {
                val event = runCatching { parseEvent(JSONObject(text)) }.getOrNull() ?: return@onMain
                when (event) {
                    is OnlineEvent.MatchState -> gameId = event.gameId
                    is OnlineEvent.GameFinished, is OnlineEvent.Closed -> disconnect()
                    else -> Unit
                }
                onEvent(event)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, null)
                onMain(webSocket) {
                    if (code in 4000..4999) fail(reason) else retry()
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val status = response?.code
                onMain(webSocket) {
                    if (status == 401) fail("Your session has expired. Please sign in again") else retry()
                }
            }
        })
    }

    private fun fail(message: String) {
        disconnect()
        onEvent(OnlineEvent.Closed(message))
    }

    private fun retry() {
        socket = null
        failures++
        if (failures > MAX_FAILURES) {
            fail("Can't reach Chess King. Check your connection and try again")
            return
        }
        onEvent(OnlineEvent.Reconnecting)
        reconnectJob = scope.launch {
            delay(minOf(failures * 1000L, 5000L))
            open()
        }
    }

    private fun parseEvent(json: JSONObject): OnlineEvent? = when (json.getString("type")) {
        "waiting" -> OnlineEvent.Waiting
        "matched", "sync" -> OnlineEvent.MatchState(
            gameId = json.getString("gameId"),
            color = requireNotNull(parseColor(json.getString("color"))),
            whiteTimeMs = json.getLong("whiteTimeMs"),
            blackTimeMs = json.getLong("blackTimeMs"),
            stake = json.getInt("stake"),
            opponent = json.getString("opponent"),
            opponentRating = json.getInt("opponentRating"),
            opponentCountry = if (json.isNull("opponentCountry")) null else json.getString("opponentCountry"),
            opponentConnected = json.getBoolean("opponentConnected"),
            drawOffered = json.getBoolean("drawOffered"),
            viewMode = if (json.isNull("viewMode")) null else parseViewMode(json, "viewMode"),
            moves = json.getJSONArray("moves").let { list -> List(list.length()) { parseMove(list.getString(it)) } },
        )
        "move" -> OnlineEvent.MoveReceived(
            move = parseMove(json.getString("move")),
            whiteTimeMs = json.getLong("whiteTimeMs"),
            blackTimeMs = json.getLong("blackTimeMs"),
        )
        "accepted" -> OnlineEvent.MoveAccepted(json.getLong("whiteTimeMs"), json.getLong("blackTimeMs"))
        "finished" -> OnlineEvent.GameFinished(
            winner = parseColor(json.optString("winner")),
            reason = json.getString("reason"),
            tokenChange = json.getInt("tokenChange"),
            balance = json.getInt("balance"),
            ratingChange = if (json.isNull("ratingChange")) null else json.getInt("ratingChange"),
            rating = json.getInt("rating"),
        )
        "opponent_disconnected" -> OnlineEvent.OpponentConnection(false)
        "opponent_reconnected" -> OnlineEvent.OpponentConnection(true)
        "draw_offered" -> OnlineEvent.DrawOffered
        "draw_declined" -> OnlineEvent.DrawDeclined
        "error" -> {
            val message = json.optString("message", "Online game error")
            when (json.optString("code")) {
                "insufficient_tokens", "invalid_stake", "match_not_found" -> OnlineEvent.Closed(message)
                else -> OnlineEvent.Notice(message)
            }
        }
        "view_change_request" -> OnlineEvent.ViewChangeRequested(
            requestedBy = requireNotNull(parseColor(json.getString("requestedBy"))),
            mode = parseViewMode(json, "mode"),
            expiresAtMs = json.getLong("expiresAtMs"),
        )
        "view_mode_changed" -> OnlineEvent.ViewModeChanged(parseViewMode(json, "mode"))
        "view_change_declined" -> OnlineEvent.ViewChangeDeclined
        "view_change_expired" -> OnlineEvent.ViewChangeExpired
        else -> null // Sent by a newer server; safe to ignore.
    }

    private fun parseColor(value: String): Color? = when (value) {
        "white" -> Color.WHITE
        "black" -> Color.BLACK
        else -> null
    }

    private fun parseViewMode(json: JSONObject, key: String) = ViewMode.fromServerValue(json.optString(key))

    private companion object {
        const val MAX_FAILURES = 14 // About a minute, the server's grace period.
    }
}
