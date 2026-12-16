package com.chessking.app.rendering

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.chessking.app.chess.GameState
import com.chessking.app.data.BoardSkin
import com.chessking.app.data.ViewMode
import com.chessking.app.ui.components.ChessBoard

interface GameBoardRenderer {
    @Composable
    fun Render(
        game: GameState,
        skin: BoardSkin,
        selectedSquare: Int?,
        legalTargets: Set<Int>,
        flipped: Boolean,
        onSquareTap: (Int) -> Unit,
        modifier: Modifier,
    )
}

object TwoDGameBoardRenderer : GameBoardRenderer {
    @Composable
    override fun Render(
        game: GameState,
        skin: BoardSkin,
        selectedSquare: Int?,
        legalTargets: Set<Int>,
        flipped: Boolean,
        onSquareTap: (Int) -> Unit,
        modifier: Modifier,
    ) {
        ChessBoard(
            game = game,
            skin = skin,
            selectedSquare = selectedSquare,
            legalTargets = legalTargets,
            flipped = flipped,
            onSquareTap = onSquareTap,
            modifier = modifier,
        )
    }
}

object ThreeDGameBoardRenderer : GameBoardRenderer {
    @Composable
    override fun Render(
        game: GameState,
        skin: BoardSkin,
        selectedSquare: Int?,
        legalTargets: Set<Int>,
        flipped: Boolean,
        onSquareTap: (Int) -> Unit,
        modifier: Modifier,
    ) {
        Box(
            modifier = modifier
                .padding(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.15f), RoundedCornerShape(20.dp)),
            )
            ChessBoard(
                game = game,
                skin = skin,
                selectedSquare = selectedSquare,
                legalTargets = legalTargets,
                flipped = flipped,
                onSquareTap = onSquareTap,
                modifier = Modifier.fillMaxWidth(),
                use3D = true,
            )
        }
    }
}

object GameBoardRenderers {
    fun resolve(mode: ViewMode): GameBoardRenderer = when (mode) {
        ViewMode.TWO_D -> TwoDGameBoardRenderer
        ViewMode.THREE_D -> ThreeDGameBoardRenderer
    }
}
