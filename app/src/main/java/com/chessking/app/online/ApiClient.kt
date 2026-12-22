package com.chessking.app.online

import com.chessking.app.BuildConfig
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
    val activeMatch: ActiveMatch? = null,
)

data class LeaderboardEntry(
    val username: String,
    val balance: Int,
    val wins: Int,
    val losses: Int,
    val draws: Int,
    val isYou: Boolean,
)

enum class MatchResult { WIN, LOSS, DRAW, ABORTED }

data class MatchRecord(
    val id: String,
    val opponent: String,
    val result: MatchResult,
    val reason: String,
    val stake: Int,
    val tokenChange: Int,
    val endedAt: Long,
)

data class Session(val token: String, val user: UserProfile)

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

    suspend fun register(username: String, password: String): Session =
        parseSession(call("POST", "/v1/register", body = credentials(username, password)))

    suspend fun login(username: String, password: String): Session =
        parseSession(call("POST", "/v1/login", body = credentials(username, password)))

    suspend fun logout(token: String) {
        call("POST", "/v1/logout", token, JSONObject())
    }

    suspend fun me(token: String): UserProfile = parseUser(call("GET", "/v1/me", token))

    suspend fun leaderboard(token: String): List<LeaderboardEntry> =
        call("GET", "/v1/leaderboard", token).getJSONArray("players").mapObjects {
            LeaderboardEntry(
                username = it.getString("username"),
                balance = it.getInt("balance"),
                wins = it.getInt("wins"),
                losses = it.getInt("losses"),
                draws = it.getInt("draws"),
                isYou = it.getBoolean("isYou"),
            )
        }

    suspend fun history(token: String): List<MatchRecord> =
        call("GET", "/v1/history", token).getJSONArray("matches").mapObjects {
            MatchRecord(
                id = it.getString("id"),
                opponent = it.getString("opponent"),
                result = MatchResult.valueOf(it.getString("result").uppercase()),
                reason = it.getString("reason"),
                stake = it.getInt("stake"),
                tokenChange = it.getInt("tokenChange"),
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
        Session(json.getString("token"), parseUser(json.getJSONObject("user")))

    private fun parseUser(json: JSONObject) = UserProfile(
        username = json.getString("username"),
        balance = json.getInt("balance"),
        wins = json.getInt("wins"),
        losses = json.getInt("losses"),
        draws = json.getInt("draws"),
        activeMatch = json.optJSONObject("activeMatch")?.let { ActiveMatch(it.getString("id"), it.getInt("stake")) },
    )

    private fun <T> JSONArray.mapObjects(transform: (JSONObject) -> T): List<T> =
        (0 until length()).map { transform(getJSONObject(it)) }
}
