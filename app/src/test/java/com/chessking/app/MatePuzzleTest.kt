package com.chessking.app

import com.chessking.app.chess.ChessRules
import com.chessking.app.chess.GameState
import com.chessking.app.chess.MatePuzzle
import com.chessking.app.chess.MateSolver
import com.chessking.app.chess.parseMove
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MatePuzzleTest {
    private val puzzles = File("src/main/assets/puzzles.txt").readLines().filter(String::isNotBlank).map(MatePuzzle::parse)

    @Test
    fun everyPuzzleHasExactlyTheMateItPromises() {
        for (puzzle in puzzles) {
            assertTrue("No solution: $puzzle", MateSolver.forcesMate(puzzle.start, puzzle.firstMove, puzzle.moves))
            if (puzzle.moves > 1) {
                assertTrue("Has a faster mate: $puzzle", MateSolver.winningMoves(puzzle.start, puzzle.moves - 1).isEmpty())
            }
        }
    }

    @Test
    fun fiftyDifferentPuzzlesGetSteadilyHarder() {
        assertEquals(50, puzzles.map { it.fen }.distinct().size)
        puzzles.zipWithNext { easier, harder ->
            assertTrue("$harder is out of order", harder.difficulty > easier.difficulty && harder.moves >= easier.moves)
        }
    }

    @Test
    fun everyPuzzleCanBePlayedToTheEnd() {
        for (puzzle in puzzles) {
            var state = puzzle.start
            var move = puzzle.firstMove
            for (left in puzzle.moves downTo 1) {
                state = ChessRules.applyMove(state, move)
                if (ChessRules.isCheckmate(state)) break
                assertTrue("No mate in time: $puzzle", left > 1)
                state = ChessRules.applyMove(state, MateSolver.bestDefence(state, left - 1))
                move = MateSolver.winningMoves(state, left - 1).first()
            }
            assertTrue("Not mated: $puzzle", ChessRules.isCheckmate(state))
        }
    }

    @Test
    fun acceptsEveryMateAndRejectsStalemate() {
        // Both the queen and the rook can mate on the back rank.
        val position = GameState.fromFen("7k/8/6K1/8/8/8/1Q6/R7 w - - 0 1")
        val mates = MateSolver.winningMoves(position, 1)
        assertTrue(parseMove("a1a8") in mates)
        assertTrue(parseMove("b2b8") in mates)
        val stalemate = GameState.fromFen("7k/8/6K1/8/8/8/5Q2/8 w - - 0 1")
        assertFalse(MateSolver.forcesMate(stalemate, parseMove("f2f7"), 1))
        assertFalse(MateSolver.forcesMate(stalemate, parseMove("f2f7"), 2))
    }

    @Test
    fun fenMatchesTheStartingPosition() {
        val state = GameState.fromFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")
        assertEquals(GameState.initial(), state)
        assertEquals(20, ChessRules.legalMoves(state).size)
    }
}
