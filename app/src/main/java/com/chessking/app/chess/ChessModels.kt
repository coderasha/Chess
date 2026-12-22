package com.chessking.app.chess

enum class Color { WHITE, BLACK;
    fun opposite() = if (this == WHITE) BLACK else WHITE
}

enum class PieceType(val symbol: Char, val value: Int) {
    KING('K', 20_000),
    QUEEN('Q', 900),
    ROOK('R', 500),
    BISHOP('B', 330),
    KNIGHT('N', 320),
    PAWN('P', 100),
}

data class Piece(val color: Color, val type: PieceType)

data class Move(
    val from: Int,
    val to: Int,
    val promotion: PieceType? = null,
) {
    val coordinateNotation: String
        get() = "${squareName(from)}${squareName(to)}" +
            (promotion?.symbol?.lowercaseChar()?.toString() ?: "")
}

enum class GameEnd {
    CHECKMATE,
    STALEMATE,
    TIMEOUT,
    TIMEOUT_DRAW,
    RESIGNATION,
    FIFTY_MOVE_RULE,
    THREEFOLD_REPETITION,
    SEVENTY_FIVE_MOVE_RULE,
    FIVEFOLD_REPETITION,
    INSUFFICIENT_MATERIAL,
    DRAW_AGREEMENT,
    DISCONNECT,
    ABORTED,
}

data class GameOutcome(
    val reason: GameEnd,
    val winner: Color? = null,
)

data class GameState(
    val board: List<Piece?>,
    val sideToMove: Color = Color.WHITE,
    val whiteCastleKing: Boolean = true,
    val whiteCastleQueen: Boolean = true,
    val blackCastleKing: Boolean = true,
    val blackCastleQueen: Boolean = true,
    val enPassantSquare: Int? = null,
    val halfmoveClock: Int = 0,
    val fullmoveNumber: Int = 1,
    val positionHistory: List<String> = emptyList(),
    val moveHistory: List<Move> = emptyList(),
    val sanHistory: List<String> = emptyList(),
) {
    companion object {
        fun initial(): GameState {
            val board = MutableList<Piece?>(64) { null }
            val backRank = listOf(
                PieceType.ROOK, PieceType.KNIGHT, PieceType.BISHOP, PieceType.QUEEN,
                PieceType.KING, PieceType.BISHOP, PieceType.KNIGHT, PieceType.ROOK,
            )
            for (file in 0..7) {
                board[file] = Piece(Color.WHITE, backRank[file])
                board[8 + file] = Piece(Color.WHITE, PieceType.PAWN)
                board[48 + file] = Piece(Color.BLACK, PieceType.PAWN)
                board[56 + file] = Piece(Color.BLACK, backRank[file])
            }
            val state = GameState(board = board)
            return state.copy(positionHistory = listOf(state.positionKey()))
        }

        fun fromFen(fen: String): GameState {
            val (placement, side, castling, enPassant) = fen.split(' ')
            val board = MutableList<Piece?>(64) { null }
            placement.split('/').forEachIndexed { row, squares ->
                var file = 0
                for (char in squares) {
                    if (char.isDigit()) {
                        file += char.digitToInt()
                    } else {
                        val type = PieceType.entries.first { it.symbol == char.uppercaseChar() }
                        board[square(file++, 7 - row)] = Piece(if (char.isUpperCase()) Color.WHITE else Color.BLACK, type)
                    }
                }
            }
            val state = GameState(
                board = board,
                sideToMove = if (side == "w") Color.WHITE else Color.BLACK,
                whiteCastleKing = 'K' in castling,
                whiteCastleQueen = 'Q' in castling,
                blackCastleKing = 'k' in castling,
                blackCastleQueen = 'q' in castling,
                enPassantSquare = if (enPassant == "-") null else parseSquare(enPassant),
            )
            return state.copy(positionHistory = listOf(state.positionKey()))
        }

        /** Replays [moves] from the starting position. */
        fun after(moves: List<Move>): GameState = moves.fold(initial(), ChessRules::applyMove)
    }

    fun positionKey(): String {
        val state = this
        return buildString {
        board.forEach { piece ->
            append(
                when {
                    piece == null -> '.'
                    piece.color == Color.WHITE -> piece.type.symbol
                    else -> piece.type.symbol.lowercaseChar()
                },
            )
        }
        append(if (sideToMove == Color.WHITE) 'w' else 'b')
        append(if (whiteCastleKing) 'K' else '-')
        append(if (whiteCastleQueen) 'Q' else '-')
        append(if (blackCastleKing) 'k' else '-')
        append(if (blackCastleQueen) 'q' else '-')
        // An en-passant target distinguishes a position only when a legal
        // en-passant capture is actually available (FIDE Article 9.2.2).
        val effectiveEnPassant = enPassantSquare?.takeIf { target ->
            ChessRules.legalMoves(state).any { move ->
                move.to == target && board[move.from]?.type == PieceType.PAWN
            }
        }
        append(effectiveEnPassant ?: -1)
        }
    }
}

fun square(file: Int, rank: Int): Int = rank * 8 + file
fun fileOf(index: Int): Int = index % 8
fun rankOf(index: Int): Int = index / 8
fun squareName(index: Int): String =
    "${('a'.code + fileOf(index)).toChar()}${rankOf(index) + 1}"

fun parseSquare(name: String): Int {
    require(name.length == 2)
    return square(name[0] - 'a', name[1] - '1')
}

/** Reads coordinate notation such as "e2e4" or "a7a8q". */
fun parseMove(notation: String) = Move(
    from = parseSquare(notation.substring(0, 2)),
    to = parseSquare(notation.substring(2, 4)),
    promotion = when (notation.getOrNull(4)) {
        'q' -> PieceType.QUEEN
        'r' -> PieceType.ROOK
        'b' -> PieceType.BISHOP
        'n' -> PieceType.KNIGHT
        else -> null
    },
)
