package com.chessking.app.viewmodel

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chessking.app.data.ViewMode
import com.chessking.app.data.boardSkins
import com.chessking.app.online.ApiClient
import com.chessking.app.online.ApiException
import com.chessking.app.online.LeaderboardEntry
import com.chessking.app.online.MatchRecord
import com.chessking.app.online.Session
import com.chessking.app.online.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

data class AccountUiState(
    val user: UserProfile? = null,
    val isBusy: Boolean = false,
    val formError: String? = null,
    val showWelcome: Boolean = false,
    val leaderboard: List<LeaderboardEntry>? = null,
    val history: List<MatchRecord>? = null,
    val loadError: String? = null,
    val selectedSkin: Int = 0,
    val viewMode: ViewMode = ViewMode.TWO_D,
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
        ),
    )
    val uiState: StateFlow<AccountUiState> = _uiState.asStateFlow()

    var token: String? = preferences.getString("token", null)
        private set

    fun register(username: String, password: String) =
        signInWith(isNew = true) { api.register(username, password) }

    fun login(username: String, password: String) =
        signInWith(isNew = false) { api.login(username, password) }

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
    fun matchEnded(balance: Int) {
        _uiState.value.user?.let { setUser(it.copy(balance = balance, activeMatch = null)) }
        refresh()
    }

    fun loadLeaderboard() = load { token ->
        val players = api.leaderboard(token)
        _uiState.update { it.copy(leaderboard = players) }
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

    private fun signInWith(isNew: Boolean, request: suspend () -> Session) = submit {
        val session = request()
        token = session.token
        preferences.edit { putString("token", session.token) }
        setUser(session.user)
        _uiState.update { it.copy(showWelcome = isNew) }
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
        }
        _uiState.update { it.copy(user = user) }
    }

    /** Last known profile, so the balance is visible before the first response. */
    private fun cachedUser(): UserProfile? {
        if (preferences.getString("token", null) == null) return null
        return UserProfile(
            username = preferences.getString("username", null) ?: return null,
            balance = preferences.getInt("balance", 0),
            wins = preferences.getInt("wins", 0),
            losses = preferences.getInt("losses", 0),
            draws = preferences.getInt("draws", 0),
        )
    }

    private fun forgetSession() {
        token = null
        preferences.edit {
            listOf("token", "username", "balance", "wins", "losses", "draws").forEach(::remove)
        }
        _uiState.update { it.copy(user = null, leaderboard = null, history = null, loadError = null) }
    }
}
