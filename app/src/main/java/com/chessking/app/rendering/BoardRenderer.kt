package com.chessking.app.rendering

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessking.app.R
import com.chessking.app.chess.Color as PieceColor
import com.chessking.app.chess.GameState
import com.chessking.app.chess.PieceType
import com.chessking.app.data.BoardSkin
import com.chessking.app.data.ViewMode
import com.chessking.app.ui.components.ChessBoard
import kotlin.math.floor
import kotlin.math.roundToInt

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

// The board in perspective, as fractions of the view: narrower at the far edge.
private const val TOP = .05f
private const val BOTTOM = .90f
private const val ROW = (BOTTOM - TOP) / 8
private fun leftEdge(depth: Float) = .12f + (.06f - .12f) * depth
private fun squareWidth(depth: Float) = (1f - 2 * leftEdge(depth)) / 8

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
    val resources = LocalContext.current.resources
    val atlas = remember(resources) {
        // Mipmaps keep the edges smooth when the artwork is drawn much smaller than it is.
        ImageBitmap.imageResource(resources, R.drawable.pieces_3d).also { it.asAndroidBitmap().setHasMipMap(true) }
    }
    val lastMove = game.moveHistory.lastOrNull()
    fun squareAt(displayRow: Int, displayFile: Int): Int {
        val file = if (flipped) 7 - displayFile else displayFile
        val rank = if (flipped) displayRow else 7 - displayRow
        return rank * 8 + file
    }
    val currentTap by rememberUpdatedState(onSquareTap)

    BoxWithConstraints(
        modifier = modifier.pointerInput(flipped) {
            detectTapGestures { tap ->
                val row = floor((tap.y / size.height - TOP) / ROW).toInt()
                if (row !in 0..7) return@detectTapGestures
                val depth = (row + .5f) / 8f
                val file = floor((tap.x / size.width - leftEdge(depth)) / squareWidth(depth)).toInt()
                if (file in 0..7) currentTap(squareAt(row, file))
            }
        },
    ) {
        Canvas(Modifier.matchParentSize()) {
            fun point(x: Float, y: Float) = Offset(x * size.width, y * size.height)
            fun quad(a: Offset, b: Offset, c: Offset, d: Offset) = Path().apply {
                moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close()
            }
            // Walnut frame with a fine gold inlay.
            drawPath(quad(point(.05f, .015f), point(.95f, .015f), point(1f, .965f), point(0f, .965f)), Color(0xFF2E170C))
            drawPath(
                quad(point(.062f, .027f), point(.938f, .027f), point(.987f, .953f), point(.013f, .953f)),
                Color(0xFF9A6A32),
                style = Stroke(width = 1.2.dp.toPx()),
            )
            for (row in 0..7) {
                val far = row / 8f
                val near = (row + 1) / 8f
                val center = (row + .5f) / 8f
                for (column in 0..7) {
                    val index = squareAt(row, column)
                    val path = quad(
                        point(leftEdge(far) + squareWidth(far) * column, TOP + ROW * row),
                        point(leftEdge(far) + squareWidth(far) * (column + 1), TOP + ROW * row),
                        point(leftEdge(near) + squareWidth(near) * (column + 1), TOP + ROW * (row + 1)),
                        point(leftEdge(near) + squareWidth(near) * column, TOP + ROW * (row + 1)),
                    )
                    val light = (index % 8 + index / 8) % 2 == 1
                    drawPath(path, if (light) Color(0xFFE2BD8C) else Color(0xFF8A5230))
                    if (index == lastMove?.from || index == lastMove?.to) drawPath(path, Color(0x66F2B632))
                    if (index == selectedSquare) {
                        drawPath(path, Color(0x66FFC23C))
                        drawPath(path, Color(0xFFFFD98A), style = Stroke(width = 2.dp.toPx()))
                    }
                    if (index in legalTargets && game.board[index] == null) {
                        val radius = size.width * squareWidth(center) * .15f
                        val middle = point(leftEdge(center) + squareWidth(center) * (column + .5f), TOP + ROW * (row + .5f))
                        drawOval(Color(0x73000000), middle - Offset(radius, radius * .8f), Size(radius * 2, radius * 1.6f))
                    }
                }
            }
            // From the far side to the near side, so closer pieces overlap those behind them.
            for (row in 0..7) {
                val center = (row + .5f) / 8f
                val cell = size.width * squareWidth(center)
                for (column in 0..7) {
                    val index = squareAt(row, column)
                    val piece = game.board[index] ?: continue
                    val foot = point(leftEdge(center) + squareWidth(center) * (column + .5f), TOP + ROW * (row + .88f))
                    if (index in legalTargets) {
                        drawOval(
                            Color(0xFFD8402B),
                            foot - Offset(cell * .42f, cell * .34f),
                            Size(cell * .84f, cell * .42f),
                            style = Stroke(width = 3.dp.toPx()),
                        )
                    }
                    drawOval(Color(0x59000000), foot - Offset(cell * .36f, cell * .17f), Size(cell * .78f, cell * .24f))
                    val height = (cell * 1.36f).roundToInt()
                    val width = height * PIECE_WIDTH / PIECE_HEIGHT
                    drawImage(
                        image = atlas,
                        srcOffset = IntOffset(
                            ATLAS_ORDER.indexOf(piece.type) * PIECE_WIDTH,
                            if (piece.color == PieceColor.BLACK) 0 else PIECE_HEIGHT,
                        ),
                        srcSize = IntSize(PIECE_WIDTH, PIECE_HEIGHT),
                        dstOffset = IntOffset((foot.x - width / 2f).roundToInt(), (foot.y - height * .975f).roundToInt()),
                        dstSize = IntSize(width, height),
                        filterQuality = FilterQuality.High,
                    )
                }
            }
        }
        // Coordinates sit on the frame, not over playable squares.
        for (row in 0..7) {
            val center = (row + .5f) / 8f
            BoardLabel(
                "${squareAt(row, 0) / 8 + 1}",
                Modifier.offset(maxWidth * (leftEdge(center) - .058f), maxHeight * (TOP + ROW * row))
                    .size(maxWidth * .055f, maxHeight * ROW),
            )
        }
        for (column in 0..7) {
            BoardLabel(
                "${'a' + squareAt(0, column) % 8}",
                Modifier.offset(maxWidth * (leftEdge(1f) + squareWidth(1f) * column), maxHeight * BOTTOM)
                    .size(maxWidth * squareWidth(1f), maxHeight * .052f),
            )
        }
    }
}

@Composable
private fun BoardLabel(text: String, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Text(text, color = Color(0xFFF0CB88), fontSize = 12.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold)
    }
}

// pieces_3d.webp has one row per color, black first.
private const val PIECE_WIDTH = 256
private const val PIECE_HEIGHT = 384
private val ATLAS_ORDER =
    listOf(PieceType.KING, PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT, PieceType.PAWN)

object GameBoardRenderers {
    fun resolve(mode: ViewMode): GameBoardRenderer = when (mode) {
        ViewMode.TWO_D -> TwoDGameBoardRenderer
        ViewMode.THREE_D -> ThreeDGameBoardRenderer
    }
}
