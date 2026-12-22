package com.chessking.app.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessking.app.online.LeaderboardEntry
import com.chessking.app.online.MatchRecord
import com.chessking.app.online.MatchResult
import com.chessking.app.online.WELCOME_TOKENS
import com.chessking.app.ui.components.GoldButton
import com.chessking.app.ui.components.LinkRow
import com.chessking.app.ui.components.Panel
import com.chessking.app.ui.components.ScreenHeader
import com.chessking.app.ui.components.StatusMessage
import com.chessking.app.ui.components.TokenAmount
import com.chessking.app.ui.components.TokenIcon
import com.chessking.app.ui.components.formatTokenChange
import com.chessking.app.ui.components.formatTokens
import com.chessking.app.ui.theme.Danger
import com.chessking.app.ui.theme.Gold
import com.chessking.app.ui.theme.GoldLight
import com.chessking.app.ui.theme.Ivory
import com.chessking.app.ui.theme.Muted
import com.chessking.app.ui.theme.Success
import com.chessking.app.ui.theme.SurfaceRaised
import com.chessking.app.viewmodel.AccountUiState
import com.chessking.app.viewmodel.AccountViewModel

@Composable
fun AuthScreen(state: AccountUiState, viewModel: AccountViewModel) {
    var isNew by rememberSaveable { mutableStateOf(true) }
    var username by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val nameValid = username.matches(Regex("[A-Za-z0-9_]{3,20}"))
    val canSubmit = nameValid && password.length >= 8
    val keyboard = LocalSoftwareKeyboardController.current
    fun submit() {
        if (!canSubmit) return
        keyboard?.hide() // It would cover an error message.
        if (isNew) viewModel.register(username, password) else viewModel.login(username, password)
    }

    Column(
        Modifier.fillMaxSize().imePadding().statusBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TokenIcon(72.dp)
        Spacer(Modifier.height(20.dp))
        Text(
            if (isNew) "Start with ${formatTokens(WELCOME_TOKENS)} tokens" else "Welcome back",
            style = MaterialTheme.typography.headlineLarge,
            color = Ivory,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (isNew) "Create a free account to stake tokens against players around the world."
            else "Sign in to play with your tokens.",
            color = Muted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        OutlinedTextField(
            value = username,
            onValueChange = { username = it.trim().take(20); viewModel.clearFormError() },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Username") },
            supportingText = { if (isNew) Text("3–20 letters, numbers or underscores. Other players see this.") },
            isError = username.isNotEmpty() && username.any { !it.isLetterOrDigit() && it != '_' },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Next),
        )
        Spacer(Modifier.height(8.dp))
        PasswordField(
            value = password,
            onValueChange = { password = it; viewModel.clearFormError() },
            hint = if (isNew) "At least 8 characters. It can't be recovered, so keep it safe." else null,
            onDone = ::submit,
        )
        state.formError?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = Danger, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(20.dp))
        GoldButton(if (isNew) "Create account" else "Sign in", ::submit, enabled = canSubmit, busy = state.isBusy)
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { isNew = !isNew; viewModel.clearFormError() }) {
            Text(if (isNew) "I already have an account" else "Create a new account", color = GoldLight)
        }
    }
}

@Composable
private fun PasswordField(value: String, onValueChange: (String) -> Unit, hint: String? = null, onDone: () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.take(128)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Password") },
        supportingText = { if (hint != null) Text(hint) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (visible) "Hide password" else "Show password",
                    tint = Muted,
                )
            }
        },
    )
}

