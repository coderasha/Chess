package com.chessking.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.zIndex
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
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
    onClaimDraw: () -> Unit,
    onUndo: () -> Unit,
    onHint: () -> Unit,
    onAnalysis: () -> Unit,
    onRequestViewModeChange: (ViewMode) -> Unit,
    onRespondViewRequest: (Boolean) -> Unit,
) {
    var skinReturnScreen by remember { mutableStateOf(AppScreen.HOME) }
    var setupLevel by rememberSaveable { mutableIntStateOf(5) }
    var setupTimeName by rememberSaveable { mutableStateOf(TimeControl.RAPID_10.name) }
    var setupPlaysWhite by rememberSaveable { mutableStateOf(true) }
    val setupTime = runCatching { TimeControl.valueOf(setupTimeName) }.getOrDefault(TimeControl.RAPID_10)
    val setupSide = if (setupPlaysWhite) PieceColor.WHITE else PieceColor.BLACK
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
        if (screen == AppScreen.HOME || screen == AppScreen.SETUP || screen == AppScreen.GAME) {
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
                level = setupLevel,
                time = setupTime,
                side = setupSide,
                onLevel = { setupLevel = it },
                onTime = { setupTimeName = it.name },
                onSide = { setupPlaysWhite = it == PieceColor.WHITE },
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
                onClaimDraw = onClaimDraw,
                onUndo = onUndo,
                onHint = onHint,
                onAnalysis = onAnalysis,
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
    // The supplied art was composed at 840 × 1871.  Preserve that ratio instead
    // of stretching it on common 16:9 devices; touch regions use this same frame.
    BoxWithConstraints(Modifier.fillMaxSize().background(Ink)) {
        val artworkWidth = minOf(maxWidth, maxHeight * (840f / 1871f))
        Image(
            painter = painterResource(R.drawable.master_the_royal_game),
            contentDescription = "Chess King home",
            modifier = Modifier.width(artworkWidth).fillMaxSize().align(Alignment.Center),
            contentScale = ContentScale.FillHeight,
        )

        // Match cards: Solo, Multiplayer, and Local.
        Column(Modifier.width(artworkWidth).fillMaxSize().align(Alignment.Center)) {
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
                .width(artworkWidth)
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
    level: Int,
    time: TimeControl,
    side: PieceColor,
    onLevel: (Int) -> Unit,
    onTime: (TimeControl) -> Unit,
    onSide: (PieceColor) -> Unit,
    onBack: () -> Unit,
    onSkins: () -> Unit,
    onSelectViewMode: (ViewMode) -> Unit,
    onStart: (GameConfig) -> Unit,
) {
    if (mode != GameMode.COMPUTER) {
        NativeSetupScreen(
            mode, selectedSkin, viewMode, level, time, side,
            onLevel, onTime, onSide, onBack, onSkins, onSelectViewMode, onStart,
        )
        return
    }
    val config = GameConfig(mode, time, level, side, viewMode)
    // The surrounding artwork is a fixed composition, but the engine panel is
    // deliberately live. It must completely replace the Level 5 artwork at every
    // setting; partial overlays leave a stale digit and a second slider thumb.
    BoxWithConstraints(Modifier.fillMaxSize().background(Ink)) {
        val artworkWidth = minOf(maxWidth, maxHeight * (840f / 1871f))
        val artworkLeft = (maxWidth - artworkWidth) / 2
        Image(
            painter = painterResource(R.drawable.elegant_chess_match_setup_ui),
            contentDescription = "Computer match setup",
            modifier = Modifier.width(artworkWidth).fillMaxSize().align(Alignment.Center),
            contentScale = ContentScale.FillHeight,
        )

        val screenWidth = artworkWidth
        val screenHeight = maxHeight
        fun place(x: Float, y: Float, width: Float, height: Float): Modifier =
            Modifier
                .offset(x = artworkLeft + screenWidth * x, y = screenHeight * y)
                .size(width = screenWidth * width, height = screenHeight * height)
                .zIndex(2f)

        Box(
            place(0.03f, 0.045f, 0.14f, 0.055f)
                .clickable(onClick = onBack)
                .semantics { role = Role.Button; contentDescription = "Back" },
        )

        BoxWithConstraints(
            place(0.075f, 0.181f, 0.48f, 0.065f)
                .clip(RoundedCornerShape(5.dp))
                .background(Color(0xFF211C15)),
        ) levelValue@{
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                Text(
                    "Level $level",
                    color = Color(0xFFF4F0E6),
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = (this@levelValue.maxHeight.value * 0.43f).sp,
                )
                Text(
                    levelLabel(level),
                    color = Color(0xFFE2B15A),
                    fontSize = (this@levelValue.maxHeight.value * 0.27f).sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        EngineStrengthSlider(
            level = level,
            onLevel = onLevel,
            paint = true,
            modifier = place(0.085f, 0.246f, 0.83f, 0.040f),
        )

        val timeX = floatArrayOf(0.0905f, 0.3012f, 0.5155f, 0.7321f)
        // Keep the custom artwork layout in sync with the available presets.
        // Increment controls add a third row.
        val timeY = floatArrayOf(0.3920f, 0.4409f, 0.4898f)
        val showTimeChrome = time != TimeControl.RAPID_10
        TimeControl.entries.forEachIndexed { index, control ->
            val column = index % 4
            val row = index / 4
            val spot = place(timeX[column], timeY[row], 0.186f, 0.0365f)
            if (showTimeChrome) {
                ArtworkChoice(control.label, time == control, spot) { onTime(control) }
            } else {
                Box(
                    spot
                        .clickable { onTime(control) }
                        .semantics {
                            role = Role.Button
                            selected = time == control
                            contentDescription = control.label
                        },
                )
            }
        }

        val showSideChrome = side != PieceColor.WHITE
        listOf(
            Triple(PieceColor.WHITE, "White", floatArrayOf(0.078f, 0.551f, 0.417f, 0.047f)),
            Triple(PieceColor.BLACK, "Black", floatArrayOf(0.516f, 0.551f, 0.407f, 0.047f)),
        ).forEach { (color, label, box) ->
            val spot = place(box[0], box[1], box[2], box[3])
            if (showSideChrome) {
                ArtworkChoice(if (color == PieceColor.WHITE) "♔  White" else "♚  Black", side == color, spot) {
                    onSide(color)
                }
            } else {
                Box(
                    spot
                        .clickable { onSide(color) }
                        .semantics {
                            role = Role.Button
                            selected = side == color
                            contentDescription = "Play as $label"
                        },
                )
            }
        }

        if (selectedSkin != 0) {
            BoxWithConstraints(
                place(0.075f, 0.658f, 0.62f, 0.078f).background(Color(0xFF14120F)),
            ) boardValue@{
                val skin = boardSkins[selectedSkin]
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    MiniBoard(selectedSkin, this@boardValue.maxHeight * 0.78f)
                    Spacer(Modifier.width(this@boardValue.maxWidth * 0.04f))
                    Column(Modifier.weight(1f)) {
                        Text(
                            skin.name,
                            color = Color(0xFFF4F0E6),
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                            fontSize = (this@boardValue.maxHeight.value * 0.32f).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            skin.subtitle,
                            color = Color(0xFFB7A894),
                            fontSize = (this@boardValue.maxHeight.value * 0.22f).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        Box(
            place(0.72f, 0.668f, 0.21f, 0.046f)
                .clickable(onClick = onSkins)
                .semantics { role = Role.Button; contentDescription = "Change board" },
        )

        val showViewChrome = viewMode != ViewMode.TWO_D
        listOf(
            Triple(ViewMode.TWO_D, "2D", floatArrayOf(0.077f, 0.799f, 0.423f, 0.044f)),
            Triple(ViewMode.THREE_D, "3D", floatArrayOf(0.516f, 0.799f, 0.406f, 0.044f)),
        ).forEach { (option, label, box) ->
            val spot = place(box[0], box[1], box[2], box[3])
            if (showViewChrome) {
                ArtworkChoice(label, viewMode == option, spot) { onSelectViewMode(option) }
            } else {
                Box(
                    spot
                        .clickable { onSelectViewMode(option) }
                        .semantics {
                            role = Role.Button
                            selected = viewMode == option
                            contentDescription = "$label view"
                        },
                )
            }
        }

        Box(
            place(0.06f, 0.884f, 0.88f, 0.060f)
                .clickable { onStart(config) }
                .semantics { role = Role.Button; contentDescription = "Start Match" },
        )
    }
}

@Composable
private fun EngineStrengthSlider(
    level: Int,
    onLevel: (Int) -> Unit,
    paint: Boolean,
    modifier: Modifier = Modifier,
) {
    val currentOnLevel by rememberUpdatedState(onLevel)
    fun levelAt(x: Float, width: Float, height: Float): Int {
        if (width <= 0f) return level
        // Hit testing uses the same inset endpoints as the rendered track. This
        // keeps a finger directly over each of the ten tick marks on that level.
        val inset = height * 0.42f
        val fraction = ((x - inset) / (width - inset * 2f)).coerceIn(0f, 1f)
        return (1 + fraction * 9f).roundToInt().coerceIn(1, 10)
    }
    Box(
        modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    currentOnLevel(levelAt(offset.x, size.width.toFloat(), size.height.toFloat()))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    currentOnLevel(levelAt(change.position.x, size.width.toFloat(), size.height.toFloat()))
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = "Engine strength"
                progressBarRangeInfo = ProgressBarRangeInfo(level.toFloat(), 1f..10f, 8)
                setProgress { value ->
                    currentOnLevel(value.roundToInt().coerceIn(1, 10))
                    true
                }
            },
    ) {
        if (paint) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .align(Alignment.Center),
            ) {
                // An opaque base removes the slider baked into the reference
                // artwork, preventing the duplicate-thumb artefact at Level 5+.
                drawRoundRect(
                    color = Color(0xFF211C15),
                    cornerRadius = CornerRadius(size.height * 0.32f, size.height * 0.32f),
                )
                val thumbRadius = size.height * 0.42f
                val left = thumbRadius
                val right = size.width - thumbRadius
                val centerY = size.height / 2f
                val fraction = (level - 1) / 9f
                val thumbX = left + (right - left) * fraction
                val trackHeight = size.height * 0.18f
                val trackTop = centerY - trackHeight / 2f
                drawRoundRect(
                    color = Color(0xFF3A342C),
                    topLeft = Offset(left, trackTop),
                    size = Size(right - left, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f),
                )
                drawRoundRect(
                    color = Color(0xFFE2AE55),
                    topLeft = Offset(left, trackTop),
                    size = Size((thumbX - left).coerceAtLeast(trackHeight), trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f),
                )
                val tickCount = 10
                for (tick in 0 until tickCount) {
                    val tickX = left + (right - left) * (tick / (tickCount - 1f))
                    drawCircle(
                        color = if (tickX <= thumbX) Color(0xFF8A6428) else Color(0xFF6A6258),
                        radius = trackHeight * 0.28f,
                        center = Offset(tickX, centerY),
                    )
                }
                drawCircle(color = Color(0x66F6D48A), radius = thumbRadius * 1.25f, center = Offset(thumbX, centerY))
                drawCircle(color = Color(0xFFFFE7B0), radius = thumbRadius, center = Offset(thumbX, centerY))
                drawCircle(color = Color(0xFFE0A84A), radius = thumbRadius * 0.62f, center = Offset(thumbX, centerY))
            }
        }
    }
}

@Composable
private fun ArtworkChoice(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(percent = 50)
    BoxWithConstraints(
        modifier
            .clip(shape)
            .border(1.dp, if (selected) Color(0xFFFFE3A3) else Color(0xFF4A4034), shape)
            .background(
                if (selected) {
                    Brush.horizontalGradient(listOf(Color(0xFFF8E0A0), Color(0xFFE2AE52), Color(0xFFB8862F)))
                } else {
                    Brush.horizontalGradient(listOf(Color(0xFF322C26), Color(0xFF1A1714)))
                },
            )
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                this.selected = selected
                contentDescription = text
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (selected) Color(0xFF24180C) else Color(0xFFF3EBDD),
            fontWeight = FontWeight.Bold,
            fontSize = (maxHeight.value * 0.40f).coerceAtLeast(11f).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Native fallback retained for future theme variants; the approved route is above. */
@Composable
private fun NativeSetupScreen(
    mode: GameMode,
    selectedSkin: Int,
    viewMode: ViewMode,
    level: Int,
    time: TimeControl,
    side: PieceColor,
    onLevel: (Int) -> Unit,
    onTime: (TimeControl) -> Unit,
    onSide: (PieceColor) -> Unit,
    onBack: () -> Unit,
    onSkins: () -> Unit,
    onSelectViewMode: (ViewMode) -> Unit,
    onStart: (GameConfig) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF071015), Color(0xFF0A0D0F), Color(0xFF17110C))))
            .statusBarsPadding()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp),
    ) {
        item {
            Box(Modifier.fillMaxWidth().height(174.dp)) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.radialGradient(listOf(Gold.copy(alpha = 0.27f), Color.Transparent))),
                )
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(Color(0x401A1712))
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) { Text("‹", color = GoldLight, fontSize = 52.sp, fontWeight = FontWeight.Light) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("TAILOR YOUR GAME", color = GoldLight, fontSize = 14.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(7.dp))
                        Text(if (mode == GameMode.COMPUTER) "Computer Match" else "Two Players", style = MaterialTheme.typography.headlineLarge, color = Ivory)
                    }
                    Text("♞", color = GoldLight, fontSize = 66.sp)
                }
            }
        }
        if (mode == GameMode.COMPUTER) item {
            MatchSection("▣", "ENGINE STRENGTH") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Level $level", style = MaterialTheme.typography.headlineMedium, color = Ivory)
                        Text(levelLabel(level), color = GoldLight, fontSize = 18.sp)
                    }
                    Text("♛", color = GoldLight, fontSize = 48.sp)
                }
                Spacer(Modifier.height(18.dp))
                Slider(
                    value = level.toFloat(),
                    onValueChange = { onLevel(it.roundToInt().coerceIn(1, 10)) },
                    valueRange = 1f..10f,
                    steps = 8,
                    colors = SliderDefaults.colors(
                        thumbColor = GoldLight,
                        activeTrackColor = Gold,
                        inactiveTrackColor = Color(0xFF665C50),
                    ),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Level 1\nNovice", color = Muted, fontSize = 13.sp)
                    Text("Level 10\nGrandmaster", color = Muted, fontSize = 13.sp, textAlign = TextAlign.End)
                }
            }
        }
        item {
            MatchSection("◷", "TIME CONTROL") {
                TimeControl.entries.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        row.forEach { option -> SelectPill(option.label, time == option, Modifier.weight(1f), 68.dp) { onTime(option) } }
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
        if (mode == GameMode.COMPUTER) item {
            MatchSection("♔", "PLAY AS") {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    SelectPill("♔  White", side == PieceColor.WHITE, Modifier.weight(1f), 76.dp) { onSide(PieceColor.WHITE) }
                    SelectPill("♚  Black", side == PieceColor.BLACK, Modifier.weight(1f), 76.dp) { onSide(PieceColor.BLACK) }
                }
            }
        }
        item {
            MatchSection("▦", "BOARD") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MiniBoard(selectedSkin, 104.dp)
                    Spacer(Modifier.width(30.dp))
                    Column(Modifier.weight(1f)) {
                        Text(boardSkins[selectedSkin].name, style = MaterialTheme.typography.headlineSmall, color = Ivory)
                        Text(boardSkins[selectedSkin].subtitle, color = Muted, fontSize = 18.sp)
                    }
                    OutlinedButton(
                        onClick = onSkins,
                        border = BorderStroke(1.dp, GoldLight.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(28.dp),
                    ) { Text("Change  ›", color = Ivory, fontSize = 16.sp) }
                }
            }
        }
        item {
            MatchSection("◉", "VIEW MODE") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    SelectPill("▦  2D", viewMode == ViewMode.TWO_D, Modifier.weight(1f), 76.dp) { onSelectViewMode(ViewMode.TWO_D) }
                    SelectPill("◇  3D", viewMode == ViewMode.THREE_D, Modifier.weight(1f), 76.dp) { onSelectViewMode(ViewMode.THREE_D) }
                }
            }
        }
        item {
            Button(
                onClick = { onStart(GameConfig(mode, time, level, side, viewMode)) },
                modifier = Modifier.fillMaxWidth().height(76.dp), shape = RoundedCornerShape(38.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
                border = BorderStroke(1.dp, GoldLight),
            ) { Text("▶  Start Match", fontSize = 24.sp, fontWeight = FontWeight.Black) }
            Spacer(Modifier.height(40.dp))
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
    onClaimDraw: () -> Unit,
    onUndo: () -> Unit,
    onHint: () -> Unit,
    onAnalysis: () -> Unit,
    onNewGame: () -> Unit,
    onRequestViewModeChange: (ViewMode) -> Unit,
    onRespondViewRequest: (Boolean) -> Unit,
    onToggleAudio: (() -> Unit)? = null,
    onToggleMute: (() -> Unit)? = null,
    onToggleOpponentMute: (() -> Unit)? = null,
) {
    RoyalGameScreen(
        state = state,
        skinIndex = skinIndex,
        onBack = onBack,
        onSquareTap = onSquareTap,
        onPromote = onPromote,
        onDismissPromotion = onDismissPromotion,
        onResign = onResign,
        onClaimDraw = onClaimDraw,
        onNewGame = onNewGame,
        onUndo = onUndo,
        onHint = onHint,
        onAnalysis = onAnalysis,
        onRequestViewModeChange = onRequestViewModeChange,
    )
    return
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
private fun RoyalGameScreen(
    state: GameUiState,
    skinIndex: Int,
    onBack: () -> Unit,
    onSquareTap: (Int) -> Unit,
    onPromote: (PieceType) -> Unit,
    onDismissPromotion: () -> Unit,
    onResign: () -> Unit,
    onClaimDraw: () -> Unit,
    onNewGame: () -> Unit,
    onUndo: () -> Unit,
    onHint: () -> Unit,
    onAnalysis: () -> Unit,
    onRequestViewModeChange: (ViewMode) -> Unit,
) {
    val playerIsBlack = state.config.mode != GameMode.LOCAL &&
        state.config.playerColor == PieceColor.BLACK
    val topColor = if (playerIsBlack) PieceColor.WHITE else PieceColor.BLACK
    val bottomColor = topColor.opposite()
    val skin = boardSkins[skinIndex]
    val status = when {
        state.outcome != null -> outcomeText(state.outcome)
        state.coachMessage != null -> state.coachMessage
        state.isAiThinking -> "Chess King is calculating…"
        ChessRules.isInCheck(state.game, state.game.sideToMove) -> "Check"
        else -> "${if (state.game.sideToMove == PieceColor.WHITE) "White" else "Black"} to move"
    }

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF070807), Color(0xFF17130D), Color(0xFF090A09))),
        ),
    ) {
        // Low-contrast amber pools echo the reference's warm, premium lighting.
        Box(Modifier.fillMaxSize().background(
            Brush.radialGradient(
                colors = listOf(Color(0x4DC8872D), Color.Transparent),
                center = Offset(Float.POSITIVE_INFINITY, 0f), radius = 720f,
            ),
        ))
        Column(
            Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth().height(34.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("‹  Exit", Modifier.clickable(onClick = onBack).padding(5.dp), color = GoldLight, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (state.config.mode == GameMode.COMPUTER) "Level ${state.config.aiLevel}" else "Chess King", color = GoldLight, fontFamily = FontFamily.Serif, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(state.config.timeControl.label, color = Muted, fontSize = 8.sp)
                }
                Spacer(Modifier.weight(1f))
                Text("♛", color = Gold.copy(alpha = 0.65f), fontSize = 22.sp, modifier = Modifier.padding(end = 5.dp))
            }
            RoyalPlayerBar(
                name = playerName(state, topColor), color = topColor,
                time = formatClock(if (topColor == PieceColor.WHITE) state.whiteTimeMs else state.blackTimeMs),
                active = state.game.sideToMove == topColor && state.outcome == null,
                subtitle = if (state.isAiThinking && topColor != state.config.playerColor) "Thinking" else if (topColor == PieceColor.WHITE) "White" else "Black",
            )
            Spacer(Modifier.height(7.dp))
            RoyalViewSelector(state.viewMode, onRequestViewModeChange)
            Spacer(Modifier.height(9.dp))
            Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.TopCenter) {
                Box(
                    Modifier.fillMaxSize()
                        .border(2.dp, Gold.copy(alpha = 0.75f), RoundedCornerShape(7.dp))
                        .padding(2.dp),
                ) {
                    GameBoardRenderers.resolve(state.viewMode).Render(
                        game = state.game, skin = skin, selectedSquare = state.selectedSquare,
                        legalTargets = state.legalTargets, flipped = playerIsBlack,
                        onSquareTap = onSquareTap, modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            RoyalPlayerBar(
                name = playerName(state, bottomColor), color = bottomColor,
                time = formatClock(if (bottomColor == PieceColor.WHITE) state.whiteTimeMs else state.blackTimeMs),
                active = state.game.sideToMove == bottomColor && state.outcome == null,
                subtitle = if (bottomColor == state.config.playerColor) "White · Your move" else if (bottomColor == PieceColor.WHITE) "White" else "Black",
            )
            Text(status, modifier = Modifier.height(24.dp).padding(top = 5.dp), color = if (state.outcome != null) GoldLight else Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Row(Modifier.fillMaxWidth().height(39.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoyalAction("⚑  Resign", false, Modifier.weight(1f), enabled = state.outcome == null, onClick = onResign)
                RoyalAction("Draw", false, Modifier.weight(1f), enabled = state.outcome == null &&
                    (ChessRules.canClaimThreefoldRepetition(state.game) || ChessRules.canClaimFiftyMoveRule(state.game)), onClick = onClaimDraw)
                RoyalAction("▶  New Game", true, Modifier.weight(1f), onClick = onNewGame)
            }
            Spacer(Modifier.height(5.dp))
            Row(Modifier.fillMaxWidth().height(43.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                RoyalTool("↶", "Undo", onUndo, state.config.mode != GameMode.ONLINE && state.game.moveHistory.isNotEmpty())
                Box(Modifier.width(1.dp).height(27.dp).background(Gold.copy(alpha = 0.18f)))
                RoyalTool("♧", "Hint", onHint, state.outcome == null)
                Box(Modifier.width(1.dp).height(27.dp).background(Gold.copy(alpha = 0.18f)))
                RoyalTool("▥", "Analysis", onAnalysis, state.outcome == null)
            }
        }
        state.outcome?.let { outcome ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xB8090A09)),
            )
            Card(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF211B12)),
                border = BorderStroke(1.dp, Gold.copy(alpha = 0.9f)),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 26.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("♛", color = Gold, fontSize = 46.sp)
                    Text(
                        resultHeading(outcome),
                        color = Ivory,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 28.sp,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        outcomeText(outcome),
                        color = GoldLight,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Gold.copy(alpha = 0.35f)))
                    Text(
                        "A royal contest comes to its close.",
                        color = Muted,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = onNewGame,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
                    ) { Text("Play Again", fontWeight = FontWeight.Bold) }
                    TextButton(onClick = onBack) { Text("Return Home", color = GoldLight) }
                }
            }
        }
    }
    if (state.pendingPromotion.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = onDismissPromotion, containerColor = Color(0xFF1C1913),
            title = { Text("Choose promotion", color = Ivory) },
            text = { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT).forEach { type ->
                    Text(when (type) { PieceType.QUEEN -> "♛"; PieceType.ROOK -> "♜"; PieceType.BISHOP -> "♝"; else -> "♞" }, Modifier.clickable { onPromote(type) }.padding(8.dp), color = GoldLight, fontSize = 36.sp)
                }
            } }, confirmButton = {}, dismissButton = { TextButton(onClick = onDismissPromotion) { Text("Cancel") } },
        )
    }
}

