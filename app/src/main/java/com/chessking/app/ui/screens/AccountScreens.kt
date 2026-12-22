package com.chessking.app.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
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
import com.chessking.app.online.Ranking
import com.chessking.app.online.WELCOME_TOKENS
import com.chessking.app.ui.components.CountryPicker
import com.chessking.app.ui.components.GoldButton
import com.chessking.app.ui.components.LinkRow
import com.chessking.app.ui.components.Panel
import com.chessking.app.ui.components.ScreenHeader
import com.chessking.app.ui.components.SelectPill
import com.chessking.app.ui.components.StatusMessage
import com.chessking.app.ui.components.TokenAmount
import com.chessking.app.ui.components.TokenIcon
import com.chessking.app.ui.components.countryFlag
import com.chessking.app.ui.components.countryName
import com.chessking.app.ui.components.formatRating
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

private enum class AuthForm(val submit: String) { REGISTER("Create my account"), SIGN_IN("Sign in and play"), RECOVER("Set new password") }

@Composable
fun AuthScreen(state: AccountUiState, viewModel: AccountViewModel) {
    var form by rememberSaveable { mutableStateOf(AuthForm.REGISTER) }
    var username by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var recoveryCode by rememberSaveable { mutableStateOf("") }
    var country by rememberSaveable { mutableStateOf(viewModel.deviceCountry) }
    var pickCountry by remember { mutableStateOf(false) }
    val nameValid = username.matches(Regex("[A-Za-z0-9_]{3,20}"))
    val canSubmit = nameValid && password.length >= 8 &&
        (form != AuthForm.RECOVER || recoveryCode.count(Char::isLetterOrDigit) == 16)
    val keyboard = LocalSoftwareKeyboardController.current
    fun submit() {
        if (!canSubmit) return
        keyboard?.hide() // It would cover an error message.
        when (form) {
            AuthForm.REGISTER -> viewModel.register(username, password, country)
            AuthForm.SIGN_IN -> viewModel.login(username, password)
            AuthForm.RECOVER -> viewModel.recover(username, recoveryCode, password)
        }
    }
    fun show(next: AuthForm) {
        form = next
        password = ""
        viewModel.clearFormError()
    }

    Column(
        Modifier.fillMaxSize().imePadding().statusBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectPill("Create account", form == AuthForm.REGISTER, Modifier.weight(1f)) { show(AuthForm.REGISTER) }
            SelectPill("Sign in", form != AuthForm.REGISTER, Modifier.weight(1f)) { show(AuthForm.SIGN_IN) }
        }
        Spacer(Modifier.height(24.dp))
        TokenIcon(56.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            when (form) {
                AuthForm.REGISTER -> "Start with ${formatTokens(WELCOME_TOKENS)} tokens"
                AuthForm.SIGN_IN -> "Welcome back"
                AuthForm.RECOVER -> "Recover your account"
            },
            style = MaterialTheme.typography.headlineLarge,
            color = Ivory,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            when (form) {
                AuthForm.REGISTER -> "Create a free account to stake tokens against players around the world."
                AuthForm.SIGN_IN -> "Sign in to play with your tokens."
                AuthForm.RECOVER -> "Enter the recovery code you saved when you created your account."
            },
            color = Muted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = username,
            onValueChange = { username = it.trim().take(20); viewModel.clearFormError() },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Username") },
            supportingText = { if (form == AuthForm.REGISTER) Text("3–20 letters, numbers or underscores. Other players see this.") },
            isError = username.isNotEmpty() && username.any { !it.isLetterOrDigit() && it != '_' },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Next),
        )
        if (form == AuthForm.RECOVER) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = recoveryCode,
                onValueChange = { recoveryCode = it.uppercase().take(24); viewModel.clearFormError() },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Recovery code") },
                supportingText = { Text("16 letters and numbers. Dashes are optional.") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Next),
            )
        }
        Spacer(Modifier.height(8.dp))
        PasswordField(
            value = password,
            onValueChange = { password = it; viewModel.clearFormError() },
            label = if (form == AuthForm.RECOVER) "New password" else "Password",
            hint = if (form == AuthForm.SIGN_IN) null else "At least 8 characters",
            onDone = ::submit,
        )
        if (form == AuthForm.REGISTER) {
            Spacer(Modifier.height(4.dp))
            LinkRow("Country: ${countryLabel(country)}", { pickCountry = true })
        }
        state.formError?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = Danger, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(16.dp))
        GoldButton(form.submit, ::submit, enabled = canSubmit, busy = state.isBusy)
        Spacer(Modifier.height(8.dp))
        if (form == AuthForm.SIGN_IN) {
            TextButton(onClick = { show(AuthForm.RECOVER) }) { Text("Forgot your password?", color = GoldLight) }
        }
    }
    if (pickCountry) CountryPicker(onPick = { country = it; pickCountry = false }, onDismiss = { pickCountry = false })
}

