package com.chessking.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.chessking.app.R
import com.chessking.app.chess.Color
import com.chessking.app.chess.Piece
import com.chessking.app.chess.PieceType

/** The flat piece used on the 2D board and wherever the app shows a piece. */
@Composable
fun PieceImage(piece: Piece, modifier: Modifier = Modifier, contentDescription: String? = null) {
    Image(painterResource(pieceDrawable(piece)), contentDescription, modifier)
}

val Piece.spokenName: String get() = "${color.name.lowercase()} ${type.name.lowercase()}"

@DrawableRes
private fun pieceDrawable(piece: Piece): Int = if (piece.color == Color.WHITE) when (piece.type) {
    PieceType.KING -> R.drawable.piece_white_king
    PieceType.QUEEN -> R.drawable.piece_white_queen
    PieceType.ROOK -> R.drawable.piece_white_rook
    PieceType.BISHOP -> R.drawable.piece_white_bishop
    PieceType.KNIGHT -> R.drawable.piece_white_knight
    PieceType.PAWN -> R.drawable.piece_white_pawn
} else when (piece.type) {
    PieceType.KING -> R.drawable.piece_black_king
    PieceType.QUEEN -> R.drawable.piece_black_queen
    PieceType.ROOK -> R.drawable.piece_black_rook
    PieceType.BISHOP -> R.drawable.piece_black_bishop
    PieceType.KNIGHT -> R.drawable.piece_black_knight
    PieceType.PAWN -> R.drawable.piece_black_pawn
}
