package com.chessking.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessking.app.chess.GameState
import com.chessking.app.data.BoardSkin

@Composable
fun ChessBoard(
    game: GameState,
    skin: BoardSkin,
    selectedSquare: Int?,
    legalTargets: Set<Int>,
    flipped: Boolean,
    onSquareTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lastMove = game.moveHistory.lastOrNull()
    BoxWithConstraints(modifier = modifier) {
        val cell = maxWidth / 8
        Box(Modifier.size(maxWidth)) {
            for (displayRow in 0..7) {
                for (displayFile in 0..7) {
                    val file = if (flipped) 7 - displayFile else displayFile
                    val rank = if (flipped) displayRow else 7 - displayRow
                    val index = rank * 8 + file
                    val isLight = (file + rank) % 2 == 1
                    val isLastMove = index == lastMove?.from || index == lastMove?.to
                    val isSelected = index == selectedSquare
                    val isTarget = index in legalTargets
                    val background = when {
                        isSelected -> skin.accent.copy(alpha = 0.88f)
                        isLastMove -> skin.accent.copy(alpha = 0.58f)
                        isLight -> skin.light
                        else -> skin.dark
                    }

                    Box(
                        modifier = Modifier
                            .offset(x = cell * displayFile, y = cell * displayRow)
                            .size(cell)
                            .background(background)
                            .clickable { onSquareTap(index) }
                            .then(
                                if (isSelected) Modifier.border(2.dp, skin.accent)
                                else Modifier,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        game.board[index]?.let { piece ->
                            PieceImage(piece, Modifier.size(cell * 0.96f), piece.spokenName)
                        }
                        if (isTarget) {
                            val occupied = game.board[index] != null
                            Box(
                                Modifier
                                    .size(if (occupied) cell * 0.82f else cell * 0.24f)
                                    .then(
                                        if (occupied) Modifier.border(
                                            width = 4.dp,
                                            color = Color.Black.copy(alpha = 0.28f),
                                            shape = CircleShape,
                                        ) else Modifier.background(
                                            Color.Black.copy(alpha = 0.30f),
                                            CircleShape,
                                        ),
                                    )
                                    .clip(CircleShape),
                            )
                        }
                        if (displayFile == 0) {
                            Text(
                                text = "${rank + 1}",
                                modifier = Modifier.align(Alignment.TopStart).padding(start = 2.dp),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isLight) skin.dark else skin.light,
                            )
                        }
                        if (displayRow == 7) {
                            Text(
                                text = "${('a'.code + file).toChar()}",
                                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 2.dp),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isLight) skin.dark else skin.light,
                            )
                        }
                    }
                }
            }
        }
    }
}
