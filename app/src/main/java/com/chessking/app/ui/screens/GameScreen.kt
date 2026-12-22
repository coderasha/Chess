package com.chessking.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessking.app.chess.ChessRules
import com.chessking.app.chess.Color as PieceColor
import com.chessking.app.chess.GameEnd
import com.chessking.app.chess.GameOutcome
import com.chessking.app.chess.Piece
import com.chessking.app.chess.PieceType
import com.chessking.app.data.GameMode
import com.chessking.app.data.ViewMode
import com.chessking.app.data.boardSkins
import com.chessking.app.rendering.GameBoardRenderers
import com.chessking.app.online.UserProfile
import com.chessking.app.ui.components.GoldButton
import com.chessking.app.ui.components.SoundToggle
import com.chessking.app.ui.components.countryFlag
import com.chessking.app.ui.components.countryName
import com.chessking.app.ui.components.formatRating
import com.chessking.app.ui.components.PanelBorder
import com.chessking.app.ui.components.PanelColor
import com.chessking.app.ui.components.PieceImage
import com.chessking.app.ui.components.TokenAmount
import com.chessking.app.ui.components.TokenIcon
import com.chessking.app.ui.components.formatTokenChange
import com.chessking.app.ui.components.formatTokens
import com.chessking.app.ui.theme.Danger
import com.chessking.app.ui.theme.Gold
import com.chessking.app.ui.theme.GoldLight
import com.chessking.app.ui.theme.Ink
import com.chessking.app.ui.theme.Ivory
import com.chessking.app.ui.theme.Muted
import com.chessking.app.ui.theme.Success
import com.chessking.app.ui.theme.SurfaceRaised
import com.chessking.app.viewmodel.GameUiState
import com.chessking.app.viewmodel.GameViewModel
import com.chessking.app.viewmodel.OnlinePhase

/** Mid-tone behind single pieces, so both colors stand out. */
private val PieceTile = Color(0xFF7C9185)