private fun countryLabel(code: String?): String =
    if (code == null) "not shown" else "${countryFlag(code)} ${countryName(code)}"

/** Shown once after registering, recovering, or asking for a new code. */
@Composable
fun RecoveryCodeDialog(code: String, onDone: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = {}, // It can't be shown again, so closing it takes a deliberate tap.
        containerColor = SurfaceRaised,
        title = { Text("Save your recovery code", color = Ivory) },
        text = {
            Column {
                Text("If you forget your password, this code is the only way back to your account and tokens. Keep it somewhere safe.", color = Muted)
                Spacer(Modifier.height(18.dp))
                SelectionContainer {
                    Text(
                        code,
                        Modifier.fillMaxWidth().background(Color(0xFF101116), RoundedCornerShape(12.dp)).padding(vertical = 16.dp),
                        color = GoldLight,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("I've saved it", color = GoldLight) } },
        dismissButton = {
            TextButton(onClick = { clipboard.setText(AnnotatedString(code)); copied = true }) {
                Text(if (copied) "Copied" else "Copy", color = Ivory)
            }
        },
    )
}

/** Asks for the password again before a sensitive change. */
@Composable
private fun PasswordDialog(
    title: String,
    text: String,
    action: String,
    actionColor: Color,
    state: AccountUiState,
    onChange: () -> Unit,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceRaised,
        title = { Text(title, color = Ivory) },
        text = {
            Column {
                Text(text, color = Muted)
                Spacer(Modifier.height(14.dp))
                PasswordField(password, { password = it; onChange() }) { }
                state.formError?.let { Text(it, color = Danger) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(password) }, enabled = password.isNotEmpty() && !state.isBusy) {
                Text(action, color = if (password.isEmpty()) Muted else actionColor)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Muted) } },
    )
}