@Composable
fun ProfileScreen(state: AccountUiState, viewModel: AccountViewModel, onSkins: () -> Unit) {
    val user = state.user ?: return
    var confirmSignOut by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        viewModel.refresh()
        viewModel.loadHistory()
    }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenHeader(user.username) }
        item {
            Panel {
                Text("Token balance", color = Muted, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                TokenAmount(user.balance, fontSize = 32, color = GoldLight)
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth()) {
                    Stat(user.wins, "Won", Modifier.weight(1f))
                    Stat(user.losses, "Lost", Modifier.weight(1f))
                    Stat(user.draws, "Drawn", Modifier.weight(1f))
                }
            }
        }
        item {
            Text("Recent online matches", Modifier.padding(top = 8.dp), color = GoldLight, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        val history = state.history
        when {
            history == null -> item { StatusMessage(state.loadError.orEmpty(), loading = state.loadError == null) }
            history.isEmpty() -> item { StatusMessage("Your online matches will be listed here.") }
            else -> items(history, key = { it.id }) { HistoryRow(it) }
        }
        item {
            Column(Modifier.padding(vertical = 12.dp)) {
                LinkRow("Board themes", onSkins)
                LinkRow("Sign out", { confirmSignOut = true })
                LinkRow("Delete account", { viewModel.clearFormError(); confirmDelete = true }, Danger)
            }
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            containerColor = SurfaceRaised,
            title = { Text("Sign out?", color = Ivory) },
            text = { Text("Your tokens stay in your account. You need your password to sign back in.", color = Muted) },
            confirmButton = { TextButton(onClick = viewModel::signOut) { Text("Sign out", color = GoldLight) } },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel", color = Muted) } },
        )
    }
    if (confirmDelete) {
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = SurfaceRaised,
            title = { Text("Delete your account?", color = Ivory) },
            text = {
                Column {
                    Text("Your account and ${formatTokens(user.balance)} tokens are removed permanently.", color = Muted)
                    Spacer(Modifier.height(14.dp))
                    PasswordField(password, { password = it; viewModel.clearFormError() }) { }
                    state.formError?.let { Text(it, color = Danger) }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteAccount(password) }, enabled = password.isNotEmpty() && !state.isBusy) {
                    Text("Delete account", color = if (password.isEmpty()) Muted else Danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = Muted) } },
        )
    }
}

@Composable
private fun Stat(value: Int, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(formatTokens(value), color = Ivory, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun HistoryRow(match: MatchRecord) {
    val (label, color) = when (match.result) {
        MatchResult.WIN -> "Won against" to Success
        MatchResult.LOSS -> "Lost to" to Danger
        MatchResult.DRAW -> "Drew with" to Muted
        MatchResult.ABORTED -> "Cancelled against" to Muted
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("$label ${match.opponent}", color = Ivory, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${match.reason.replaceFirstChar(Char::uppercase)}, ${timeAgo(match.endedAt)}",
                color = Muted,
                fontSize = 13.sp,
            )
        }
        Text(
            if (match.stake == 0) "Free" else formatTokenChange(match.tokenChange),
            color = if (match.stake == 0) Muted else color,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

private fun timeAgo(millis: Long): String =
    if (System.currentTimeMillis() - millis < DateUtils.MINUTE_IN_MILLIS) "just now"
    else DateUtils.getRelativeTimeSpanString(millis).toString()

@Composable
fun LeaderboardScreen(state: AccountUiState, onLoad: () -> Unit, onSignIn: () -> Unit) {
    val signedIn = state.user != null
    LaunchedEffect(signedIn) { if (signedIn) onLoad() }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        ScreenHeader("Leaderboard")
        val players = state.leaderboard
        when {
            !signedIn -> {
                StatusMessage("Sign in to see who holds the most tokens.")
                GoldButton("Create account or sign in", onSignIn)
            }
            players == null -> {
                StatusMessage(state.loadError.orEmpty(), loading = state.loadError == null)
                if (state.loadError != null) GoldButton("Try again", onLoad)
            }
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(players) { index, player -> LeaderRow(index + 1, player) }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun LeaderRow(rank: Int, player: LeaderboardEntry) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (player.isYou) Color(0xFF2A2215) else Color.Transparent, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).background(if (rank <= 3) Gold.copy(alpha = 0.22f) else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("$rank", color = if (rank <= 3) GoldLight else Muted, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (player.isYou) "${player.username} (you)" else player.username,
                color = Ivory,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("${player.wins} won, ${player.losses} lost, ${player.draws} drawn", color = Muted, fontSize = 12.sp)
        }
        TokenAmount(player.balance)
    }
}
