package com.chessking.app

import com.chessking.app.chess.ChessRules
import com.chessking.app.chess.Color
import com.chessking.app.chess.GameEnd
import com.chessking.app.chess.GameState
import com.chessking.app.chess.Move
import com.chessking.app.chess.Piece
import com.chessking.app.chess.PieceType
import com.chessking.app.chess.parseSquare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessRulesTest {
    @Test
    fun initialPositionHasTwentyLegalMoves() {
        assertEquals(20, ChessRules.legalMoves(GameState.initial()).size)
    }

    @Test
    fun foolsMateIsCheckmate() {
        var state = GameState.initial()
        state = play(state, "f2f3")
        state = play(state, "e7e5")
        state = play(state, "g2g4")
        state = play(state, "d8h4")

        val outcome = ChessRules.outcome(state)
        assertEquals(GameEnd.CHECKMATE, outcome?.reason)
        assertEquals(Color.BLACK, outcome?.winner)
    }

    @Test
    fun enPassantCapturesThePassedPawn() {
        var state = GameState.initial()
        state = play(state, "e2e4")
        state = play(state, "a7a6")
        state = play(state, "e4e5")
        state = play(state, "d7d5")
        state = play(state, "e5d6")

        assertEquals(Piece(Color.WHITE, PieceType.PAWN), state.board[parseSquare("d6")])
        assertNull(state.board[parseSquare("d5")])
    }

    @Test
    fun kingSideCastleMovesTheRook() {
        var state = GameState.initial()
        state = play(state, "e2e4")
        state = play(state, "a7a6")
        state = play(state, "g1f3")
        state = play(state, "a6a5")
        state = play(state, "f1e2")
        state = play(state, "b7b6")
        state = play(state, "e1g1")

        assertEquals(Piece(Color.WHITE, PieceType.KING), state.board[parseSquare("g1")])
        assertEquals(Piece(Color.WHITE, PieceType.ROOK), state.board[parseSquare("f1")])
        assertFalse(state.whiteCastleKing)
    }

    @Test
    fun pawnCanPromoteToAllFourPieces() {
        val board = MutableList<Piece?>(64) { null }
        board[parseSquare("e1")] = Piece(Color.WHITE, PieceType.KING)
        board[parseSquare("e8")] = Piece(Color.BLACK, PieceType.KING)
        board[parseSquare("a7")] = Piece(Color.WHITE, PieceType.PAWN)
        val state = GameState(
            board = board,
            whiteCastleKing = false,
            whiteCastleQueen = false,
            blackCastleKing = false,
            blackCastleQueen = false,
        )

        val promotions = ChessRules.legalMovesFrom(state, parseSquare("a7"))
        assertEquals(
            setOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT),
            promotions.mapNotNull { it.promotion }.toSet(),
        )
    }

    @Test
    fun bareKingsAreDrawn() {
        val board = MutableList<Piece?>(64) { null }
        board[parseSquare("a1")] = Piece(Color.WHITE, PieceType.KING)
        board[parseSquare("h8")] = Piece(Color.BLACK, PieceType.KING)
        val state = GameState(
            board = board,
            whiteCastleKing = false,
            whiteCastleQueen = false,
            blackCastleKing = false,
            blackCastleQueen = false,
        )
        assertEquals(GameEnd.INSUFFICIENT_MATERIAL, ChessRules.outcome(state)?.reason)
    }

    @Test
    fun cannotMoveIntoCheck() {
        var state = GameState.initial()
        state = play(state, "e2e4")
        state = play(state, "e7e5")
        state = play(state, "f1b5")
        state = play(state, "a7a6")
        state = play(state, "b5a4")
        state = play(state, "b7b5")
        assertTrue(ChessRules.legalMoves(state).isNotEmpty())
        assertNull(ChessRules.outcome(state))
    }

    @Test
    fun kingCannotBeCaptured() {
        val board = MutableList<Piece?>(64) { null }
        board[parseSquare("a1")] = Piece(Color.WHITE, PieceType.KING)
        board[parseSquare("e2")] = Piece(Color.WHITE, PieceType.ROOK)
        board[parseSquare("e8")] = Piece(Color.BLACK, PieceType.KING)
        val state = GameState(board, whiteCastleKing = false, whiteCastleQueen = false,
            blackCastleKing = false, blackCastleQueen = false)

        assertFalse(ChessRules.legalMovesFrom(state, parseSquare("e2"))
            .any { it.to == parseSquare("e8") })
    }

    @Test
    fun threefoldIsClaimableButNotAutomatic() {
        val state = GameState.initial()
        val repeated = state.copy(positionHistory = List(3) { state.positionKey() })

        assertTrue(ChessRules.canClaimThreefoldRepetition(repeated))
        assertNull(ChessRules.outcome(repeated))
        assertEquals(
            GameEnd.FIVEFOLD_REPETITION,
            ChessRules.outcome(repeated.copy(positionHistory = List(5) { state.positionKey() }))?.reason,
        )
    }

    @Test
    fun sanIsRecordedForMoves() {
        val state = ChessRules.applyMove(GameState.initial(), Move(parseSquare("e2"), parseSquare("e4")))
        assertEquals("e4", state.sanHistory.single())
    }

    private fun play(state: GameState, notation: String): GameState {
        val from = parseSquare(notation.substring(0, 2))
        val to = parseSquare(notation.substring(2, 4))
        val promotion = notation.getOrNull(4)?.let {
            when (it) {
                'q' -> PieceType.QUEEN
                'r' -> PieceType.ROOK
                'b' -> PieceType.BISHOP
                'n' -> PieceType.KNIGHT
                else -> error("Unknown promotion")
            }
        }
        return ChessRules.applyMove(state, Move(from, to, promotion))
    }
}
