package com.chessking.app.online

import com.chessking.app.BuildConfig
import com.chessking.app.chess.Color
import com.chessking.app.chess.Move
import com.chessking.app.chess.parseMove
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit

const val WELCOME_TOKENS = 1000

/** Must match STAKES in server/src/store.js, which has the final say. */
val STAKES = listOf(0, 50, 100, 250, 500, 1000)

data class ActiveMatch(val id: String, val stake: Int)

data class UserProfile(
    val username: String,
    val balance: Int,
    val wins: Int,
    val losses: Int,
    val draws: Int,
    val rating: Int,
    /** True until enough games have been played for the rating to be reliable. */
    val provisional: Boolean,
    val country: String?,
    val dailyBonus: Int = 0,
    /** Device time at which the next daily bonus opens; null until the server has said. */
    val nextBonusAt: Long? = null,
    val activeMatch: ActiveMatch? = null,
)

data class LeaderboardEntry(
    val username: String,
    val balance: Int,
    val wins: Int,
    val losses: Int,
    val draws: Int,
    val rating: Int,
    val country: String?,
    val isYou: Boolean,
)

enum class Ranking(val label: String) { RATING("Rating"), TOKENS("Tokens") }

enum class MatchResult(val label: String) { WIN("Won"), LOSS("Lost"), DRAW("Drawn"), ABORTED("Cancelled") }

data class MatchRecord(
    val id: String,
    val opponent: String,
    val opponentCountry: String?,
    val color: Color,
    val result: MatchResult,
    val reason: String,
    val stake: Int,
    val tokenChange: Int,
    val ratingChange: Int?,
    val moves: List<Move>,
    val endedAt: Long,
)

/** [recoveryCode] is the only copy; the server keeps just its hash. */
data class Session(val token: String, val user: UserProfile, val recoveryCode: String?)

class ApiException(val status: Int, message: String) : IOException(message)

/** The server address compiled into this build. */
object ServerConfig {
    private val localHosts = setOf("10.0.2.2", "127.0.0.1", "localhost")

    val httpUrl: String = BuildConfig.ONLINE_SERVER_URL.trim().trimEnd('/')
        .replaceFirst(Regex("^ws"), "http")
    val socketUrl: String = httpUrl.replaceFirst(Regex("^http"), "ws") + "/v1/play"

    /** Passwords and session tokens may only travel unencrypted to a local development server. */
    val isAvailable: Boolean = runCatching { URI(httpUrl) }.getOrNull()?.let { uri ->
        uri.host != null && (uri.scheme == "https" || (uri.scheme == "http" && uri.host in localHosts))
    } ?: false
}

class ApiClient {
    private val http = OkHttpClient.Builder()
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun register(username: String, password: String, country: String?): Session =
        parseSession(call("POST", "/v1/register", body = credentials(username, password).put("country", country ?: JSONObject.NULL)))

    suspend fun login(username: String, password: String): Session =
        parseSession(call("POST", "/v1/login", body = credentials(username, password)))

    suspend fun recover(username: String, recoveryCode: String, password: String): Session =
        parseSession(call("POST", "/v1/recover", body = credentials(username, password).put("recoveryCode", recoveryCode)))

    suspend fun newRecoveryCode(token: String, password: String): String =
        call("POST", "/v1/recovery-code", token, JSONObject().put("password", password)).getString("recoveryCode")

    suspend fun setCountry(token: String, country: String?): UserProfile =
        parseUser(call("POST", "/v1/country", token, JSONObject().put("country", country ?: JSONObject.NULL)))

    suspend fun claimDailyBonus(token: String): UserProfile =
        parseUser(call("POST", "/v1/daily-bonus", token, JSONObject()))

    suspend fun logout(token: String) {
        call("POST", "/v1/logout", token, JSONObject())
    }

    suspend fun me(token: String): UserProfile = parseUser(call("GET", "/v1/me", token))

    suspend fun leaderboard(token: String, by: Ranking): List<LeaderboardEntry> =
        call("GET", "/v1/leaderboard?by=${by.name.lowercase()}", token).getJSONArray("players").mapObjects {
            LeaderboardEntry(
                username = it.getString("username"),
                balance = it.getInt("balance"),
                wins = it.getInt("wins"),
                losses = it.getInt("losses"),
                draws = it.getInt("draws"),
                rating = it.getInt("rating"),
                country = it.stringOrNull("country"),
                isYou = it.getBoolean("isYou"),
            )
        }

    suspend fun history(token: String): List<MatchRecord> =
        call("GET", "/v1/history", token).getJSONArray("matches").mapObjects {
            MatchRecord(
                id = it.getString("id"),
                opponent = it.getString("opponent"),
                opponentCountry = it.stringOrNull("opponentCountry"),
                color = if (it.getString("color") == "white") Color.WHITE else Color.BLACK,
                result = MatchResult.valueOf(it.getString("result").uppercase()),
                reason = it.getString("reason"),
                stake = it.getInt("stake"),
                tokenChange = it.getInt("tokenChange"),
                ratingChange = if (it.isNull("ratingChange")) null else it.getInt("ratingChange"),
                moves = it.getJSONArray("moves").let { list -> List(list.length()) { i -> parseMove(list.getString(i)) } },
                endedAt = it.getLong("endedAt"),
            )
        }

    suspend fun deleteAccount(token: String, password: String) {
        call("POST", "/v1/delete-account", token, JSONObject().put("password", password))
    }

    private suspend fun call(
        method: String,
        path: String,
        token: String? = null,
        body: JSONObject? = null,
    ): JSONObject = withContext(Dispatchers.IO) {
        if (!ServerConfig.isAvailable) throw IOException("Online play is not available in this version")
        val request = Request.Builder()
            .url(ServerConfig.httpUrl + path)
            .method(method, body?.toString()?.toRequestBody("application/json".toMediaType()))
            .apply { if (token != null) header("Authorization", "Bearer $token") }
            .build()
        val (status, text) = try {
            http.newCall(request).execute().use { it.code to it.body?.string().orEmpty() }
        } catch (_: IOException) {
            throw IOException("Can't reach Chess King. Check your connection and try again")
        }
        val json = runCatching { JSONObject(text) }.getOrNull()
        if (status !in 200..299 || json == null) {
            throw ApiException(status, json?.optString("message")?.ifBlank { null } ?: "Something went wrong. Please try again")
        }
        json
    }

    private fun credentials(username: String, password: String) =
        JSONObject().put("username", username).put("password", password)

    private fun parseSession(json: JSONObject) =
        Session(json.getString("token"), parseUser(json.getJSONObject("user")), json.stringOrNull("recoveryCode"))

    private fun parseUser(json: JSONObject) = UserProfile(
        username = json.getString("username"),
        balance = json.getInt("balance"),
        wins = json.getInt("wins"),
        losses = json.getInt("losses"),
        draws = json.getInt("draws"),
        rating = json.getInt("rating"),
        provisional = json.getBoolean("provisional"),
        country = json.stringOrNull("country"),
        dailyBonus = json.getInt("dailyBonus"),
        nextBonusAt = System.currentTimeMillis() + json.getLong("dailyBonusInMs"),
        activeMatch = json.optJSONObject("activeMatch")?.let { ActiveMatch(it.getString("id"), it.getInt("stake")) },
    )

    private fun JSONObject.stringOrNull(key: String): String? =
        if (isNull(key)) null else getString(key)

    private fun <T> JSONArray.mapObjects(transform: (JSONObject) -> T): List<T> =
        (0 until length()).map { transform(getJSONObject(it)) }
}
