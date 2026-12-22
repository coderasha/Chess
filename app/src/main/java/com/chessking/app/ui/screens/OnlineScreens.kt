package com.chessking.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessking.app.data.TimeControl
import com.chessking.app.data.ViewMode
import com.chessking.app.online.ActiveMatch
import com.chessking.app.online.STAKES
import com.chessking.app.ui.components.GoldButton
import com.chessking.app.ui.components.Panel
import com.chessking.app.ui.components.ScreenHeader
import com.chessking.app.ui.components.SelectPill
import com.chessking.app.ui.components.TokenAmount
import com.chessking.app.ui.components.formatTokens
import com.chessking.app.ui.theme.Danger
import com.chessking.app.ui.theme.Gold
import com.chessking.app.ui.theme.GoldLight
import com.chessking.app.ui.theme.Ivory
import com.chessking.app.ui.theme.Muted
import com.chessking.app.viewmodel.AccountUiState
import com.chessking.app.viewmodel.GameUiState
import com.chessking.app.viewmodel.OnlinePhase
import kotlinx.coroutines.delay

@Composable
fun OnlineScreen(
    account: AccountUiState,
    time: TimeControl,
    stake: Int,
    onTime: (TimeControl) -> Unit,
    onStake: (Int) -> Unit,
    onViewMode: (ViewMode) -> Unit,
    onStart: () -> Unit,
    onResume: (ActiveMatch) -> Unit,
) {
    val user = account.user ?: return
    val canAfford = stake <= user.balance
    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp),
    ) {
        ScreenHeader("Play online") { TokenAmount(user.balance, fontSize = 17) }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            user.activeMatch?.let { match ->
                Panel(title = "Match in progress") {
                    Text(
                        if (match.stake > 0) "${formatTokens(match.stake)} of your tokens are staked on this match."
                        else "Your opponent is waiting for you.",
                        color = Ivory,
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    GoldButton("Rejoin match", { onResume(match) })
                }
            }
            Text(
                "We'll look for an opponent rated near your ${user.rating}.",
                color = Muted,
                fontSize = 14.sp,
            )
            Panel(title = "Your stake") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    STAKES.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { option ->
                                SelectPill(
                                    text = if (option == 0) "Free" else formatTokens(option),
                                    selected = stake == option,
                                    modifier = Modifier.weight(1f),
                                    enabled = option <= user.balance,
                                ) { onStake(option) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                if (stake == 0) {
                    Text("No tokens change hands in a free match.", color = Muted, fontSize = 14.sp)
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Winner takes", Modifier.weight(1f), color = Muted, fontSize = 14.sp)
                        TokenAmount(stake * 2, fontSize = 20, color = GoldLight)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (canAfford) "Lose and your ${formatTokens(stake)} tokens go to your opponent. A draw returns both stakes."
                        else "You need ${formatTokens(stake)} tokens for this stake. Pick a lower one or play free.",
                        color = if (canAfford) Muted else Danger,
                        fontSize = 13.sp,
                    )
                }
            }
            Panel(title = "Time per player") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(TimeControl.BLITZ_5, TimeControl.RAPID_10, TimeControl.RAPID_15).forEach {
                        SelectPill(it.label, time == it, Modifier.weight(1f)) { onTime(it) }
                    }
                }
            }
            Panel(title = "Board view") { ViewModePicker(account.viewMode, onViewMode) }
            Spacer(Modifier.height(4.dp))
        }
        GoldButton(
            text = if (stake == 0) "Find a free match" else "Stake ${formatTokens(stake)} and find a match",
            onClick = onStart,
            enabled = canAfford && user.activeMatch == null,
            modifier = Modifier.padding(vertical = 12.dp),
        )
    }
}

/** Shown from pressing Start until an opponent is found, or if that fails. */
@Composable
fun MatchmakingScreen(
    state: GameUiState,
    onCancel: () -> Unit,
    onPlayFree: () -> Unit,
    onPlayComputer: () -> Unit,
) {
    var waitedLong by remember { mutableStateOf(false) }
    LaunchedEffect(state.onlinePhase, state.stake) {
        waitedLong = false
        if (state.onlinePhase == OnlinePhase.SEARCHING) {
            delay(30_000)
            waitedLong = true
        }
    }
    val failed = state.onlinePhase == OnlinePhase.CLOSED
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (!failed) {
            CircularProgressIndicator(Modifier.size(64.dp), color = Gold, strokeWidth = 4.dp)
            Spacer(Modifier.height(32.dp))
        }
        Text(
            when (state.onlinePhase) {
                OnlinePhase.SEARCHING -> "Finding an opponent"
                OnlinePhase.CLOSED -> "Match not started"
                else -> "Connecting"
            },
            style = MaterialTheme.typography.headlineLarge,
            color = Ivory,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            when {
                failed -> state.onlineMessage.orEmpty()
                state.stake > 0 -> "Your tokens are only staked once an opponent joins."
                else -> "This match is free. No tokens are staked."
            },
            color = Muted,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
        )
        if (!failed && state.stake > 0) {
            Spacer(Modifier.height(24.dp))
            TokenAmount(state.stake * 2, fontSize = 26, color = GoldLight)
            Text("to the winner", color = Muted, fontSize = 13.sp)
        }
        if (waitedLong) {
            Spacer(Modifier.height(28.dp))
            Text(
                if (state.stake > 0) "Nobody near your rating is looking for this match yet. Keep waiting, or play for free against a wider range of players."
                else "Nobody else is looking for this match yet. Keep waiting, or practise against the computer.",
                color = Ivory,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            GoldButton(
                if (state.stake > 0) "Find a free match" else "Play the computer",
                if (state.stake > 0) onPlayFree else onPlayComputer,
            )
        }
        Spacer(Modifier.height(if (waitedLong) 12.dp else 40.dp))
        OutlinedButton(onClick = onCancel, Modifier.fillMaxWidth().height(52.dp)) {
            Text(if (failed) "Back" else "Cancel", color = GoldLight, fontWeight = FontWeight.Bold)
        }
    }
}
