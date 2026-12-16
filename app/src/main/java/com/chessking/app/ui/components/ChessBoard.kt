package com.chessking.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.chessking.app.chess.GameState
import com.chessking.app.chess.Piece
import com.chessking.app.chess.PieceType
import com.chessking.app.chess.Color as PieceColor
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
    use3D: Boolean = false,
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
                            if (use3D) {
                                Piece3DView(piece = piece, cellSize = cell)
                            } else {
                                PieceView(piece = piece, cellSize = cell)
                            }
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
                                modifier = Modifier.align(Alignment.TopStart),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isLight) skin.dark else skin.light,
                            )
                        }
                        if (displayRow == 7) {
                            Text(
                                text = "${('a'.code + file).toChar()}",
                                modifier = Modifier.align(Alignment.BottomEnd),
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

/**
 * Renders a piece as a filled silhouette with a contrasting outline. The solid
 * glyphs are used for both colours so light pieces stay legible on light squares.
 */
@Composable
private fun PieceView(piece: Piece, cellSize: Dp) {
    val glyph = pieceGlyph(piece.type)
    val isWhite = piece.color == PieceColor.WHITE
    val fill = if (isWhite) Color(0xFFFCF7EC) else Color(0xFF15181D)
    val outline = if (isWhite) Color(0xFF20242B) else Color(0xFFBFC5CE)
    val fontSize = (cellSize.value * 0.72f).sp

    Box(contentAlignment = Alignment.Center) {
        Text(
            text = glyph,
            style = TextStyle(
                fontSize = fontSize,
                color = outline,
                drawStyle = Stroke(width = cellSize.value * 0.055f),
            ),
        )
        Text(
            text = glyph,
            style = TextStyle(fontSize = fontSize, color = fill),
        )
    }
}

/**
 * Renders a 3D piece with shadow and depth effects for a more polished appearance.
 * Uses layered effects to create dimension and visual hierarchy.
 */
@Composable
private fun Piece3DView(piece: Piece, cellSize: Dp) {
    val glyph = pieceGlyph(piece.type)
    val isWhite = piece.color == PieceColor.WHITE
    
    // Enhanced 3D colors with better contrast and depth
    val fill = if (isWhite) Color(0xFFFCF7EC) else Color(0xFF0D0F13)
    val highlight = if (isWhite) Color(0xFFFFFFFF) else Color(0xFF3A3F47)
    val shadow = if (isWhite) Color(0xFF4A5266) else Color(0xFF000000)
    val outline = if (isWhite) Color(0xFF1A1D22) else Color(0xFFC5CBD8)
    
    val fontSize = (cellSize.value * 0.70f).sp
    val shadowOffset = cellSize.value * 0.06f

    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(cellSize)) {
        // Deep shadow for depth
        Text(
            text = glyph,
            style = TextStyle(
                fontSize = fontSize,
                color = shadow.copy(alpha = 0.35f),
                drawStyle = Stroke(width = cellSize.value * 0.08f),
            ),
            modifier = Modifier.offset(x = shadowOffset.dp, y = shadowOffset.dp),
        )
        
        // Subtle inner shadow for definition
        Text(
            text = glyph,
            style = TextStyle(
                fontSize = fontSize,
                color = shadow.copy(alpha = 0.15f),
                drawStyle = Stroke(width = cellSize.value * 0.12f),
            ),
        )
        
        // Main piece outline
        Text(
            text = glyph,
            style = TextStyle(
                fontSize = fontSize,
                color = outline,
                drawStyle = Stroke(width = cellSize.value * 0.062f),
            ),
        )
        
        // Piece fill with gradient effect (simulated with layering)
        Text(
            text = glyph,
            style = TextStyle(
                fontSize = fontSize,
                color = fill,
            ),
        )
        
        // Subtle highlight for dimension
        Text(
            text = glyph,
            style = TextStyle(
                fontSize = fontSize,
                color = highlight.copy(alpha = if (isWhite) 0.25f else 0.12f),
                drawStyle = Stroke(width = cellSize.value * 0.028f),
            ),
            modifier = Modifier.offset(x = (-shadowOffset * 0.5f).dp, y = (-shadowOffset * 0.5f).dp),
        )
    }
}

private fun pieceGlyph(type: PieceType): String = when (type) {
    PieceType.KING -> "♚"
    PieceType.QUEEN -> "♛"
    PieceType.ROOK -> "♜"
    PieceType.BISHOP -> "♝"
    PieceType.KNIGHT -> "♞"
    PieceType.PAWN -> "♟"
}
