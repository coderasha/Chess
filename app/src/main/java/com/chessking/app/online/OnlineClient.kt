package com.chessking.app.online

import com.chessking.app.chess.Color
import com.chessking.app.chess.Move
import com.chessking.app.chess.PieceType
import com.chessking.app.chess.parseSquare
import com.chessking.app.data.ViewMode
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed interface OnlineEvent {
    data object Waiting : OnlineEvent
    data class Matched(
        val gameId: String,
        val color: Color,
        val whiteTimeMs: Long,
        val blackTimeMs: Long,
    ) : OnlineEvent
    data class MoveReceived(
        val move: Move,
        val whiteTimeMs: Long,
        val blackTimeMs: Long,
    ) : OnlineEvent
    data class MoveAccepted(
        val whiteTimeMs: Long,
        val blackTimeMs: Long,
    ) : OnlineEvent
    data class GameFinished(val winner: Color?, val reason: String) : OnlineEvent
    data class Failed(val message: String) : OnlineEvent
    data class ViewChangeRequested(
        val requestedBy: Color,
        val mode: ViewMode,
        val expiresAtMs: Long,
    ) : OnlineEvent
    data class ViewModeChanged(
        val mode: ViewMode,
    ) : OnlineEvent
    data class ViewChangeDeclined(
        val mode: ViewMode,
    ) : OnlineEvent
    data class ViewChangeExpired(
        val mode: ViewMode,
    ) : OnlineEvent
}

class OnlineClient {
    private val http = OkHttpClient.Builder()
        .pingInterval(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
    private val playerId = UUID.randomUUID().toString()
    private var socket: WebSocket? = null
    private var gameId: String? = null

    fun connect(
        serverUrl: String,
        timeMs: Long,
        incrementMs: Long = 0,
        onEvent: (OnlineEvent) -> Unit,
    ) {
        disconnect()
        val uri = runCatching { URI(serverUrl) }.getOrNull()
        val localHosts = setOf("10.0.2.2", "127.0.0.1", "localhost")
        val isSecure = uri?.scheme == "wss"
        val isLocalDevelopment = uri?.scheme == "ws" && uri.host in localHosts
        if (!isSecure && !isLocalDevelopment) {
            onEvent(OnlineEvent.Failed("Use wss://, or ws://10.0.2.2 for local development"))
            return
        }
        val request = Request.Builder().url(serverUrl).build()
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(
                    JSONObject()
                        .put("type", "join")
                        .put("playerId", playerId)
                        .put("timeMs", timeMs)
                        .put("incrementMs", incrementMs)
                        .toString(),
                )
                onEvent(OnlineEvent.Waiting)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching { parseEvent(JSONObject(text)) }
                    .onSuccess { event ->
                        if (event is OnlineEvent.Matched) gameId = event.gameId
                        onEvent(event)
                    }
                    .onFailure { onEvent(OnlineEvent.Failed("Invalid server response")) }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                onEvent(OnlineEvent.Failed(t.message ?: "Could not reach the Chess King server"))
            }
        })
    }

    fun sendMove(move: Move) {
        val id = gameId ?: return
        socket?.send(
            JSONObject()
                .put("type", "move")
                .put("gameId", id)
                .put("move", move.coordinateNotation)
                .toString(),
        )
    }

    fun resign() {
        val id = gameId ?: return
        socket?.send(JSONObject().put("type", "resign").put("gameId", id).toString())
    }

    fun claimDraw() {
        val id = gameId ?: return
        socket?.send(JSONObject().put("type", "claim_draw").put("gameId", id).toString())
    }

    fun disconnect() {
        socket?.close(1000, "Client closed")
        socket = null
        gameId = null
    }

    fun requestViewChange(mode: ViewMode) {
        val id = gameId ?: return
        socket?.send(
            JSONObject()
                .put("type", "view_change_request")
                .put("gameId", id)
                .put("mode", mode.toServerValue())
                .toString(),
        )
    }

    fun respondViewChange(accepted: Boolean) {
        val id = gameId ?: return
        socket?.send(
            JSONObject()
                .put("type", "view_change_response")
                .put("gameId", id)
                .put("accepted", accepted)
                .toString(),
        )
    }

    private fun parseEvent(json: JSONObject): OnlineEvent = when (json.getString("type")) {
        "waiting" -> OnlineEvent.Waiting
        "matched" -> OnlineEvent.Matched(
            gameId = json.getString("gameId"),
            color = if (json.getString("color") == "white") Color.WHITE else Color.BLACK,
            whiteTimeMs = json.getLong("whiteTimeMs"),
            blackTimeMs = json.getLong("blackTimeMs"),
        )
        "move" -> OnlineEvent.MoveReceived(
            move = parseMove(json.getString("move")),
            whiteTimeMs = json.getLong("whiteTimeMs"),
            blackTimeMs = json.getLong("blackTimeMs"),
        )
        "accepted" -> OnlineEvent.MoveAccepted(
            whiteTimeMs = json.getLong("whiteTimeMs"),
            blackTimeMs = json.getLong("blackTimeMs"),
        )
        "finished" -> OnlineEvent.GameFinished(
            winner = when (json.optString("winner")) {
                "white" -> Color.WHITE
                "black" -> Color.BLACK
                else -> null
            },
            reason = json.optString("reason", "Game finished"),
        )
        "error" -> OnlineEvent.Failed(json.optString("message", "Online game error"))
        "view_change_request" -> OnlineEvent.ViewChangeRequested(
            requestedBy = if (json.optString("requestedBy") == "white") Color.WHITE else Color.BLACK,
            mode = ViewMode.fromServerValue(json.optString("mode", "2d")),
            expiresAtMs = json.optLong("expiresAtMs", System.currentTimeMillis() + 15_000L),
        )
        "view_mode_changed" -> OnlineEvent.ViewModeChanged(
            mode = ViewMode.fromServerValue(json.optString("mode", "2d")),
        )
        "view_change_declined" -> OnlineEvent.ViewChangeDeclined(
            mode = ViewMode.fromServerValue(json.optString("mode", "2d")),
        )
        "view_change_expired" -> OnlineEvent.ViewChangeExpired(
            mode = ViewMode.fromServerValue(json.optString("mode", "2d")),
        )
        else -> error("Unknown message")
    }

    private fun parseMove(notation: String): Move {
        val promotion = notation.getOrNull(4)?.let {
            when (it.lowercaseChar()) {
                'q' -> PieceType.QUEEN
                'r' -> PieceType.ROOK
                'b' -> PieceType.BISHOP
                'n' -> PieceType.KNIGHT
                else -> null
            }
        }
        return Move(
            from = parseSquare(notation.substring(0, 2)),
            to = parseSquare(notation.substring(2, 4)),
            promotion = promotion,
        )
    }
}
