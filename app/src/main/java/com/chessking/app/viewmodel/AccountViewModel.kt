package com.chessking.app.viewmodel

import android.app.Application
import android.content.Context
import android.telephony.TelephonyManager
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chessking.app.data.ViewMode
import com.chessking.app.data.boardSkins
import com.chessking.app.online.ApiClient
import com.chessking.app.online.ApiException
import com.chessking.app.online.LeaderboardEntry
import com.chessking.app.online.MatchRecord
import com.chessking.app.online.Ranking
import com.chessking.app.online.Session
import com.chessking.app.online.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.Locale

data class AccountUiState(
    val user: UserProfile? = null,
    val isBusy: Boolean = false,
    val formError: String? = null,
    val showWelcome: Boolean = false,
    /** Shown once; only its hash exists anywhere else. */
    val recoveryCode: String? = null,
    val ranking: Ranking = Ranking.RATING,
    val leaderboard: List<LeaderboardEntry>? = null,
    val history: List<MatchRecord>? = null,
    val loadError: String? = null,
    val selectedSkin: Int = 0,
    val viewMode: ViewMode = ViewMode.TWO_D,
    val soundOn: Boolean = true,
)

/** The signed-in player, their tokens, and preferences kept on this device. */
class AccountViewModel(application: Application) : AndroidViewModel(application) {
    private val api = ApiClient()
    private val preferences = application.getSharedPreferences("chess_king", Context.MODE_PRIVATE)
    private val _uiState = MutableStateFlow(
        AccountUiState(
            user = cachedUser(),
            selectedSkin = preferences.getInt("skin", 0).coerceIn(boardSkins.indices),
            viewMode = ViewMode.fromServerValue(preferences.getString("view", null)),
            soundOn = preferences.getBoolean("sound", true),
        ),
    )
    val uiState: StateFlow<AccountUiState> = _uiState.asStateFlow()

    var token: String? = preferences.getString("token", null)
        private set

    /** Where the phone is, or failing that, its language region. */
    val deviceCountry: String? =
        listOfNotNull(
            application.getSystemService(TelephonyManager::class.java)?.networkCountryIso,
            Locale.getDefault().country,
        ).map(String::uppercase).firstOrNull { it in Locale.getISOCountries() }

    fun register(username: String, password: String, country: String?) =
        signInWith(isNew = true) { api.register(username, password, country) }

    fun login(username: String, password: String) =
        signInWith(isNew = false) { api.login(username, password) }

    fun recover(username: String, recoveryCode: String, password: String) =
        signInWith(isNew = false) { api.recover(username, recoveryCode, password) }

    fun newRecoveryCode(password: String) {
        val current = token ?: return
        submit {
            val code = api.newRecoveryCode(current, password)
            _uiState.update { it.copy(recoveryCode = code) }
        }
    }

    fun dismissRecoveryCode() = _uiState.update { it.copy(recoveryCode = null) }

    fun setCountry(country: String?) = load { setUser(api.setCountry(it, country)) }

    fun claimDailyBonus() = load { token ->
        try {
            setUser(api.claimDailyBonus(token))
        } catch (error: ApiException) {
            // Already collected on another device.
            if (error.status == 409) setUser(api.me(token)) else throw error
        }
    }

    fun clearFormError() = _uiState.update { it.copy(formError = null) }

    fun dismissWelcome() = _uiState.update { it.copy(showWelcome = false) }

    fun signOut() {
        val old = token
        forgetSession()
        if (old != null) viewModelScope.launch { runCatching { api.logout(old) } }
    }

    fun deleteAccount(password: String) {
        val current = token ?: return
        submit {
            api.deleteAccount(current, password)
            forgetSession()
        }
    }

    fun refresh() = load { setUser(api.me(it)) }

    /** Applies a match result at once, in case the refresh that follows fails. */
    fun matchEnded(balance: Int, rating: Int) {
        _uiState.value.user?.let { setUser(it.copy(balance = balance, rating = rating, activeMatch = null)) }
        refresh()
    }

    fun loadLeaderboard(by: Ranking = _uiState.value.ranking) {
        if (by != _uiState.value.ranking) _uiState.update { it.copy(ranking = by, leaderboard = null) }
        load { token ->
            val players = api.leaderboard(token, by)
            // The other tab may have been opened in the meantime.
            _uiState.update { if (it.ranking == by) it.copy(leaderboard = players) else it }
        }
    }

    fun loadHistory() = load { token ->
        val matches = api.history(token)
        _uiState.update { it.copy(history = matches) }
    }

    fun selectSkin(index: Int) {
        preferences.edit { putInt("skin", index) }
        _uiState.update { it.copy(selectedSkin = index) }
    }

    fun selectViewMode(mode: ViewMode) {
        preferences.edit { putString("view", mode.toServerValue()) }
        _uiState.update { it.copy(viewMode = mode) }
    }

    fun setSound(on: Boolean) {
        preferences.edit { putBoolean("sound", on) }
        _uiState.update { it.copy(soundOn = on) }
    }

    private fun signInWith(isNew: Boolean, request: suspend () -> Session) = submit {
        val session = request()
        token = session.token
        preferences.edit { putString("token", session.token) }
        setUser(session.user)
        _uiState.update { it.copy(showWelcome = isNew, recoveryCode = session.recoveryCode) }
    }

    private fun submit(action: suspend () -> Unit) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true, formError = null) }
        viewModelScope.launch {
            try {
                action()
            } catch (error: IOException) {
                _uiState.update { it.copy(formError = error.message) }
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    private fun load(action: suspend (String) -> Unit) {
        val current = token ?: return
        viewModelScope.launch {
            try {
                action(current)
                _uiState.update { it.copy(loadError = null) }
            } catch (error: IOException) {
                if (error is ApiException && error.status == 401 && token == current) forgetSession()
                else _uiState.update { it.copy(loadError = error.message) }
            }
        }
    }

    private fun setUser(user: UserProfile) {
        preferences.edit {
            putString("username", user.username)
            putInt("balance", user.balance)
            putInt("wins", user.wins)
            putInt("losses", user.losses)
            putInt("draws", user.draws)
            putInt("rating", user.rating)
            putBoolean("provisional", user.provisional)
            putString("country", user.country)
            putInt("dailyBonus", user.dailyBonus)
            putLong("nextBonusAt", user.nextBonusAt ?: 0)
        }
        _uiState.update { it.copy(user = user) }
    }

    /** Last known profile, so Home is complete before the first response. */
    private fun cachedUser(): UserProfile? {
        if (preferences.getString("token", null) == null) return null
        return UserProfile(
            username = preferences.getString("username", null) ?: return null,
            balance = preferences.getInt("balance", 0),
            wins = preferences.getInt("wins", 0),
            losses = preferences.getInt("losses", 0),
            draws = preferences.getInt("draws", 0),
            rating = preferences.getInt("rating", 1000),
            provisional = preferences.getBoolean("provisional", true),
            country = preferences.getString("country", null),
            dailyBonus = preferences.getInt("dailyBonus", 0),
            nextBonusAt = preferences.getLong("nextBonusAt", 0).takeIf { it > 0 },
        )
    }

    private fun forgetSession() {
        token = null
        preferences.edit {
            listOf(
                "token", "username", "balance", "wins", "losses", "draws",
                "rating", "provisional", "country", "dailyBonus", "nextBonusAt",
            ).forEach(::remove)
        }
        _uiState.update { it.copy(user = null, leaderboard = null, history = null, loadError = null) }
    }
}