@Composable
private fun RoyalPlayerBar(name: String, color: PieceColor, time: String, active: Boolean, subtitle: String) {
    Row(Modifier.fillMaxWidth().height(45.dp).padding(horizontal = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).border(1.dp, Gold.copy(alpha = .55f), CircleShape).background(Color(0xFF231B10), CircleShape), contentAlignment = Alignment.Center) {
            Text(if (color == PieceColor.WHITE) "♔" else "♚", color = GoldLight, fontSize = 20.sp)
        }
        Spacer(Modifier.width(7.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = Ivory, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = if (active) Success else Muted, fontSize = 8.sp)
        }
        Box(Modifier.border(1.dp, Gold.copy(alpha = .55f), RoundedCornerShape(18.dp)).padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text("◷  $time", color = Ivory, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun RoyalViewSelector(selected: ViewMode, onSelect: (ViewMode) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).border(1.dp, Gold.copy(alpha = .38f), RoundedCornerShape(7.dp)).background(Color(0xB814120E)).padding(6.dp)) {
        Text("▣  DISPLAY MODE", color = GoldLight, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            ViewMode.entries.forEach { mode ->
                Box(Modifier.weight(1f).height(27.dp).clip(RoundedCornerShape(5.dp)).background(if (selected == mode) Brush.horizontalGradient(listOf(GoldLight, Gold)) else Brush.horizontalGradient(listOf(Color(0xFF29251D), Color(0xFF171613)))).clickable { onSelect(mode) }, contentAlignment = Alignment.Center) {
                    Text(if (mode == ViewMode.TWO_D) "▦  2D View" else "♜  3D View", color = if (selected == mode) Ink else Ivory, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun RoyalAction(text: String, filled: Boolean, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(22.dp)).border(1.dp, if (filled) GoldLight else Gold.copy(alpha = .6f), RoundedCornerShape(22.dp)).background(if (filled) Brush.horizontalGradient(listOf(GoldLight, Gold, Color(0xFFC18128))) else Brush.horizontalGradient(listOf(Color(0xFF1A1712), Color(0xFF231B10)))).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = if (filled) Ink else GoldLight, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun RoyalTool(icon: String, label: String, onClick: () -> Unit, enabled: Boolean) {
    Column(Modifier.width(62.dp).clip(RoundedCornerShape(7.dp)).clickable(enabled = enabled, onClick = onClick).padding(vertical = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(icon, color = if (enabled) GoldLight else Muted.copy(alpha = .45f), fontSize = 16.sp)
        Text(label, color = if (enabled) Ivory else Muted.copy(alpha = .45f), fontSize = 7.sp)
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

/** The bordered, warm-black panels used by the match setup reference. */
@Composable
private fun MatchSection(
    icon: String,
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xE6111110)),
        shape = RoundedCornerShape(34.dp),
        border = BorderStroke(1.dp, Color(0xFF70583A)),
    ) {
        Column(
            Modifier
                .background(Brush.radialGradient(listOf(Color(0x282F251B), Color.Transparent)))
                .padding(horizontal = 24.dp, vertical = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(icon, color = GoldLight, fontSize = 24.sp)
                Spacer(Modifier.width(14.dp))
                Text(title, color = GoldLight, fontSize = 15.sp, letterSpacing = 2.3.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(16.dp))
            content()
        }
    }
}

@Composable
private fun SelectPill(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    minHeight: Dp = 44.dp,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(minHeight)
            .clip(RoundedCornerShape(20.dp))
            .background(
                if (selected) Brush.horizontalGradient(listOf(GoldLight, Gold, Color(0xFFB77A20)))
                else Brush.horizontalGradient(listOf(Color(0xFF28231E), Color(0xFF1D1B18))),
            )
            .then(if (selected) Modifier else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (selected) Ink else Ivory,
            fontWeight = FontWeight.Bold,
            fontSize = if (minHeight >= 68.dp) 16.sp else 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MiniBoard(index: Int, side: Dp = 54.dp) {
    val skin = boardSkins[index]
    Column(Modifier.size(side).clip(RoundedCornerShape(12.dp))) {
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
    GameEnd.TIMEOUT_DRAW -> "Draw · insufficient mating material"
    GameEnd.RESIGNATION -> "Resignation · ${outcome.winner?.name?.lowercase()?.replaceFirstChar { it.uppercase() }} wins"
    GameEnd.STALEMATE -> "Draw by stalemate"
    GameEnd.FIFTY_MOVE_RULE -> "Draw by fifty-move rule"
    GameEnd.THREEFOLD_REPETITION -> "Draw by repetition"
    GameEnd.SEVENTY_FIVE_MOVE_RULE -> "Draw by seventy-five-move rule"
    GameEnd.FIVEFOLD_REPETITION -> "Draw by fivefold repetition"
    GameEnd.INSUFFICIENT_MATERIAL -> "Draw by insufficient material"
}

private fun resultHeading(outcome: GameOutcome): String = when (outcome.reason) {
    GameEnd.CHECKMATE -> "Checkmate"
    GameEnd.TIMEOUT -> "Time's Up"
    GameEnd.RESIGNATION -> "Game Resigned"
    else -> "Draw"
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
