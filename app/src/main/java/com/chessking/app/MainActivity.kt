package com.chessking.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chessking.app.data.GameConfig
import com.chessking.app.data.GameMode
import com.chessking.app.data.ViewMode
import com.chessking.app.ui.screens.AppScreen
import com.chessking.app.ui.screens.ChessKingApp
import com.chessking.app.ui.theme.ChessKingTheme
import com.chessking.app.viewmodel.GameViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ChessKingTheme {
                val gameViewModel: GameViewModel = viewModel()
                val gameUiState by gameViewModel.uiState.collectAsStateWithLifecycle()
                var screen by remember { mutableStateOf(AppScreen.HOME) }
                var setupMode by remember { mutableStateOf(GameMode.COMPUTER) }
                var selectedSkin by remember { mutableIntStateOf(0) }
                var visualMode by remember { mutableStateOf(ViewMode.TWO_D) }

                ChessKingApp(
                    screen = screen,
                    gameUiState = gameUiState,
                    selectedSkin = selectedSkin,
                    setupMode = setupMode,
                    visualMode = visualMode,
                    onNavigate = { screen = it },
                    onChooseMode = {
                        setupMode = it
                        screen = if (it == GameMode.ONLINE) AppScreen.ONLINE else AppScreen.SETUP
                    },
                    onSelectSkin = { selectedSkin = it },
                    onSelectVisualMode = { visualMode = it },
                    onStartGame = { config: GameConfig ->
                        gameViewModel.startGame(config)
                        screen = AppScreen.GAME
                    },
                    onStartOnline = { url, timeControl, viewMode ->
                        gameViewModel.startOnlineGame(url, timeControl, viewMode)
                        screen = AppScreen.GAME
                    },
                    onLeaveGame = gameViewModel::leaveGame,
                    onSquareTap = gameViewModel::tapSquare,
                    onPromote = gameViewModel::choosePromotion,
                    onDismissPromotion = gameViewModel::dismissPromotion,
                    onResign = gameViewModel::resign,
                    onClaimDraw = gameViewModel::claimDraw,
                    onUndo = gameViewModel::undoLastMove,
                    onHint = gameViewModel::requestHint,
                    onAnalysis = gameViewModel::requestAnalysis,
                    onRequestViewModeChange = gameViewModel::requestViewModeChange,
                    onRespondViewRequest = gameViewModel::respondToViewRequest,
                )
            }
        }
    }
}
