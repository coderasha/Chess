package com.chessking.app.ai

import com.chessking.app.chess.ChessRules
import com.chessking.app.chess.Color
import com.chessking.app.chess.GameEnd
import com.chessking.app.chess.GameState
import com.chessking.app.chess.Move
import com.chessking.app.chess.PieceType
import com.chessking.app.chess.fileOf
import com.chessking.app.chess.rankOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.random.Random

object ChessAi {
    suspend fun chooseMove(state: GameState, level: Int): Move? = withContext(Dispatchers.Default) {
        val strength = level.coerceIn(1, 10)
        val legal = ChessRules.legalMoves(state)
        if (legal.isEmpty()) return@withContext null

        if (strength == 1) return@withContext legal.random()
        if (strength == 2 && Random.nextFloat() < 0.65f) {
            return@withContext weightedRandom(state, legal)
        }

        val targetDepth = when (strength) {
            1, 2 -> 1
            3, 4 -> 2
            5, 6 -> 3
            7, 8 -> 4
            else -> 5
        }
        val timeBudgetMs = when (strength) {
            in 1..4 -> 250L
            in 5..6 -> 700L
            in 7..8 -> 1_500L
            9 -> 3_000L
            else -> 5_000L
        }
        val deadline = System.currentTimeMillis() + timeBudgetMs
        var best = legal.first()
        for (depth in 1..targetDepth) {
            val result = rootSearch(state, depth, deadline)
            if (result != null) {
                best = result.first
            }
            if (System.currentTimeMillis() >= deadline) break
        }

        // Lower levels deliberately make occasional human-like inaccuracies.
        val mistakeChance = when (strength) {
            3 -> 0.35f
            4 -> 0.22f
            5 -> 0.12f
            6 -> 0.06f
            else -> 0f
        }
        if (Random.nextFloat() < mistakeChance && legal.size > 1) {
            weightedRandom(state, legal.filter { it != best })
        } else {
            best
        }
    }

    private fun rootSearch(state: GameState, depth: Int, deadline: Long): Pair<Move, Int>? {
        val maximizing = state.sideToMove == Color.WHITE
        var bestMove: Move? = null
        var bestScore = if (maximizing) Int.MIN_VALUE else Int.MAX_VALUE
        val ordered = orderedMoves(state, ChessRules.legalMoves(state))
        for (move in ordered) {
            if (System.currentTimeMillis() >= deadline) return null
            val child = ChessRules.applyLegalMove(state, move)
            val score = alphaBeta(
                child, depth - 1, Int.MIN_VALUE + 1, Int.MAX_VALUE - 1, deadline,
            ) ?: return null
            if ((maximizing && score > bestScore) || (!maximizing && score < bestScore)) {
                bestScore = score
                bestMove = move
            }
        }
        return bestMove?.let { it to bestScore }
    }

    private fun alphaBeta(
        state: GameState,
        depth: Int,
        initialAlpha: Int,
        initialBeta: Int,
        deadline: Long,
    ): Int? {
        if (System.currentTimeMillis() >= deadline) return null
        val outcome = ChessRules.outcome(state)
        if (outcome != null) {
            return when {
                outcome.reason != GameEnd.CHECKMATE -> 0
                outcome.winner == Color.WHITE -> 1_000_000 - state.moveHistory.size
                else -> -1_000_000 + state.moveHistory.size
            }
        }
        if (depth <= 0) return evaluate(state)

        var alpha = initialAlpha
        var beta = initialBeta
        if (state.sideToMove == Color.WHITE) {
            var value = Int.MIN_VALUE
            for (move in orderedMoves(state, ChessRules.legalMoves(state))) {
                val score = alphaBeta(
                    ChessRules.applyLegalMove(state, move), depth - 1, alpha, beta, deadline,
                ) ?: return null
                value = maxOf(value, score)
                alpha = maxOf(alpha, value)
                if (alpha >= beta) break
            }
            return value
        } else {
            var value = Int.MAX_VALUE
            for (move in orderedMoves(state, ChessRules.legalMoves(state))) {
                val score = alphaBeta(
                    ChessRules.applyLegalMove(state, move), depth - 1, alpha, beta, deadline,
                ) ?: return null
                value = minOf(value, score)
                beta = minOf(beta, value)
                if (alpha >= beta) break
            }
            return value
        }
    }

    private fun evaluate(state: GameState): Int {
        var score = 0
        state.board.forEachIndexed { index, piece ->
            if (piece == null) return@forEachIndexed
            val sign = if (piece.color == Color.WHITE) 1 else -1
            val centerDistance = abs(fileOf(index) - 3.5) + abs(rankOf(index) - 3.5)
            val centerBonus = when (piece.type) {
                PieceType.PAWN, PieceType.KNIGHT, PieceType.BISHOP -> (7 - centerDistance).toInt() * 3
                else -> 0
            }
            score += sign * (piece.type.value + centerBonus)
        }
        val mobility = ChessRules.legalMoves(state).size
        score += if (state.sideToMove == Color.WHITE) mobility * 2 else -mobility * 2
        return score
    }

    private fun orderedMoves(state: GameState, moves: List<Move>): List<Move> =
        moves.sortedByDescending { move ->
            val victim = state.board[move.to]?.type?.value ?: 0
            val attacker = state.board[move.from]?.type?.value ?: 0
            victim * 10 - attacker + (move.promotion?.value ?: 0)
        }

    private fun weightedRandom(state: GameState, moves: List<Move>): Move {
        val captures = moves.filter { state.board[it.to] != null || it.promotion != null }
        return if (captures.isNotEmpty() && Random.nextFloat() < 0.7f) captures.random() else moves.random()
    }
}
