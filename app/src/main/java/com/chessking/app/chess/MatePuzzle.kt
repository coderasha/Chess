package com.chessking.app.chess

/** A position in which the side to move can force checkmate in [moves] moves. */
data class MatePuzzle(val moves: Int, val fen: String) {
    val start: GameState by lazy { GameState.fromFen(fen) }

    companion object {
        /** Reads one line of `puzzles.txt`: moves, position, and the first move found by the generator. */
        fun parse(line: String): MatePuzzle = line.split('|').let { MatePuzzle(it[0].toInt(), it[1]) }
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
            ChessRules.legalMoves(position).any { forcesMate(position, it, moves - 1) }
        }
    }

    /** The defence that leaves the fewest ways to finish. */
    fun bestDefence(state: GameState, moves: Int): Move =
        ChessRules.legalMoves(state).minBy { winningMoves(ChessRules.peek(state, it), moves).size }
}
