package com.chessking.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chessking.app.ui.screens.ChessKingApp
import com.chessking.app.ui.theme.ChessKingTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ChessKingTheme {
                ChessKingApp(gameViewModel = viewModel(), accountViewModel = viewModel(), puzzleViewModel = viewModel())
            }
        }
    }
}
