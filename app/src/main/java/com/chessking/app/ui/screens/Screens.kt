package com.chessking.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.chessking.app.R
import com.chessking.app.chess.ChessRules
import com.chessking.app.BuildConfig
import com.chessking.app.chess.Color as PieceColor
import com.chessking.app.chess.GameEnd
import com.chessking.app.chess.GameOutcome
import com.chessking.app.chess.PieceType
import com.chessking.app.chess.squareName
import com.chessking.app.data.GameConfig
import com.chessking.app.data.GameMode
import com.chessking.app.data.TimeControl
import com.chessking.app.data.ViewMode
import com.chessking.app.data.boardSkins
import com.chessking.app.rendering.GameBoardRenderers
import com.chessking.app.ui.components.ChessBoard
import com.chessking.app.ui.components.AudioControls
import com.chessking.app.ui.theme.Gold
import com.chessking.app.ui.theme.GoldLight
import com.chessking.app.ui.theme.Ink
import com.chessking.app.ui.theme.Ivory
import com.chessking.app.ui.theme.Muted
import com.chessking.app.ui.theme.Success
import com.chessking.app.ui.theme.SurfaceRaised
import com.chessking.app.viewmodel.GameUiState

enum class AppScreen { HOME, SETUP, GAME, SKINS, ONLINE }

