package com.chessking.app.rendering

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessking.app.chess.GameState
import com.chessking.app.chess.Piece
import com.chessking.app.chess.PieceType
import com.chessking.app.chess.Color as PieceColor
import com.chessking.app.R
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
                    drawPath(path, if (light) Color(0xFFD39B5D) else Color(0xFF512713))
                    drawPath(path, Color(0x33211208), style = Stroke(width = 0.7.dp.toPx()))
                    val centerX = size.width * (
                        (leftTop + (rightTop - leftTop) * (fractionLeft + fractionRight) / 2f) +
                            (leftBottom + (rightBottom - leftBottom) * (fractionLeft + fractionRight) / 2f)
                        ) / 2f
                    val centerY = size.height * (.06f + .84f * (topT + bottomT) / 2f)
                    val squareWidth = size.width * (rightBottom - leftBottom) / 8f
                    if (index == selectedSquare) {
                        // The reference keeps the wood visible beneath a soft amber selection halo.
                        drawPath(path, Color(0x44FFB21F))
                        drawPath(path, Color(0xFFFFC34E), style = Stroke(width = 2.1.dp.toPx()))
                    } else if (index in legalTargets) {
                        // A recessed lime target tile and luminous centre dot, matching the 3D reference.
                        drawPath(path, Color(0x70507A1E))
                        drawPath(path, Color(0xB5A4D936), style = Stroke(width = 1.25.dp.toPx()))
                        drawCircle(Color(0x443FFF50), radius = squareWidth * .29f, center = androidx.compose.ui.geometry.Offset(centerX, centerY))
                        drawCircle(Color(0xA06CFF58), radius = squareWidth * .125f, center = androidx.compose.ui.geometry.Offset(centerX, centerY))
                        drawCircle(Color(0xFF9BFF58), radius = squareWidth * .075f, center = androidx.compose.ui.geometry.Offset(centerX, centerY))
                    }
                }
            }
        }
        // Coordinates sit on the board's walnut surround, not over playable
        // squares, so they remain clear at every device size and perspective.
        for (displayRow in 0..7) {
            val rank = if (flipped) displayRow + 1 else 8 - displayRow
            Box(
                Modifier.offset(x = maxWidth * .018f, y = boardTop + rowHeight * displayRow)
                    .size(maxWidth * .065f, rowHeight),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = rank.toString(),
                    color = Color(0xFFFFD476),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        for (displayFile in 0..7) {
            val file = if (flipped) 7 - displayFile else displayFile
            Box(
                Modifier.offset(
                    x = maxWidth * (.015f + .97f * displayFile / 8f),
                    y = maxHeight * .895f,
                ).size(maxWidth * .97f / 8f, maxHeight * .065f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = ('a'.code + file).toChar().toString(),
                    color = Color(0xFFFFD476),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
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
                ) { PerspectivePiece(piece, scale) }
            }
        }
    }
}

@Composable
private fun PerspectivePiece(piece: Piece, depthScale: Float) {
    val resources = LocalContext.current.resources
    val atlas = remember(resources) {
        ImageBitmap.imageResource(resources, R.drawable.royal_3d_piece_atlas)
    }
    val (column, row) = when (piece.color) {
        PieceColor.BLACK -> when (piece.type) {
            PieceType.KING -> 0 to 0; PieceType.QUEEN -> 1 to 0; PieceType.ROOK -> 2 to 0
            PieceType.BISHOP -> 3 to 0; PieceType.KNIGHT -> 0 to 1; PieceType.PAWN -> 1 to 1
        }
        PieceColor.WHITE -> when (piece.type) {
            PieceType.KING -> 2 to 1; PieceType.QUEEN -> 3 to 1; PieceType.ROOK -> 0 to 2
            PieceType.BISHOP -> 1 to 2; PieceType.KNIGHT -> 2 to 2; PieceType.PAWN -> 3 to 2
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val sourceWidth = atlas.width / 4
        val sourceHeight = atlas.height / 3
        val side = (minOf(size.width, size.height) * depthScale).toInt()
        val offset = IntOffset(
            x = ((size.width - side) / 2f).toInt(),
            y = (size.height - side).toInt(),
        )
        drawImage(
            image = atlas,
            srcOffset = IntOffset(column * sourceWidth, row * sourceHeight),
            srcSize = IntSize(sourceWidth, sourceHeight),
            dstOffset = offset,
            dstSize = IntSize(side, side),
        )
    }
}

object GameBoardRenderers {
    fun resolve(mode: ViewMode): GameBoardRenderer = when (mode) {
        ViewMode.TWO_D -> TwoDGameBoardRenderer
        ViewMode.THREE_D -> ThreeDGameBoardRenderer
    }
}
