package com.chessking.app.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chessking.app.audio.GameFeedback
import com.chessking.app.audio.rememberGameSounds
import com.chessking.app.chess.Color as PieceColor
import com.chessking.app.data.GameConfig
import com.chessking.app.data.GameMode
import com.chessking.app.data.TimeControl
import com.chessking.app.online.WELCOME_TOKENS
import com.chessking.app.ui.components.MainNavigation
import com.chessking.app.ui.components.MainTab
import com.chessking.app.ui.components.TokenIcon
import com.chessking.app.ui.components.formatTokens
import com.chessking.app.ui.theme.GoldLight
import com.chessking.app.ui.theme.Ink
import com.chessking.app.ui.theme.Ivory
import com.chessking.app.ui.theme.Muted
import com.chessking.app.ui.theme.SurfaceRaised
import com.chessking.app.viewmodel.AccountViewModel
import com.chessking.app.viewmodel.GameViewModel
import com.chessking.app.viewmodel.PuzzleViewModel

enum class AppScreen(val tab: MainTab? = null) {
    HOME(MainTab.HOME),
    ONLINE(MainTab.COMPETE),
    LEADERBOARD(MainTab.LEADERS),
    LEARN(MainTab.LEARN),
    PROFILE(MainTab.PROFILE),
    SETUP,
    SKINS,
    GAME,
    REVIEW,
    PUZZLES,
    PUZZLE,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChessKingApp(
    gameViewModel: GameViewModel,
    accountViewModel: AccountViewModel,
    puzzleViewModel: PuzzleViewModel,
) {
    val game by gameViewModel.uiState.collectAsStateWithLifecycle()
    val account by accountViewModel.uiState.collectAsStateWithLifecycle()
    val puzzles by puzzleViewModel.uiState.collectAsStateWithLifecycle()
    val savedGame by gameViewModel.savedGame.collectAsStateWithLifecycle()
    val sounds = rememberGameSounds()
    GameFeedback(game, sounds, account.soundOn)

    var screen by rememberSaveable { mutableStateOf(AppScreen.HOME) }
    var skinReturnScreen by rememberSaveable { mutableStateOf(AppScreen.HOME) }
    var setupMode by rememberSaveable { mutableStateOf(GameMode.COMPUTER) }
    var level by rememberSaveable { mutableIntStateOf(5) }
    var time by rememberSaveable { mutableStateOf(TimeControl.RAPID_10) }
    var side by rememberSaveable { mutableStateOf(PieceColor.WHITE) }
    var onlineTime by rememberSaveable { mutableStateOf(TimeControl.RAPID_10) }
    var stake by rememberSaveable { mutableIntStateOf(100) }
    var review by remember { mutableStateOf<GameReview?>(null) }
    var reviewReturnScreen by remember { mutableStateOf(AppScreen.PROFILE) }

    fun openReview(opened: GameReview) {
        reviewReturnScreen = screen
        review = opened
        screen = AppScreen.REVIEW
    }

    fun openSkins() {
        skinReturnScreen = screen
        screen = AppScreen.SKINS
    }

    fun startOnline() {
        val token = accountViewModel.token ?: return
        gameViewModel.startOnlineGame(token, onlineTime, stake, account.viewMode)
        screen = AppScreen.GAME
    }

    fun leaveGame() {
        gameViewModel.leaveGame()
        accountViewModel.refresh()
        screen = if (game.isOnline) AppScreen.ONLINE else AppScreen.HOME
    }

    // The process may have been recreated while a game was on screen.
    LaunchedEffect(Unit) {
        if (screen == AppScreen.GAME && !gameViewModel.hasGame || screen == AppScreen.REVIEW) screen = AppScreen.HOME
        if (screen == AppScreen.PUZZLE) screen = AppScreen.PUZZLES
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { gameViewModel.unpause() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { gameViewModel.pause() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { accountViewModel.refresh() }
    // Stakes move when a match starts and when it ends.
    LaunchedEffect(game.matchStarted, game.outcome) {
        val balance = game.newBalance
        val rating = game.newRating
        if (balance != null && rating != null) accountViewModel.matchEnded(balance, rating)
        else if (game.isOnline && game.matchStarted) accountViewModel.refresh()
    }
    ImmersiveMode(enabled = screen == AppScreen.GAME)

    // The game screen handles Back itself, because leaving may cost tokens.
    BackHandler(enabled = screen != AppScreen.HOME && screen != AppScreen.GAME) {
        screen = when (screen) {
            AppScreen.SKINS -> skinReturnScreen
            AppScreen.REVIEW -> reviewReturnScreen
            AppScreen.PUZZLE -> AppScreen.PUZZLES
            else -> AppScreen.HOME
        }
    }

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF101319), Ink, Color(0xFF0B0A09))),
        ),
    ) {
        val tab = screen.tab
        if (tab != null) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    when (screen) {
                        AppScreen.ONLINE -> if (account.user == null) {
                            AuthScreen(account, accountViewModel)
                        } else {
                            OnlineScreen(
                                account = account,
                                time = onlineTime,
                                stake = stake,
                                onTime = { onlineTime = it },
                                onStake = { stake = it },
                                onViewMode = accountViewModel::selectViewMode,
                                onStart = ::startOnline,
                                onResume = { match ->
                                    accountViewModel.token?.let {
                                        gameViewModel.resumeOnlineGame(it, match, account.viewMode)
                                        screen = AppScreen.GAME
                                    }
                                },
                            )
                        }
                        AppScreen.LEADERBOARD -> LeaderboardScreen(
                            state = account,
                            onLoad = accountViewModel::loadLeaderboard,
                            onSignIn = { screen = AppScreen.PROFILE },
                        )
                        AppScreen.LEARN -> LearnScreen()
                        AppScreen.PROFILE -> if (account.user == null) {
                            AuthScreen(account, accountViewModel)
                        } else {
                            ProfileScreen(account, accountViewModel, onSkins = ::openSkins, onReview = { match ->
                                openReview(
                                    GameReview(
                                        title = "Against ${match.opponent}",
                                        result = "${match.result.label}, ${match.reason}",
                                        moves = match.moves,
                                        flipped = match.color == PieceColor.BLACK,
                                    ),
                                )
                            })
                        }
                        else -> HomeScreen(
                            user = account.user,
                            savedGame = savedGame,
                            onContinue = {
                                gameViewModel.continueSavedGame()
                                if (gameViewModel.hasGame) screen = AppScreen.GAME
                            },
                            onClaimBonus = accountViewModel::claimDailyBonus,
                            onPuzzles = { screen = AppScreen.PUZZLES },
                            onOnline = { screen = AppScreen.ONLINE },
                            onProfile = { screen = AppScreen.PROFILE },
                            onSkins = ::openSkins,
                            onOffline = { mode ->
                                setupMode = mode
                                screen = AppScreen.SETUP
                            },
                        )
                    }
                }
                // The keyboard needs the space more than the tabs do.
                if (!WindowInsets.isImeVisible) MainNavigation(tab) { selected ->
                    accountViewModel.clearFormError()
                    screen = AppScreen.entries.first { it.tab == selected }
                }
            }
        } else when (screen) {
            AppScreen.SETUP -> SetupScreen(
                mode = setupMode,
                selectedSkin = account.selectedSkin,
                viewMode = account.viewMode,
                level = level,
                time = time,
                side = side,
                onLevel = { level = it },
                onTime = { time = it },
                onSide = { side = it },
                onBack = { screen = AppScreen.HOME },
                onSkins = ::openSkins,
                onSelectViewMode = accountViewModel::selectViewMode,
                onStart = {
                    val playerColor = if (setupMode == GameMode.COMPUTER) side else PieceColor.WHITE
                    gameViewModel.startGame(GameConfig(setupMode, time, level, playerColor, account.viewMode))
                    screen = AppScreen.GAME
                },
            )
            AppScreen.SKINS -> SkinsScreen(
                selected = account.selectedSkin,
                onSelect = accountViewModel::selectSkin,
                onBack = { screen = skinReturnScreen },
            )
            AppScreen.PUZZLES -> PuzzleListScreen(
                state = puzzles,
                onOpen = {
                    puzzleViewModel.open(it)
                    screen = AppScreen.PUZZLE
                },
                onBack = { screen = AppScreen.HOME },
            )
            AppScreen.PUZZLE -> PuzzleScreen(
                state = puzzles,
                viewModel = puzzleViewModel,
                skinIndex = account.selectedSkin,
                viewMode = account.viewMode,
                sounds = sounds,
                soundOn = account.soundOn,
                onSound = accountViewModel::setSound,
                onBack = { screen = AppScreen.PUZZLES },
            )
            AppScreen.REVIEW -> review?.let {
                ReviewScreen(it, account.selectedSkin, account.viewMode, onBack = { screen = reviewReturnScreen })
            }
            else -> GameScreen(
                state = game,
                viewModel = gameViewModel,
                skinIndex = account.selectedSkin,
                player = account.user,
                soundOn = account.soundOn,
                onSound = accountViewModel::setSound,
                onReview = {
                    val outcome = game.outcome
                    if (outcome != null) openReview(
                        GameReview(
                            title = "Game review",
                            result = "${resultHeading(game)}. ${outcomeText(game, outcome)}.",
                            moves = game.game.moveHistory,
                            flipped = game.config.mode != GameMode.LOCAL && game.config.playerColor == PieceColor.BLACK,
                        ),
                    )
                },
                onPlayFree = {
                    stake = 0
                    startOnline()
                },
                onPlayComputer = {
                    gameViewModel.leaveGame()
                    setupMode = GameMode.COMPUTER
                    screen = AppScreen.SETUP
                },
                onLeave = ::leaveGame,
                onPlayAgain = {
                    gameViewModel.leaveGame()
                    accountViewModel.refresh()
                    setupMode = if (game.config.mode == GameMode.LOCAL) GameMode.LOCAL else GameMode.COMPUTER
                    screen = if (game.isOnline) AppScreen.ONLINE else AppScreen.SETUP
                },
            )
        }
    }

    val recoveryCode = account.recoveryCode
    if (recoveryCode != null) {
        RecoveryCodeDialog(recoveryCode, accountViewModel::dismissRecoveryCode)
    } else if (account.showWelcome) {
        AlertDialog(
            onDismissRequest = accountViewModel::dismissWelcome,
            containerColor = SurfaceRaised,
            icon = { TokenIcon(56.dp) },
            title = { Text("${formatTokens(WELCOME_TOKENS)} tokens are yours", color = Ivory) },
            text = {
                Text(
                    "Welcome, ${account.user?.username.orEmpty()}. Choose a stake and play someone online: the winner takes both stakes.",
                    color = Muted,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    accountViewModel.dismissWelcome()
                    screen = AppScreen.ONLINE
                }) { Text("Choose a match", color = GoldLight) }
            },
        )
    }
}

@Composable
private fun ImmersiveMode(enabled: Boolean) {
    val view = LocalView.current
    LaunchedEffect(enabled, view) {
        val controller = WindowCompat.getInsetsController((view.context as Activity).window, view)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (enabled) controller.hide(WindowInsetsCompat.Type.systemBars())
        else controller.show(WindowInsetsCompat.Type.systemBars())
    }
}
