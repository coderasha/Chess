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
    @Test
    fun everyPuzzleHasExactlyTheMateItPromises() {
        val lines = File("src/main/assets/puzzles.txt").readLines().filter(String::isNotBlank)
        assertEquals(120, lines.size)
        for (line in lines) {
            val puzzle = MatePuzzle.parse(line)
            val solutions = MateSolver.winningMoves(puzzle.start, puzzle.moves)
            assertTrue("No solution: $line", parseMove(line.substringAfterLast('|')) in solutions)
            if (puzzle.moves == 2) assertTrue("Has mate in 1: $line", MateSolver.winningMoves(puzzle.start, 1).isEmpty())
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