@Composable
fun GameScreen(
    state: GameUiState,
    viewModel: GameViewModel,
    skinIndex: Int,
    player: UserProfile?,
    soundOn: Boolean,
    onSound: (Boolean) -> Unit,
    onLeave: () -> Unit,
    onPlayAgain: () -> Unit,
    onReview: () -> Unit,
    onPlayFree: () -> Unit,
    onPlayComputer: () -> Unit,
) {
    var confirmResign by remember { mutableStateOf(false) }
    val live = state.outcome == null && state.onlinePhase != OnlinePhase.CLOSED
    // Offline games are saved, so only a live online match costs anything to leave.
    val needsConfirmation = live && state.isOnline && state.matchStarted
    val back = { if (needsConfirmation) confirmResign = true else onLeave() }
    BackHandler(onBack = back)

    if (state.isOnline && !state.matchStarted) {
        MatchmakingScreen(state, onLeave, onPlayFree, onPlayComputer)
        return
    }

    val flipped = state.config.mode != GameMode.LOCAL && state.config.playerColor == PieceColor.BLACK
    val topColor = if (flipped) PieceColor.WHITE else PieceColor.BLACK

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().displayCutoutPadding().padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Leave game", tint = Ivory)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        when (state.config.mode) {
                            GameMode.COMPUTER -> "Level ${state.config.aiLevel}"
                            GameMode.LOCAL -> "Two players"
                            GameMode.ONLINE -> if (state.stake > 0) "Online match" else "Free online match"
                        },
                        color = Ivory,
                        fontFamily = FontFamily.Serif,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (state.stake > 0) TokenAmount(state.stake * 2, Modifier.padding(end = 8.dp), fontSize = 17, color = GoldLight)
                SoundToggle(soundOn, onSound)
            }
            PlayerBar(state, topColor, player)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.weight(1f, fill = false).aspectRatio(1f)) {
                GameBoardRenderers.resolve(state.viewMode).Render(
                    game = state.game,
                    skin = boardSkins[skinIndex],
                    selectedSquare = state.selectedSquare,
                    legalTargets = state.legalTargets,
                    flipped = flipped,
                    onSquareTap = viewModel::tapSquare,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)),
                )
            }
            Spacer(Modifier.height(8.dp))
            PlayerBar(state, topColor.opposite(), player)
            Text(
                statusText(state),
                Modifier.padding(top = 10.dp),
                color = if (state.onlinePhase == OnlinePhase.RECONNECTING || !state.opponentConnected) Danger else Ivory,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                recentMoves(state),
                Modifier.padding(top = 2.dp, bottom = 8.dp),
                color = Muted,
                fontSize = 13.sp,
                maxLines = 1,
            )
            ViewSwitch(state.viewMode, viewModel::requestViewModeChange)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                val canClaim = ChessRules.canClaimThreefoldRepetition(state.game) || ChessRules.canClaimFiftyMoveRule(state.game)
                Tool(Icons.Rounded.Flag, "Resign", live) { confirmResign = true }
                Tool(
                    Icons.Rounded.Handshake,
                    "Draw",
                    live && (canClaim || (state.onlineReady && !state.drawOfferSent)),
                    viewModel::requestDraw,
                )
                // Engine help and take-backs have no place against a real opponent.
                if (!state.isOnline) {
                    Tool(Icons.AutoMirrored.Rounded.Undo, "Undo", live && state.game.moveHistory.isNotEmpty(), viewModel::undoLastMove)
                    Tool(Icons.Rounded.Lightbulb, "Hint", live && !state.isAiThinking, viewModel::requestHint)
                    Tool(Icons.Rounded.Analytics, "Analysis", live, viewModel::requestAnalysis)
                }
            }
        }

        if (!live) ResultOverlay(state, onPlayAgain, onReview, onLeave)
    }

    GameDialogs(state, viewModel)
    if (confirmResign && live) {
        AlertDialog(
            onDismissRequest = { confirmResign = false },
            containerColor = SurfaceRaised,
            title = { Text("Resign this game?", color = Ivory) },
            text = {
                Text(
                    if (state.stake > 0) "You will lose your ${formatTokens(state.stake)} staked tokens to ${state.opponentName}."
                    else "The game will count as a loss.",
                    color = Muted,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !state.isOnline || state.onlineReady,
                    onClick = { confirmResign = false; viewModel.resign() },
                ) { Text("Resign", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmResign = false }) { Text("Keep playing", color = GoldLight) } },
        )
    }
}

@Composable
private fun GameDialogs(state: GameUiState, viewModel: GameViewModel) {
    if (state.pendingPromotion.isNotEmpty()) {
        PromotionDialog(state.game.sideToMove, viewModel::choosePromotion, viewModel::dismissPromotion)
    } else if (state.drawOfferReceived && state.outcome == null) {
        Question(
            title = "${state.opponentName} offers a draw",
            text = if (state.stake > 0) "Accepting ends the match and returns both stakes." else "Accepting ends the match.",
            accept = "Accept draw",
            decline = "Play on",
            onAnswer = viewModel::respondToDraw,
        )
    } else if (state.viewRequest != null && state.viewRequest.requestedBy != state.config.playerColor) {
        Question(
            title = "Switch to ${state.viewRequest.requestedMode.label}?",
            text = "${state.opponentName} wants to change the board view for both of you.",
            accept = "Switch",
            decline = "Keep this view",
            onAnswer = viewModel::respondToViewRequest,
        )
    }
}

@Composable
fun PromotionDialog(color: PieceColor, onChoose: (PieceType) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceRaised,
        title = { Text("Promote your pawn", color = Ivory) },
        text = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT).forEach { type ->
                    PieceImage(
                        Piece(color, type),
                        Modifier.clip(RoundedCornerShape(12.dp))
                            .background(PieceTile)
                            .clickable(role = Role.Button) { onChoose(type) }
                            .padding(6.dp)
                            .size(48.dp),
                        contentDescription = type.name.lowercase(),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Muted) } },
    )
}

@Composable
private fun Question(title: String, text: String, accept: String, decline: String, onAnswer: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { },
        containerColor = SurfaceRaised,
        title = { Text(title, color = Ivory) },
        text = { Text(text, color = Muted) },
        confirmButton = { TextButton(onClick = { onAnswer(true) }) { Text(accept, color = GoldLight) } },
        dismissButton = { TextButton(onClick = { onAnswer(false) }) { Text(decline, color = Muted) } },
    )
}

