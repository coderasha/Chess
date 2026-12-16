package com.chessking.app.chess

import kotlin.math.abs

object ChessRules {
    fun legalMoves(state: GameState): List<Move> =
        pseudoLegalMoves(state).filter { move ->
            val next = applyUnchecked(state, move, recordHistory = false)
            !isInCheck(next, state.sideToMove)
        }

    fun legalMovesFrom(state: GameState, from: Int): List<Move> =
        legalMoves(state).filter { it.from == from }

    fun applyMove(state: GameState, move: Move): GameState {
        require(move in legalMoves(state)) { "Illegal move: ${move.coordinateNotation}" }
        return applyUnchecked(state, move, recordHistory = true)
    }

    internal fun applyLegalMove(state: GameState, move: Move): GameState =
        applyUnchecked(state, move, recordHistory = true)

    fun isInCheck(state: GameState, color: Color): Boolean {
        val king = state.board.indexOfFirst { it == Piece(color, PieceType.KING) }
        return king >= 0 && isSquareAttacked(state, king, color.opposite())
    }

    fun outcome(state: GameState): GameOutcome? {
        val legal = legalMoves(state)
        if (legal.isEmpty()) {
            return if (isInCheck(state, state.sideToMove)) {
                GameOutcome(GameEnd.CHECKMATE, state.sideToMove.opposite())
            } else {
                GameOutcome(GameEnd.STALEMATE)
            }
        }
        if (state.halfmoveClock >= 100) return GameOutcome(GameEnd.FIFTY_MOVE_RULE)
        if (state.positionHistory.count { it == state.positionKey() } >= 3) {
            return GameOutcome(GameEnd.THREEFOLD_REPETITION)
        }
        if (hasInsufficientMaterial(state)) {
            return GameOutcome(GameEnd.INSUFFICIENT_MATERIAL)
        }
        return null
    }

    fun isSquareAttacked(state: GameState, target: Int, byColor: Color): Boolean {
        val targetFile = fileOf(target)
        val targetRank = rankOf(target)

        val pawnSourceRank = targetRank - if (byColor == Color.WHITE) 1 else -1
        for (sourceFile in listOf(targetFile - 1, targetFile + 1)) {
            if (sourceFile in 0..7 && pawnSourceRank in 0..7) {
                if (state.board[square(sourceFile, pawnSourceRank)] ==
                    Piece(byColor, PieceType.PAWN)
                ) return true
            }
        }

        val knightOffsets = arrayOf(
            -2 to -1, -2 to 1, -1 to -2, -1 to 2,
            1 to -2, 1 to 2, 2 to -1, 2 to 1,
        )
        if (knightOffsets.any { (df, dr) ->
                val f = targetFile + df
                val r = targetRank + dr
                f in 0..7 && r in 0..7 &&
                    state.board[square(f, r)] == Piece(byColor, PieceType.KNIGHT)
            }
        ) return true

        val directions = arrayOf(
            1 to 0, -1 to 0, 0 to 1, 0 to -1,
            1 to 1, 1 to -1, -1 to 1, -1 to -1,
        )
        directions.forEachIndexed { index, (df, dr) ->
            var f = targetFile + df
            var r = targetRank + dr
            var distance = 1
            while (f in 0..7 && r in 0..7) {
                val piece = state.board[square(f, r)]
                if (piece != null) {
                    if (piece.color == byColor) {
                        if (distance == 1 && piece.type == PieceType.KING) return true
                        val orthogonal = index < 4
                        if (orthogonal && piece.type in listOf(PieceType.ROOK, PieceType.QUEEN)) {
                            return true
                        }
                        if (!orthogonal && piece.type in listOf(PieceType.BISHOP, PieceType.QUEEN)) {
                            return true
                        }
                    }
                    break
                }
                f += df
                r += dr
                distance++
            }
        }
        return false
    }

