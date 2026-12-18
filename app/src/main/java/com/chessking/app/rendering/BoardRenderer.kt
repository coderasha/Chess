package com.chessking.app.rendering

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.chessking.app.chess.GameState
import com.chessking.app.chess.Piece
import com.chessking.app.chess.PieceType
import com.chessking.app.chess.Color as PieceColor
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
        PerspectiveChessBoard(
            game = game,
            selectedSquare = selectedSquare,
            legalTargets = legalTargets,
            flipped = flipped,
            onSquareTap = onSquareTap,
            modifier = modifier.padding(horizontal = 2.dp),
        )
    }
}

/**
 * A playable oblique board rather than a flat board with a 3D filter. Square
 * polygons, hit testing, highlights, labels, and pieces all use the same
 * perspective geometry, so a move remains accurate and legible in 3D mode.
 */
@Composable
private fun PerspectiveChessBoard(
    game: GameState,
    selectedSquare: Int?,
    legalTargets: Set<Int>,
    flipped: Boolean,
    onSquareTap: (Int) -> Unit,
    modifier: Modifier,
) {
    BoxWithConstraints(
        modifier = modifier.pointerInput(game, flipped) {
            detectTapGestures { tap ->
                val normalizedY = tap.y / size.height
                val row = (((normalizedY - 0.06f) / 0.84f) * 8f).toInt()
                if (row !in 0..7) return@detectTapGestures
                val centerT = (row + .5f) / 8f
                val left = .10f * (1f - centerT) + .015f * centerT
                val right = .90f * (1f - centerT) + .985f * centerT
                val fileOnScreen = ((tap.x / size.width - left) / (right - left) * 8f).toInt()
                if (fileOnScreen !in 0..7) return@detectTapGestures
                val file = if (flipped) 7 - fileOnScreen else fileOnScreen
                val rank = if (flipped) row else 7 - row
                onSquareTap(rank * 8 + file)
            }
        },
    ) {
        val boardTop = maxHeight * .06f
        val boardBottom = maxHeight * .90f
        val rowHeight = (boardBottom - boardTop) / 8
        Canvas(Modifier.matchParentSize()) {
            fun point(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x * size.width, y * size.height)
            fun trapezoid(leftTop: androidx.compose.ui.geometry.Offset, rightTop: androidx.compose.ui.geometry.Offset, leftBottom: androidx.compose.ui.geometry.Offset, rightBottom: androidx.compose.ui.geometry.Offset): Path = Path().apply {
                moveTo(leftTop.x, leftTop.y); lineTo(rightTop.x, rightTop.y); lineTo(rightBottom.x, rightBottom.y); lineTo(leftBottom.x, leftBottom.y); close()
            }
            // Deep walnut plinth and its fine gold inlay.
            drawPath(
                trapezoid(point(.06f, .035f), point(.94f, .035f), point(0f, .935f), point(1f, .935f)),
                Color(0xFF2A1309),
            )
            drawPath(
                trapezoid(point(.085f, .052f), point(.915f, .052f), point(.026f, .915f), point(.974f, .915f)),
                Color(0xFF6D3212),
                style = Stroke(width = 2.2.dp.toPx()),
            )
            for (displayRow in 0..7) {
                val topT = displayRow / 8f
                val bottomT = (displayRow + 1) / 8f
                val leftTop = .10f * (1 - topT) + .015f * topT
                val rightTop = .90f * (1 - topT) + .985f * topT
                val leftBottom = .10f * (1 - bottomT) + .015f * bottomT
                val rightBottom = .90f * (1 - bottomT) + .985f * bottomT
                for (displayFile in 0..7) {
                    val file = if (flipped) 7 - displayFile else displayFile
                    val rank = if (flipped) displayRow else 7 - displayRow
                    val index = rank * 8 + file
                    val fractionLeft = displayFile / 8f
                    val fractionRight = (displayFile + 1) / 8f
                    val path = trapezoid(
                        point(leftTop + (rightTop - leftTop) * fractionLeft, .06f + .84f * topT),
                        point(leftTop + (rightTop - leftTop) * fractionRight, .06f + .84f * topT),
                        point(leftBottom + (rightBottom - leftBottom) * fractionLeft, .06f + .84f * bottomT),
                        point(leftBottom + (rightBottom - leftBottom) * fractionRight, .06f + .84f * bottomT),
                    )
                    val light = (file + rank) % 2 == 1
                    val color = when {
                        index == selectedSquare -> Color(0xFFFFB52F)
                        index in legalTargets -> Color(0xFF668D2A)
                        light -> Color(0xFFD39B5D)
                        else -> Color(0xFF512713)
                    }
                    drawPath(path, color)
                    drawPath(path, Color(0x33211208), style = Stroke(width = 0.7.dp.toPx()))
                }
            }
        }
        // Pieces are positioned on the exact same interpolated cells as Canvas.
        for (displayRow in 0..7) {
            val rowCenter = (displayRow + .5f) / 8f
            val left = maxWidth * (.10f * (1f - rowCenter) + .015f * rowCenter)
            val right = maxWidth * (.90f * (1f - rowCenter) + .985f * rowCenter)
            val cellWidth = (right - left) / 8
            val scale = .72f + rowCenter * .28f
            for (displayFile in 0..7) {
                val file = if (flipped) 7 - displayFile else displayFile
                val rank = if (flipped) displayRow else 7 - displayRow
                val piece = game.board[rank * 8 + file] ?: continue
                Box(
                    Modifier.offset(left + cellWidth * displayFile, boardTop + rowHeight * displayRow)
                        .size(cellWidth, rowHeight),
                    contentAlignment = Alignment.Center,
                ) { PerspectivePiece(piece, rowHeight.value * scale) }
            }
        }
    }
}

@Composable
private fun PerspectivePiece(piece: Piece, cellHeight: Float) {
    val glyph = when (piece.type) {
        PieceType.KING -> "♚"; PieceType.QUEEN -> "♛"; PieceType.ROOK -> "♜"
        PieceType.BISHOP -> "♝"; PieceType.KNIGHT -> "♞"; PieceType.PAWN -> "♟"
    }
    val white = piece.color == PieceColor.WHITE
    val fill = if (white) Color(0xFFFFE3AA) else Color(0xFF15110F)
    val outline = if (white) Color(0xFF5B3012) else Color(0xFFD8A354)
    val fontSize = (cellHeight * .84f).sp
    Text(glyph, style = TextStyle(fontSize = fontSize, color = Color.Black.copy(alpha = .42f), drawStyle = Stroke(cellHeight * .085f)), modifier = Modifier.offset(y = 2.dp))
    Text(glyph, style = TextStyle(fontSize = fontSize, color = outline, drawStyle = Stroke(cellHeight * .047f), fontWeight = FontWeight.Bold))
    Text(glyph, style = TextStyle(fontSize = fontSize, color = fill, fontWeight = FontWeight.Bold))
}

object GameBoardRenderers {
    fun resolve(mode: ViewMode): GameBoardRenderer = when (mode) {
        ViewMode.TWO_D -> TwoDGameBoardRenderer
        ViewMode.THREE_D -> ThreeDGameBoardRenderer
    }
}