@Composable
private fun PlayerBar(state: GameUiState, color: PieceColor, player: UserProfile?) {
    val isYou = color == state.config.playerColor
    val rating = when {
        !state.isOnline -> null
        isYou -> player?.let { formatRating(it.rating, it.provisional) }
        else -> state.opponentRating?.let { formatRating(it) }
    }
    val country = if (!state.isOnline) null else if (isYou) player?.country else state.opponentCountry
    val active = state.outcome == null && state.game.sideToMove == color
    val millis = if (color == PieceColor.WHITE) state.whiteTimeMs else state.blackTimeMs
    val low = active && millis != null && millis < 20_000
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(42.dp).background(PieceTile, CircleShape)
                .border(2.dp, if (active) GoldLight else PanelBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            PieceImage(Piece(color, PieceType.KING), Modifier.size(31.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    nameOf(state, color, player?.username),
                    Modifier.weight(1f, fill = false),
                    color = Ivory,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (rating != null) Text(rating, Modifier.padding(start = 8.dp), color = GoldLight, fontSize = 14.sp)
                if (country != null) Text(
                    countryFlag(country),
                    Modifier.padding(start = 8.dp).semantics { contentDescription = countryName(country) },
                    fontSize = 15.sp,
                )
            }
            Text(
                when {
                    active && state.isAiThinking -> "Thinking"
                    active -> "To move"
                    color == PieceColor.WHITE -> "White"
                    else -> "Black"
                },
                color = if (active) Success else Muted,
                fontSize = 12.sp,
            )
        }
        Text(
            formatClock(millis),
            Modifier.clip(RoundedCornerShape(10.dp))
                .background(if (active) GoldLight else PanelColor)
                .padding(horizontal = 14.dp, vertical = 7.dp),
            color = if (low) Color(0xFFA32020) else if (active) Ink else Muted,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun ViewSwitch(selected: ViewMode, onSelect: (ViewMode) -> Unit) {
    Row(Modifier.clip(CircleShape).background(PanelColor).padding(3.dp)) {
        ViewMode.entries.forEach { mode ->
            val isSelected = mode == selected
            Text(
                mode.shortLabel,
                Modifier.clip(CircleShape)
                    .background(if (isSelected) Gold else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onSelect(mode) }
                    .semantics { contentDescription = mode.label }
                    .padding(horizontal = 26.dp, vertical = 8.dp),
                color = if (isSelected) Ink else Muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun Tool(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val tint = if (enabled) Ivory else Muted.copy(alpha = 0.4f)
    Column(
        Modifier.width(68.dp).clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) GoldLight else tint)
        Text(label, color = tint, fontSize = 12.sp)
    }
}

@Composable
private fun ResultOverlay(state: GameUiState, onPlayAgain: () -> Unit, onReview: () -> Unit, onLeave: () -> Unit) {
    Box(
        // Swallows taps so the finished board cannot be played on.
        Modifier.fillMaxSize().background(Color(0xCC08090B)).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(horizontal = 28.dp).fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF2A2214), Color(0xFF17150F))))
                .border(1.dp, Gold.copy(alpha = 0.6f), RoundedCornerShape(26.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                resultHeading(state),
                color = Ivory,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                state.outcome?.let { outcomeText(state, it) }
                    ?: "${state.onlineMessage.orEmpty()}. The result will appear in your profile.",
                color = Muted,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
            )
            if (state.stake > 0 && state.tokenChange != null && state.newBalance != null) {
                Spacer(Modifier.height(22.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TokenIcon(36.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (state.tokenChange == 0) "Stake returned" else formatTokenChange(state.tokenChange),
                        color = when {
                            state.tokenChange > 0 -> Success
                            state.tokenChange < 0 -> Danger
                            else -> GoldLight
                        },
                        fontSize = if (state.tokenChange == 0) 22.sp else 34.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text("Balance ${formatTokens(state.newBalance)}", color = Ivory, fontSize = 15.sp)
            }
            if (state.ratingChange != null && state.newRating != null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Rating ${state.newRating} (${formatTokenChange(state.ratingChange)})",
                    color = Ivory,
                    fontSize = 15.sp,
                )
            }
            Spacer(Modifier.height(26.dp))
            GoldButton(if (state.isOnline) "Find another match" else "Play again", onPlayAgain)
            Spacer(Modifier.height(4.dp))
            Row {
                if (state.outcome != null && state.game.moveHistory.isNotEmpty()) {
                    TextButton(onClick = onReview) { Text("Review game", color = GoldLight) }
                }
                if (!state.isOnline) TextButton(onClick = onLeave) { Text("Return home", color = GoldLight) }
            }
        }
    }
}

private fun nameOf(state: GameUiState, color: PieceColor, playerName: String?): String = when (state.config.mode) {
    GameMode.LOCAL -> if (color == PieceColor.WHITE) "White" else "Black"
    GameMode.COMPUTER -> if (color == state.config.playerColor) playerName ?: "You" else "Chess King"
    GameMode.ONLINE -> if (color == state.config.playerColor) playerName ?: "You" else state.opponentName ?: "Opponent"
}

private fun statusText(state: GameUiState): String = when {
    state.onlinePhase == OnlinePhase.RECONNECTING -> "Connection lost. Reconnecting…"
    !state.opponentConnected -> "${state.opponentName} lost connection. Waiting up to a minute…"
    state.coachMessage != null -> state.coachMessage
    state.viewRequest != null -> "Waiting for ${state.opponentName} to accept the view change"
    ChessRules.isInCheck(state.game, state.game.sideToMove) -> "Check"
    state.config.mode == GameMode.LOCAL ->
        if (state.game.sideToMove == PieceColor.WHITE) "White to move" else "Black to move"
    state.game.sideToMove == state.config.playerColor -> "Your move"
    else -> "Opponent's move"
}

private fun recentMoves(state: GameUiState): String {
    val moves = state.game.sanHistory
    val first = maxOf(0, (moves.size - 5) / 2 * 2)
    return (first until moves.size).joinToString("  ") { index ->
        if (index % 2 == 0) "${index / 2 + 1}. ${moves[index]}" else moves[index]
    }
}

private fun formatClock(millis: Long?): String {
    if (millis == null) return "∞"
    val totalSeconds = (millis.coerceAtLeast(0) + 999) / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

fun resultHeading(state: GameUiState): String {
    val outcome = state.outcome ?: return "Disconnected"
    return when {
        outcome.reason == GameEnd.ABORTED -> "Match cancelled"
        outcome.winner == null -> "Draw"
        state.config.mode == GameMode.LOCAL -> if (outcome.winner == PieceColor.WHITE) "White wins" else "Black wins"
        outcome.winner == state.config.playerColor -> "You won"
        else -> "You lost"
    }
}

fun outcomeText(state: GameUiState, outcome: GameOutcome): String {
    val youWon = outcome.winner == state.config.playerColor
    val local = state.config.mode == GameMode.LOCAL
    return when (outcome.reason) {
        GameEnd.CHECKMATE -> "By checkmate"
        GameEnd.TIMEOUT -> if (local) "On time" else if (youWon) "Your opponent ran out of time" else "You ran out of time"
        GameEnd.TIMEOUT_DRAW -> "Time ran out, but checkmate was not possible"
        GameEnd.RESIGNATION -> if (local) "By resignation" else if (youWon) "Your opponent resigned" else "You resigned"
        GameEnd.DISCONNECT -> if (youWon) "Your opponent left the match" else "You were disconnected for too long"
        GameEnd.ABORTED -> "The match ended early, so nobody loses tokens"
        GameEnd.DRAW_AGREEMENT -> "By agreement"
        GameEnd.STALEMATE -> "By stalemate"
        GameEnd.FIFTY_MOVE_RULE -> "By the fifty-move rule"
        GameEnd.THREEFOLD_REPETITION -> "By threefold repetition"
        GameEnd.SEVENTY_FIVE_MOVE_RULE -> "By the seventy-five-move rule"
        GameEnd.FIVEFOLD_REPETITION -> "By fivefold repetition"
        GameEnd.INSUFFICIENT_MATERIAL -> "Neither side can give checkmate"
    }
}