@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "Password",
    hint: String? = null,
    onDone: () -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.take(128)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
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
fun ProfileScreen(state: AccountUiState, viewModel: AccountViewModel, onSkins: () -> Unit, onReview: (MatchRecord) -> Unit) {
    val user = state.user ?: return
    var confirmSignOut by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var newCode by remember { mutableStateOf(false) }
    var pickCountry by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        viewModel.refresh()
        viewModel.loadHistory()
    }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ScreenHeader(user.username) {
                user.country?.let { Text(countryFlag(it), Modifier.semantics { contentDescription = countryName(it) }, fontSize = 28.sp) }
            }
        }
        item {
            Panel {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text("Tokens", color = Muted, fontSize = 14.sp)
                        Spacer(Modifier.height(6.dp))
                        TokenAmount(user.balance, fontSize = 28, color = GoldLight)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Rating", color = Muted, fontSize = 14.sp)
                        Spacer(Modifier.height(6.dp))
                        Text(formatRating(user.rating, user.provisional), color = Ivory, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    }
                }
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
            else -> items(history, key = { it.id }) { HistoryRow(it, onReview) }
        }
        item {
            Column(Modifier.padding(vertical = 12.dp)) {
                LinkRow("Country: ${countryLabel(user.country)}", { pickCountry = true })
                LinkRow("Sound and vibration: ${if (state.soundOn) "on" else "off"}", { viewModel.setSound(!state.soundOn) })
                LinkRow("Board themes", onSkins)
                LinkRow("Get a new recovery code", { viewModel.clearFormError(); newCode = true })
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
        PasswordDialog(
            title = "Delete your account?",
            text = "Your account and ${formatTokens(user.balance)} tokens are removed permanently.",
            action = "Delete account",
            actionColor = Danger,
            state = state,
            onChange = viewModel::clearFormError,
            onConfirm = viewModel::deleteAccount,
            onDismiss = { confirmDelete = false },
        )
    }
    if (newCode) {
        // The code replaces this dialog as soon as it arrives.
        LaunchedEffect(state.recoveryCode) { if (state.recoveryCode != null) newCode = false }
        PasswordDialog(
            title = "Get a new recovery code",
            text = "Your old code stops working. Enter your password to continue.",
            action = "Get new code",
            actionColor = GoldLight,
            state = state,
            onChange = viewModel::clearFormError,
            onConfirm = viewModel::newRecoveryCode,
            onDismiss = { newCode = false },
        )
    }
    if (pickCountry) {
        CountryPicker(onPick = { viewModel.setCountry(it); pickCountry = false }, onDismiss = { pickCountry = false })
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
private fun HistoryRow(match: MatchRecord, onReview: (MatchRecord) -> Unit) {
    val (label, color) = when (match.result) {
        MatchResult.WIN -> "Won against" to Success
        MatchResult.LOSS -> "Lost to" to Danger
        MatchResult.DRAW -> "Drew with" to Muted
        MatchResult.ABORTED -> "Cancelled against" to Muted
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .clickable(enabled = match.moves.isNotEmpty(), onClickLabel = "Review game") { onReview(match) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("$label ${match.opponent}${match.opponentCountry?.let { " ${countryFlag(it)}" }.orEmpty()}", color = Ivory, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${match.reason.replaceFirstChar(Char::uppercase)}, ${timeAgo(match.endedAt)}",
                color = Muted,
                fontSize = 13.sp,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                if (match.stake == 0) "Free" else formatTokenChange(match.tokenChange),
                color = if (match.stake == 0) Muted else color,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
            if (match.ratingChange != null) {
                Text("Rating ${formatTokenChange(match.ratingChange)}", color = Muted, fontSize = 12.sp)
            }
        }
    }
}

private fun timeAgo(millis: Long): String =
    if (System.currentTimeMillis() - millis < DateUtils.MINUTE_IN_MILLIS) "just now"
    else DateUtils.getRelativeTimeSpanString(millis).toString()

@Composable
fun LeaderboardScreen(state: AccountUiState, onLoad: (Ranking) -> Unit, onSignIn: () -> Unit) {
    val signedIn = state.user != null
    LaunchedEffect(signedIn) { if (signedIn) onLoad(state.ranking) }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        ScreenHeader("Leaderboard")
        if (signedIn) {
            Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Ranking.entries.forEach { SelectPill(it.label, state.ranking == it, Modifier.weight(1f)) { onLoad(it) } }
            }
        }
        val players = state.leaderboard
        when {
            !signedIn -> {
                StatusMessage("Sign in to see the top players.")
                GoldButton("Create account or sign in", onSignIn)
            }
            players == null -> {
                StatusMessage(state.loadError.orEmpty(), loading = state.loadError == null)
                if (state.loadError != null) GoldButton("Try again", { onLoad(state.ranking) })
            }
            players.isEmpty() -> StatusMessage("Nobody has a reliable rating yet. Play several rated matches to appear here.")
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(players) { index, player -> LeaderRow(index + 1, player, state.ranking) }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun LeaderRow(rank: Int, player: LeaderboardEntry, ranking: Ranking) {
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
                player.username + (if (player.isYou) " (you)" else "") + player.country?.let { " ${countryFlag(it)}" }.orEmpty(),
                color = Ivory,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("${player.wins} won, ${player.losses} lost, ${player.draws} drawn", color = Muted, fontSize = 12.sp)
        }
        if (ranking == Ranking.TOKENS) TokenAmount(player.balance)
        else Text("${player.rating}", color = Ivory, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}