@Composable
fun ChessKingApp(
    screen: AppScreen,
    gameUiState: GameUiState,
    selectedSkin: Int,
    setupMode: GameMode,
    visualMode: ViewMode,
    onNavigate: (AppScreen) -> Unit,
    onChooseMode: (GameMode) -> Unit,
    onSelectSkin: (Int) -> Unit,
    onSelectVisualMode: (ViewMode) -> Unit,
    onStartGame: (GameConfig) -> Unit,
    onStartOnline: (String, TimeControl, ViewMode) -> Unit,
    onLeaveGame: () -> Unit,
    onSquareTap: (Int) -> Unit,
    onPromote: (PieceType) -> Unit,
    onDismissPromotion: () -> Unit,
    onResign: () -> Unit,
    onRequestViewModeChange: (ViewMode) -> Unit,
    onRespondViewRequest: (Boolean) -> Unit,
) {
    var skinReturnScreen by remember { mutableStateOf(AppScreen.HOME) }
    val navigate: (AppScreen) -> Unit = { destination ->
        if (destination == AppScreen.SKINS) skinReturnScreen = screen
        onNavigate(destination)
    }

    // Home and setup references include their own system chrome, so those two
    // routes own the complete viewport. All functional screens restore Android
    // system bars through this one lifecycle owner.
    val rootView = LocalView.current
    DisposableEffect(screen, rootView) {
        val controller = WindowCompat.getInsetsController(
            (rootView.context as android.app.Activity).window,
            rootView,
        )
        if (screen == AppScreen.HOME) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF101925), Ink, Color(0xFF080C12)),
                ),
            ),
    ) {
        when (screen) {
            AppScreen.HOME -> HomeScreen(onChooseMode, navigate)
            AppScreen.SETUP -> SetupScreen(
                mode = setupMode,
                selectedSkin = selectedSkin,
                viewMode = visualMode,
                onBack = { navigate(AppScreen.HOME) },
                onSkins = { navigate(AppScreen.SKINS) },
                onSelectViewMode = onSelectVisualMode,
                onStart = onStartGame,
            )
            AppScreen.GAME -> GameScreen(
                state = gameUiState,
                skinIndex = selectedSkin,
                onBack = {
                    onLeaveGame()
                    navigate(AppScreen.HOME)
                },
                onSquareTap = onSquareTap,
                onPromote = onPromote,
                onDismissPromotion = onDismissPromotion,
                onResign = onResign,
                onNewGame = {
                    onLeaveGame()
                    navigate(AppScreen.SETUP)
                },
                onRequestViewModeChange = onRequestViewModeChange,
                onRespondViewRequest = onRespondViewRequest,
            )
            AppScreen.SKINS -> SkinsScreen(
                selected = selectedSkin,
                onSelect = onSelectSkin,
                onBack = { navigate(skinReturnScreen) },
            )
            AppScreen.ONLINE -> OnlineScreen(
                onBack = { navigate(AppScreen.HOME) },
                viewMode = visualMode,
                onSelectViewMode = onSelectVisualMode,
                onStartOnline = onStartOnline,
                onPlayLocal = {
                    onStartGame(
                        GameConfig(
                            mode = GameMode.LOCAL,
                            timeControl = TimeControl.RAPID_10,
                            viewMode = visualMode,
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun HomeScreen(
    onChooseMode: (GameMode) -> Unit,
    onNavigate: (AppScreen) -> Unit,
) {
    // The supplied reference is the source artwork for this screen.  Keeping it as
    // one full-bleed composition preserves every photographic, typographic, and
    // ornamental detail at every density while the transparent hit areas retain
    // the Home screen's working navigation.
    Box(Modifier.fillMaxSize().background(Ink)) {
        Image(
            painter = painterResource(R.drawable.master_the_royal_game),
            contentDescription = "Chess King home",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
        )

        // Match cards: Solo, Multiplayer, and Local.
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.weight(0.398f))
            Box(Modifier.fillMaxWidth().weight(0.103f).clickable { onChooseMode(GameMode.COMPUTER) })
            Spacer(Modifier.weight(0.015f))
            Box(Modifier.fillMaxWidth().weight(0.103f).clickable { onChooseMode(GameMode.ONLINE) })
            Spacer(Modifier.weight(0.015f))
            Box(Modifier.fillMaxWidth().weight(0.103f).clickable { onChooseMode(GameMode.LOCAL) })
            Spacer(Modifier.weight(0.263f))
        }

        // The five destinations displayed in the reference navigation bar.
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(230.dp),
        ) {
            Box(Modifier.weight(1f).fillMaxSize())
            Box(Modifier.weight(1f).fillMaxSize().clickable { onChooseMode(GameMode.COMPUTER) })
            Box(Modifier.weight(1f).fillMaxSize().clickable { onChooseMode(GameMode.ONLINE) })
            Box(Modifier.weight(1f).fillMaxSize())
            Box(Modifier.weight(1f).fillMaxSize().clickable { onNavigate(AppScreen.SKINS) })
        }
    }
}

@Composable
private fun PremiumModeCard(
    icon: String,
    eyebrow: String,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceRaised.copy(alpha = 0.92f)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.07f)),
    ) {
        Row(
            Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(58.dp).background(accent.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(icon, fontSize = 36.sp, color = accent)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(eyebrow, color = accent, fontSize = 10.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(3.dp))
                Text(title, style = MaterialTheme.typography.titleLarge, color = Ivory)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
            Text("›", fontSize = 32.sp, color = accent)
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = GoldLight, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
    }
}

@Composable
private fun SetupScreen(
    mode: GameMode,
    selectedSkin: Int,
    viewMode: ViewMode,
    onBack: () -> Unit,
    onSkins: () -> Unit,
    onSelectViewMode: (ViewMode) -> Unit,
    onStart: (GameConfig) -> Unit,
) {
    var level by remember { mutableIntStateOf(5) }
    var time by remember { mutableStateOf(TimeControl.RAPID_10) }
    var side by remember { mutableStateOf(PieceColor.WHITE) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            ScreenHeader(
                title = if (mode == GameMode.COMPUTER) "Computer Match" else "Two Players",
                subtitle = "TAILOR YOUR GAME",
                onBack = onBack,
            )
        }
        if (mode == GameMode.COMPUTER) {
            item {
                SectionCard("ENGINE STRENGTH") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Level $level", style = MaterialTheme.typography.headlineMedium, color = Ivory)
                            Text(levelLabel(level), color = Gold)
                        }
                        Text("♚", color = Gold, fontSize = 38.sp)
                    }
                    Slider(
                        value = level.toFloat(),
                        onValueChange = { level = it.toInt().coerceIn(1, 10) },
                        valueRange = 1f..10f,
                        steps = 8,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("1  NOVICE", color = Muted, fontSize = 10.sp)
                        Text("KING  10", color = Muted, fontSize = 10.sp)
                    }
                }
            }
        }
        item {
            SectionCard("TIME CONTROL") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimeControl.entries.chunked(4).forEach { rowItems ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowItems.forEach { option ->
                                SelectPill(option.label, time == option, Modifier.weight(1f)) { time = option }
                            }
                            repeat(4 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        if (mode == GameMode.COMPUTER) {
            item {
                SectionCard("PLAY AS") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SelectPill("♔  White", side == PieceColor.WHITE, Modifier.weight(1f)) {
                            side = PieceColor.WHITE
                        }
                        SelectPill("♚  Black", side == PieceColor.BLACK, Modifier.weight(1f)) {
                            side = PieceColor.BLACK
                        }
                    }
                }
            }
        }
        item {
            SectionCard("BOARD") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MiniBoard(selectedSkin)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(boardSkins[selectedSkin].name, color = Ivory, fontWeight = FontWeight.Bold)
                        Text(boardSkins[selectedSkin].subtitle, color = Muted)
                    }
                    TextButton(onClick = onSkins) { Text("CHANGE") }
                }
            }
        }
        item {
            SectionCard("VIEW MODE") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ViewMode.entries.forEach { option ->
                        SelectPill(option.shortLabel, viewMode == option, Modifier.weight(1f)) {
                            onSelectViewMode(option)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (mode == GameMode.ONLINE) "Shared match setting for multiplayer sessions" else "Player preference for local and AI matches",
                    color = Muted,
                    fontSize = 12.sp,
                )
            }
        }
        item {
            Button(
                onClick = {
                    onStart(GameConfig(mode, time, level, side, viewMode))
                },
                modifier = Modifier.fillMaxWidth().height(58.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
            ) {
                Text("BEGIN MATCH  ♚", fontWeight = FontWeight.Black, letterSpacing = 1.sp)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun GameScreen(
    state: GameUiState,
    skinIndex: Int,
    onBack: () -> Unit,
    onSquareTap: (Int) -> Unit,
    onPromote: (PieceType) -> Unit,
    onDismissPromotion: () -> Unit,
    onResign: () -> Unit,
    onNewGame: () -> Unit,
    onRequestViewModeChange: (ViewMode) -> Unit,
    onRespondViewRequest: (Boolean) -> Unit,
    onToggleAudio: (() -> Unit)? = null,
    onToggleMute: (() -> Unit)? = null,
    onToggleOpponentMute: (() -> Unit)? = null,
) {
    val playerIsBlack = state.config.mode != GameMode.LOCAL &&
        state.config.playerColor == PieceColor.BLACK
    val topColor = if (playerIsBlack) PieceColor.WHITE else PieceColor.BLACK
    val bottomColor = topColor.opposite()
    val context = LocalContext.current

    LaunchedEffect(state.outcome) {
        if (state.outcome != null) {
            val toastMessage = outcomeText(state.outcome).uppercase()
            Toast.makeText(context, toastMessage, Toast.LENGTH_LONG).show()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("‹ EXIT", color = Muted) }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (state.config.mode == GameMode.COMPUTER) "LEVEL ${state.config.aiLevel}" else "LOCAL MATCH",
                    color = Gold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                )
                Text(state.config.timeControl.label, color = Muted, fontSize = 12.sp)
            }
            Spacer(Modifier.weight(1f))
            Text("⋮", color = Ivory, fontSize = 24.sp, modifier = Modifier.padding(12.dp))
        }

        PlayerBar(
            name = playerName(state, topColor),
            color = topColor,
            timeMs = if (topColor == PieceColor.WHITE) state.whiteTimeMs else state.blackTimeMs,
            active = state.game.sideToMove == topColor && state.outcome == null,
            thinking = state.isAiThinking && state.game.sideToMove == topColor,
            isAudioEnabled = state.isAudioEnabled,
            isAudioMuted = state.isAudioMuted && state.config.mode == GameMode.ONLINE,
            isOpponentMuted = state.isOpponentMuted && state.config.mode == GameMode.ONLINE,
            onToggleAudio = if (state.config.mode == GameMode.ONLINE) onToggleAudio else null,
            onToggleMute = if (state.config.mode == GameMode.ONLINE) onToggleMute else null,
            onToggleOpponentMute = if (state.config.mode == GameMode.ONLINE) onToggleOpponentMute else null,
        )
        Spacer(Modifier.height(12.dp))
        ViewModeSelector(
            selected = state.viewMode,
            onSelect = onRequestViewModeChange,
            mode = state.config.mode,
        )
        Spacer(Modifier.height(12.dp))
        val renderer = GameBoardRenderers.resolve(state.viewMode)
        renderer.Render(
            game = state.game,
            skin = boardSkins[skinIndex],
            selectedSquare = state.selectedSquare,
            legalTargets = state.legalTargets,
            flipped = playerIsBlack,
            onSquareTap = onSquareTap,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        if (state.viewRequest != null) {
            val isRequester = state.viewRequest.requestedBy == state.config.playerColor
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceRaised.copy(alpha = 0.92f)),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isRequester) {
                            "Request sent: switch to ${state.viewRequest.requestedMode.label}"
                        } else {
                            "${playerName(state, state.viewRequest.requestedBy.opposite())} requested ${state.viewRequest.requestedMode.label}"
                        },
                        color = Ivory,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (isRequester) "Waiting for opponent approval…" else "Accept or decline this display update.",
                        color = Muted,
                    )
                    if (!isRequester) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onRespondViewRequest(true) }, modifier = Modifier.weight(1f)) {
                                Text("Accept")
                            }
                            OutlinedButton(onClick = { onRespondViewRequest(false) }, modifier = Modifier.weight(1f)) {
                                Text("Decline")
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        PlayerBar(
            name = playerName(state, bottomColor),
            color = bottomColor,
            timeMs = if (bottomColor == PieceColor.WHITE) state.whiteTimeMs else state.blackTimeMs,
            active = state.game.sideToMove == bottomColor && state.outcome == null,
            thinking = state.isAiThinking && state.game.sideToMove == bottomColor,
        )
        Spacer(Modifier.weight(1f))
        val lastMove = state.game.moveHistory.lastOrNull()
        Text(
            when {
                state.outcome != null -> outcomeText(state.outcome)
                state.config.mode == GameMode.ONLINE && !state.onlineReady ->
                    state.onlineStatus ?: "Connecting…"
                state.viewStatusMessage != null -> state.viewStatusMessage
                state.isAiThinking -> "The King is calculating…"
                ChessRules.isInCheck(state.game, state.game.sideToMove) -> "Check"
                lastMove != null -> "Last move  ${squareName(lastMove.from)} → ${squareName(lastMove.to)}"
                else -> "White to move"
            },
            color = if (state.outcome != null) GoldLight else Muted,
            fontWeight = if (state.outcome != null) FontWeight.Bold else FontWeight.Normal,
        )
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onResign,
                modifier = Modifier.weight(1f),
                enabled = state.outcome == null,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
            ) { Text("Resign") }
            Button(
                onClick = onNewGame,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
            ) { Text("New game") }
        }
    }

    if (state.pendingPromotion.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = onDismissPromotion,
            containerColor = SurfaceRaised,
            title = { Text("Choose your piece", color = Ivory) },
            text = {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)
                        .forEach { type ->
                            Text(
                                text = when (type) {
                                    PieceType.QUEEN -> "♛"
                                    PieceType.ROOK -> "♜"
                                    PieceType.BISHOP -> "♝"
                                    else -> "♞"
                                },
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onPromote(type) }
                                    .padding(10.dp),
                                fontSize = 40.sp,
                                color = GoldLight,
                            )
                        }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = onDismissPromotion) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ReferenceGameScreen(
    state: GameUiState,
    onBack: () -> Unit,
    onSquareTap: (Int) -> Unit,
    onResign: () -> Unit,
    onNewGame: () -> Unit,
    onRequestViewModeChange: (ViewMode) -> Unit,
) {
    val playerIsBlack = state.config.mode != GameMode.LOCAL &&
        state.config.playerColor == PieceColor.BLACK
    BoxWithConstraints(Modifier.fillMaxSize().background(Ink)) {
        Image(
            painter = painterResource(R.drawable.luxurious_chess_level_5_interface),
            contentDescription = "Chess match in progress",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
        )

        // Header, view selector, and game-management controls.
        Box(
            Modifier.offset(x = maxWidth * 0.03f, y = maxHeight * 0.035f)
                .size(maxWidth * 0.18f, maxHeight * 0.06f)
                .clickable(onClick = onBack),
        )
        Row(
            Modifier.offset(x = maxWidth * 0.08f, y = maxHeight * 0.20f)
                .size(maxWidth * 0.84f, maxHeight * 0.05f),
        ) {
            Box(Modifier.weight(1f).fillMaxSize().clickable { onRequestViewModeChange(ViewMode.TWO_D) })
            Box(Modifier.weight(1f).fillMaxSize().clickable { onRequestViewModeChange(ViewMode.THREE_D) })
        }

        // Board hit grid mirrors the reference board (files a–h, ranks 8–1).
        val boardSize = maxWidth * 0.86f
        val cell = boardSize / 8
        Box(
            Modifier.offset(x = maxWidth * 0.09f, y = maxHeight * 0.275f).size(boardSize),
        ) {
            for (displayRow in 0..7) {
                for (displayFile in 0..7) {
                    val file = if (playerIsBlack) 7 - displayFile else displayFile
                    val rank = if (playerIsBlack) displayRow else 7 - displayRow
                    val square = rank * 8 + file
                    Box(
                        Modifier.offset(x = cell * displayFile, y = cell * displayRow)
                            .size(cell)
                            .clickable { onSquareTap(square) },
                    )
                }
            }
        }
        Row(
            Modifier.offset(x = maxWidth * 0.05f, y = maxHeight * 0.805f)
                .size(maxWidth * 0.90f, maxHeight * 0.055f),
        ) {
            Box(Modifier.weight(1f).fillMaxSize().clickable(onClick = onResign))
            Box(Modifier.weight(1f).fillMaxSize().clickable(onClick = onNewGame))
        }
    }
}