    private fun pseudoLegalMoves(state: GameState): List<Move> {
        val moves = mutableListOf<Move>()
        state.board.forEachIndexed { from, piece ->
            if (piece == null || piece.color != state.sideToMove) return@forEachIndexed
            when (piece.type) {
                PieceType.PAWN -> addPawnMoves(state, from, piece.color, moves)
                PieceType.KNIGHT -> addJumpMoves(
                    state, from, moves,
                    arrayOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1),
                )
                PieceType.BISHOP -> addSlidingMoves(
                    state, from, moves, arrayOf(1 to 1, 1 to -1, -1 to 1, -1 to -1),
                )
                PieceType.ROOK -> addSlidingMoves(
                    state, from, moves, arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1),
                )
                PieceType.QUEEN -> addSlidingMoves(
                    state, from, moves,
                    arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1, 1 to 1, 1 to -1, -1 to 1, -1 to -1),
                )
                PieceType.KING -> {
                    addJumpMoves(
                        state, from, moves,
                        arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1, 1 to 1, 1 to -1, -1 to 1, -1 to -1),
                    )
                    addCastlingMoves(state, piece.color, moves)
                }
            }
        }
        return moves
    }

    private fun addPawnMoves(
        state: GameState,
        from: Int,
        color: Color,
        moves: MutableList<Move>,
    ) {
        val direction = if (color == Color.WHITE) 1 else -1
        val startRank = if (color == Color.WHITE) 1 else 6
        val promotionRank = if (color == Color.WHITE) 7 else 0
        val file = fileOf(from)
        val rank = rankOf(from)
        val oneRank = rank + direction
        if (oneRank in 0..7) {
            val one = square(file, oneRank)
            if (state.board[one] == null) {
                addPawnMove(from, one, oneRank == promotionRank, moves)
                val twoRank = rank + direction * 2
                if (rank == startRank && state.board[square(file, twoRank)] == null) {
                    moves += Move(from, square(file, twoRank))
                }
            }
            for (captureFile in listOf(file - 1, file + 1)) {
                if (captureFile !in 0..7) continue
                val to = square(captureFile, oneRank)
                val target = state.board[to]
                if ((target != null && target.color != color) || state.enPassantSquare == to) {
                    addPawnMove(from, to, oneRank == promotionRank, moves)
                }
            }
        }
    }

    private fun addPawnMove(from: Int, to: Int, promotes: Boolean, moves: MutableList<Move>) {
        if (!promotes) {
            moves += Move(from, to)
            return
        }
        listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)
            .forEach { moves += Move(from, to, it) }
    }

    private fun addJumpMoves(
        state: GameState,
        from: Int,
        moves: MutableList<Move>,
        offsets: Array<Pair<Int, Int>>,
    ) {
        val piece = state.board[from] ?: return
        offsets.forEach { (df, dr) ->
            val file = fileOf(from) + df
            val rank = rankOf(from) + dr
            if (file in 0..7 && rank in 0..7) {
                val to = square(file, rank)
                if (state.board[to]?.color != piece.color) moves += Move(from, to)
            }
        }
    }

    private fun addSlidingMoves(
        state: GameState,
        from: Int,
        moves: MutableList<Move>,
        directions: Array<Pair<Int, Int>>,
    ) {
        val piece = state.board[from] ?: return
        directions.forEach { (df, dr) ->
            var file = fileOf(from) + df
            var rank = rankOf(from) + dr
            while (file in 0..7 && rank in 0..7) {
                val to = square(file, rank)
                val target = state.board[to]
                if (target == null) {
                    moves += Move(from, to)
                } else {
                    if (target.color != piece.color) moves += Move(from, to)
                    break
                }
                file += df
                rank += dr
            }
        }
    }

    private fun addCastlingMoves(state: GameState, color: Color, moves: MutableList<Move>) {
        val rank = if (color == Color.WHITE) 0 else 7
        val kingFrom = square(4, rank)
        if (state.board[kingFrom] != Piece(color, PieceType.KING) ||
            isSquareAttacked(state, kingFrom, color.opposite())
        ) return

        val canCastleKing = if (color == Color.WHITE) state.whiteCastleKing else state.blackCastleKing
        if (canCastleKing &&
            state.board[square(7, rank)] == Piece(color, PieceType.ROOK) &&
            state.board[square(5, rank)] == null &&
            state.board[square(6, rank)] == null &&
            !isSquareAttacked(state, square(5, rank), color.opposite()) &&
            !isSquareAttacked(state, square(6, rank), color.opposite())
        ) moves += Move(kingFrom, square(6, rank))

        val canCastleQueen = if (color == Color.WHITE) state.whiteCastleQueen else state.blackCastleQueen
        if (canCastleQueen &&
            state.board[square(0, rank)] == Piece(color, PieceType.ROOK) &&
            state.board[square(1, rank)] == null &&
            state.board[square(2, rank)] == null &&
            state.board[square(3, rank)] == null &&
            !isSquareAttacked(state, square(3, rank), color.opposite()) &&
            !isSquareAttacked(state, square(2, rank), color.opposite())
        ) moves += Move(kingFrom, square(2, rank))
    }

    private fun applyUnchecked(state: GameState, move: Move, recordHistory: Boolean): GameState {
        val board = state.board.toMutableList()
        val moving = board[move.from] ?: error("No piece on ${squareName(move.from)}")
        val captured = board[move.to]
        board[move.from] = null

        if (moving.type == PieceType.PAWN &&
            move.to == state.enPassantSquare &&
            captured == null
        ) {
            board[move.to + if (moving.color == Color.WHITE) -8 else 8] = null
        }

        if (moving.type == PieceType.KING && abs(fileOf(move.to) - fileOf(move.from)) == 2) {
            val rank = rankOf(move.from)
            if (fileOf(move.to) == 6) {
                board[square(5, rank)] = board[square(7, rank)]
                board[square(7, rank)] = null
            } else {
                board[square(3, rank)] = board[square(0, rank)]
                board[square(0, rank)] = null
            }
        }
        board[move.to] = if (move.promotion != null) Piece(moving.color, move.promotion) else moving

        var whiteKing = state.whiteCastleKing
        var whiteQueen = state.whiteCastleQueen
        var blackKing = state.blackCastleKing
        var blackQueen = state.blackCastleQueen
        when (move.from) {
            square(4, 0) -> { whiteKing = false; whiteQueen = false }
            square(0, 0) -> whiteQueen = false
            square(7, 0) -> whiteKing = false
            square(4, 7) -> { blackKing = false; blackQueen = false }
            square(0, 7) -> blackQueen = false
            square(7, 7) -> blackKing = false
        }
        when (move.to) {
            square(0, 0) -> whiteQueen = false
            square(7, 0) -> whiteKing = false
            square(0, 7) -> blackQueen = false
            square(7, 7) -> blackKing = false
        }

        val nextEnPassant = if (moving.type == PieceType.PAWN &&
            abs(rankOf(move.to) - rankOf(move.from)) == 2
        ) (move.from + move.to) / 2 else null
        val isCapture = captured != null ||
            (moving.type == PieceType.PAWN && move.to == state.enPassantSquare)
        var next = state.copy(
            board = board,
            sideToMove = state.sideToMove.opposite(),
            whiteCastleKing = whiteKing,
            whiteCastleQueen = whiteQueen,
            blackCastleKing = blackKing,
            blackCastleQueen = blackQueen,
            enPassantSquare = nextEnPassant,
            halfmoveClock = if (moving.type == PieceType.PAWN || isCapture) 0 else state.halfmoveClock + 1,
            fullmoveNumber = state.fullmoveNumber + if (moving.color == Color.BLACK) 1 else 0,
            moveHistory = if (recordHistory) state.moveHistory + move else state.moveHistory,
        )
        if (recordHistory) next = next.copy(positionHistory = state.positionHistory + next.positionKey())
        return next
    }

    private fun hasInsufficientMaterial(state: GameState): Boolean {
        val nonKings = state.board.mapIndexedNotNull { index, piece ->
            if (piece != null && piece.type != PieceType.KING) index to piece else null
        }
        if (nonKings.isEmpty()) return true
        if (nonKings.any { it.second.type in listOf(PieceType.PAWN, PieceType.ROOK, PieceType.QUEEN) }) {
            return false
        }
        if (nonKings.size == 1) return true
        if (nonKings.all { it.second.type == PieceType.BISHOP }) {
            return nonKings.map { (index, _) -> (fileOf(index) + rankOf(index)) % 2 }.distinct().size == 1
        }
        return false
    }
}
