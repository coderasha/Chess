package com.chessking.app.chess

/**
 * A position in which the side to move can force checkmate in [moves] moves.
 * [firstMove] is one way to begin, and [difficulty] is the puzzle's rating on
 * Lichess, earned from how many people solved it there.
 */
data class MatePuzzle(val moves: Int, val fen: String, val firstMove: Move, val difficulty: Int) {
    val start: GameState by lazy { GameState.fromFen(fen) }

    companion object {
        /** Reads one line of `puzzles.txt`, which is sorted from easiest to hardest. */
        fun parse(line: String): MatePuzzle =
            line.split('|').let { MatePuzzle(it[0].toInt(), it[1], parseMove(it[2]), it[3].toInt()) }
    }
}

/**
 * Judges puzzle moves by searching, instead of comparing them with one stored
 * answer, so every move that forces mate in time is accepted.
 */
object MateSolver {
    fun winningMoves(state: GameState, moves: Int): List<Move> =
        ChessRules.legalMoves(state).filter { forcesMate(state, it, moves) }

    fun forcesMate(state: GameState, move: Move, moves: Int): Boolean {
        val next = ChessRules.peek(state, move)
        if (moves == 1) return ChessRules.isCheckmate(next)
        val replies = ChessRules.legalMoves(next)
        if (replies.isEmpty()) return ChessRules.isInCheck(next, next.sideToMove)
        return replies.all { reply ->
            val position = ChessRules.peek(next, reply)
            // Checks are tried first because they usually work, which keeps mate in 3 quick.
            ChessRules.legalMoves(position)
                .sortedByDescending { givesCheck(position, it) }
                .any { forcesMate(position, it, moves - 1) }
        }
    }

    private fun givesCheck(state: GameState, move: Move): Boolean {
        val next = ChessRules.peek(state, move)
        return ChessRules.isInCheck(next, next.sideToMove)
    }

    /** The defence that lasts longest, and then the one leaving the fewest ways to finish. */
    fun bestDefence(state: GameState, moves: Int): Move =
        ChessRules.legalMoves(state).minWith(
            compareBy(
                { moves > 1 && winningMoves(ChessRules.peek(state, it), moves - 1).isNotEmpty() },
                { winningMoves(ChessRules.peek(state, it), moves).size },
            ),
        )
}