@Composable
private fun PlayerBar(
    name: String,
    color: PieceColor,
    timeMs: Long?,
    active: Boolean,
    thinking: Boolean,
    isAudioEnabled: Boolean = false,
    isAudioMuted: Boolean = false,
    isOpponentMuted: Boolean = false,
    onToggleAudio: (() -> Unit)? = null,
    onToggleMute: (() -> Unit)? = null,
    onToggleOpponentMute: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(42.dp)
                .background(if (active) Gold.copy(alpha = 0.18f) else SurfaceRaised, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (color == PieceColor.WHITE) "♔" else "♚", fontSize = 28.sp, color = Ivory)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = Ivory, fontWeight = FontWeight.Bold)
            Text(
                when {
                    thinking -> "THINKING"
                    active -> "YOUR MOVE"
                    else -> if (color == PieceColor.WHITE) "WHITE" else "BLACK"
                },
                color = if (active) Success else Muted,
                fontSize = 9.sp,
                letterSpacing = 1.1.sp,
            )
        }
        if (onToggleAudio != null) {
            AudioControls(
                isAudioEnabled = isAudioEnabled,
                isAudioMuted = isAudioMuted,
                isOpponentMuted = isOpponentMuted,
                onToggleAudio = onToggleAudio,
                onToggleMute = onToggleMute ?: {},
                onToggleOpponentMute = onToggleOpponentMute ?: {},
            )
            Spacer(Modifier.width(12.dp))
        }
        Text(
            formatClock(timeMs),
            color = if (active) Ivory else Muted,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun SkinsScreen(
    selected: Int,
    onSelect: (Int) -> Unit,
    onBack: () -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Box(Modifier.padding(horizontal = 20.dp)) {
            ScreenHeader("Board Collection", "10 COMPLIMENTARY SKINS", onBack)
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(boardSkins) { index, skin ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onSelect(index) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (index == selected) {
                            Gold.copy(alpha = 0.12f)
                        } else SurfaceRaised.copy(alpha = 0.85f),
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (index == selected) Gold else Color.White.copy(alpha = 0.06f),
                    ),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MiniBoard(index)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(skin.name, color = Ivory, fontWeight = FontWeight.Bold)
                            Text(skin.subtitle, color = Muted, fontSize = 13.sp)
                            Text("FREE", color = Success, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(if (index == selected) "✓" else "›", color = Gold, fontSize = 24.sp)
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun OnlineScreen(
    onBack: () -> Unit,
    viewMode: ViewMode,
    onSelectViewMode: (ViewMode) -> Unit,
    onStartOnline: (String, TimeControl, ViewMode) -> Unit,
    onPlayLocal: () -> Unit,
) {
    var serverUrl by remember { mutableStateOf(BuildConfig.ONLINE_SERVER_URL) }
    var timeControl by remember { mutableStateOf(TimeControl.RAPID_10) }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ScreenHeader("Play Online", "GLOBAL MATCHMAKING", onBack)
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier.size(130.dp).background(
                Brush.radialGradient(listOf(Gold.copy(alpha = 0.28f), Color.Transparent)),
                CircleShape,
            ),
            contentAlignment = Alignment.Center,
        ) {
            Text("♛", fontSize = 82.sp, color = GoldLight)
        }
        Spacer(Modifier.height(26.dp))
        Text("The world is your board", style = MaterialTheme.typography.headlineLarge, color = Ivory)
        Spacer(Modifier.height(10.dp))
        Text(
            "Enter your deployed Chess King server and challenge a live opponent.",
            color = Muted,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(22.dp))
        OutlinedTextField(
            value = serverUrl,
            onValueChange = { serverUrl = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Server URL") },
            placeholder = { Text("wss://chess.example.com") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(TimeControl.BLITZ_5, TimeControl.RAPID_10, TimeControl.RAPID_15).forEach { option ->
                SelectPill(
                    text = option.label,
                    selected = timeControl == option,
                    modifier = Modifier.weight(1f),
                ) {
                    timeControl = option
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { onStartOnline(serverUrl, timeControl, viewMode) },
            enabled = serverUrl.startsWith("ws://") || serverUrl.startsWith("wss://"),
            modifier = Modifier.fillMaxWidth().height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
        ) {
            Text("FIND AN OPPONENT", fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.weight(1f))
        OutlinedButton(
            onClick = onPlayLocal,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            border = BorderStroke(1.dp, Gold.copy(alpha = 0.5f)),
        ) {
            Text("PLAY ON THIS DEVICE", color = Gold)
        }
        Spacer(Modifier.height(26.dp))
    }
}

@Composable
private fun ScreenHeader(title: String, subtitle: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "‹",
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .clickable(onClick = onBack)
                .padding(start = 11.dp),
            color = Ivory,
            fontSize = 34.sp,
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(subtitle, color = Gold, fontSize = 9.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
            Text(title, style = MaterialTheme.typography.headlineMedium, color = Ivory)
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceRaised.copy(alpha = 0.88f)),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(title, color = Gold, fontSize = 10.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun SelectPill(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Gold else Color.White.copy(alpha = 0.05f))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (selected) Ink else Ivory,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MiniBoard(index: Int) {
    val skin = boardSkins[index]
    Column(Modifier.size(54.dp).clip(RoundedCornerShape(8.dp))) {
        repeat(4) { row ->
            Row(Modifier.weight(1f)) {
                repeat(4) { col ->
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .background(if ((row + col) % 2 == 0) skin.light else skin.dark),
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomNavigation(current: AppScreen, onNavigate: (AppScreen) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color(0xF2161E29))
            .navigationBarsPadding()
            .padding(horizontal = 30.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        NavItem("♚", "HOME", current == AppScreen.HOME) { onNavigate(AppScreen.HOME) }
        NavItem("▶", "PLAY", false) { onNavigate(AppScreen.SETUP) }
        NavItem("▦", "SKINS", current == AppScreen.SKINS) { onNavigate(AppScreen.SKINS) }
    }
}

@Composable
private fun NavItem(icon: String, label: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(icon, color = if (selected) Gold else Muted, fontSize = 20.sp)
        Text(label, color = if (selected) Gold else Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

private fun levelLabel(level: Int): String = when (level) {
    1 -> "First Steps"
    2 -> "Apprentice"
    3 -> "Club Beginner"
    4 -> "Club Player"
    5 -> "Challenger"
    6 -> "Advanced"
    7 -> "Expert"
    8 -> "Master"
    9 -> "Grandmaster"
    else -> "The King"
}

private fun playerName(state: GameUiState, color: PieceColor): String {
    if (state.config.mode == GameMode.LOCAL) {
        return if (color == PieceColor.WHITE) "White Player" else "Black Player"
    }
    if (state.config.mode == GameMode.ONLINE) {
        return if (color == state.config.playerColor) "You" else "Online Opponent"
    }
    return if (color == state.config.playerColor) "You" else "Chess King"
}

private fun formatClock(millis: Long?): String {
    if (millis == null) return "∞"
    val totalSeconds = (millis.coerceAtLeast(0) + 999) / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}

private fun outcomeText(outcome: GameOutcome): String = when (outcome.reason) {
    GameEnd.CHECKMATE -> "Checkmate · ${outcome.winner?.name?.lowercase()?.replaceFirstChar { it.uppercase() }} wins"
    GameEnd.TIMEOUT -> "Time · ${outcome.winner?.name?.lowercase()?.replaceFirstChar { it.uppercase() }} wins"
    GameEnd.RESIGNATION -> "Resignation · ${outcome.winner?.name?.lowercase()?.replaceFirstChar { it.uppercase() }} wins"
    GameEnd.STALEMATE -> "Draw by stalemate"
    GameEnd.FIFTY_MOVE_RULE -> "Draw by fifty-move rule"
    GameEnd.THREEFOLD_REPETITION -> "Draw by repetition"
    GameEnd.INSUFFICIENT_MATERIAL -> "Draw by insufficient material"
}

@Composable
private fun ViewModeSelector(
    selected: ViewMode,
    onSelect: (ViewMode) -> Unit,
    mode: GameMode,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceRaised.copy(alpha = 0.9f)),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (mode == GameMode.ONLINE) "Shared match view" else "Display mode",
                color = Gold,
                fontSize = 10.sp,
                letterSpacing = 1.4.sp,
                fontWeight = FontWeight.Bold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ViewMode.entries.forEach { option ->
                    SelectPill(
                        text = option.label,
                        selected = selected == option,
                        modifier = Modifier.weight(1f),
                    ) { onSelect(option) }
                }
            }
        }
    }
}
