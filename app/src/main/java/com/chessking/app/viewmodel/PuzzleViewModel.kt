package com.chessking.app.viewmodel

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chessking.app.chess.ChessRules
import com.chessking.app.chess.GameState
import com.chessking.app.chess.MatePuzzle
import com.chessking.app.chess.MateSolver
import com.chessking.app.chess.Move
import com.chessking.app.chess.PieceType
import com.chessking.app.chess.squareName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PuzzlePhase { YOUR_MOVE, CHECKING, WRONG, SOLVED }

data class PuzzleUiState(
    val puzzles: List<MatePuzzle> = emptyList(),
    /** Positions already solved on this device. */
    val solved: Set<String> = emptySet(),
    val index: Int = 0,
    val game: GameState = GameState.initial(),
    val movesLeft: Int = 0,
    val phase: PuzzlePhase = PuzzlePhase.YOUR_MOVE,
    val selectedSquare: Int? = null,
    val legalTargets: Set<Int> = emptySet(),
    val pendingPromotion: List<Move> = emptyList(),
    val hint: String? = null,
) {
    val current: MatePuzzle? get() = puzzles.getOrNull(index)
}

/** Checkmate puzzles, which work without a connection or an account. */
class PuzzleViewModel(application: Application) : AndroidViewModel(application) {
    private val preferences = application.getSharedPreferences("chess_king", Context.MODE_PRIVATE)
    private val _uiState = MutableStateFlow(
        PuzzleUiState(solved = preferences.getStringSet(KEY, null).orEmpty().toSet()),
    )
    val uiState: StateFlow<PuzzleUiState> = _uiState.asStateFlow()
    private var job: Job? = null
    private var hintsUsed = 0

    init {
        viewModelScope.launch {
            val puzzles = withContext(Dispatchers.IO) {
                getApplication<Application>().assets.open("puzzles.txt").bufferedReader()
                    .useLines { lines -> lines.filter(String::isNotBlank).map(MatePuzzle::parse).toList() }
            }
            _uiState.update { state ->
                val firstUnsolved = puzzles.indexOfFirst { it.fen !in state.solved }
                state.copy(puzzles = puzzles, index = firstUnsolved.coerceAtLeast(0))
            }
        }
    }

    fun open(index: Int) {
        val puzzle = _uiState.value.puzzles.getOrNull(index) ?: return
        job?.cancel()
        hintsUsed = 0
        _uiState.update {
            PuzzleUiState(it.puzzles, it.solved, index, puzzle.start, puzzle.moves)
        }
    }

    fun restart() = open(_uiState.value.index)

    /** The next unsolved puzzle after this one, or null when all are solved. */
    fun nextUnsolved(): Int? {
        val ui = _uiState.value
        val size = ui.puzzles.size
        return (1..size).map { (ui.index + it) % size }.firstOrNull { ui.puzzles[it].fen !in ui.solved }
    }

    fun tapSquare(square: Int) {
        val ui = _uiState.value
        if (ui.phase != PuzzlePhase.YOUR_MOVE || ui.pendingPromotion.isNotEmpty()) return
        val candidates = ui.selectedSquare?.let { from ->
            ChessRules.legalMovesFrom(ui.game, from).filter { it.to == square }
        }.orEmpty()
        when {
            candidates.size == 1 -> play(candidates.single())
            candidates.size > 1 -> _uiState.update { it.copy(pendingPromotion = candidates) }
            ui.game.board[square]?.color == ui.game.sideToMove -> select(square)
            else -> _uiState.update { it.copy(selectedSquare = null, legalTargets = emptySet()) }
        }
    }

    fun choosePromotion(type: PieceType) {
        _uiState.value.pendingPromotion.firstOrNull { it.promotion == type }?.let(::play)
    }

    fun dismissPromotion() = _uiState.update { it.copy(pendingPromotion = emptyList()) }

    /** The first hint names the piece, the second gives the move. */
    fun hint() {
        val ui = _uiState.value
        if (ui.phase != PuzzlePhase.YOUR_MOVE) return
        job = viewModelScope.launch {
            val puzzle = ui.current ?: return@launch
            val move = if (ui.game == puzzle.start) puzzle.firstMove else withContext(Dispatchers.Default) {
                MateSolver.winningMoves(ui.game, ui.movesLeft).firstOrNull()
            } ?: return@launch
            if (_uiState.value.game != ui.game) return@launch
            val piece = ui.game.board[move.from]!!.type.name.lowercase()
            val text = if (hintsUsed++ == 0) "Look at the $piece on ${squareName(move.from)}"
            else "Play the $piece from ${squareName(move.from)} to ${squareName(move.to)}" +
                move.promotion?.let { " and promote to a ${it.name.lowercase()}" }.orEmpty()
            select(move.from)
            _uiState.update { it.copy(hint = text) }
        }
    }

    private fun select(square: Int) = _uiState.update {
        it.copy(
            selectedSquare = square,
            legalTargets = ChessRules.legalMovesFrom(it.game, square).map(Move::to).toSet(),
        )
    }

    private fun play(move: Move) {
        val before = _uiState.value
        val after = ChessRules.applyMove(before.game, move)
        show(after, PuzzlePhase.CHECKING)
        job?.cancel()
        job = viewModelScope.launch {
            val correct = withContext(Dispatchers.Default) { MateSolver.forcesMate(before.game, move, before.movesLeft) }
            when {
                !correct -> {
                    _uiState.update { it.copy(phase = PuzzlePhase.WRONG) }
                    delay(1_100)
                    show(before.game, PuzzlePhase.YOUR_MOVE)
                }
                ChessRules.isCheckmate(after) -> {
                    val solved = before.solved + before.current!!.fen
                    preferences.edit { putStringSet(KEY, solved) }
                    _uiState.update { it.copy(phase = PuzzlePhase.SOLVED, solved = solved) }
                }
                else -> {
                    val reply = withContext(Dispatchers.Default) { MateSolver.bestDefence(after, before.movesLeft - 1) }
                    delay(450)
                    hintsUsed = 0
                    _uiState.update { it.copy(movesLeft = it.movesLeft - 1) }
                    show(ChessRules.applyMove(after, reply), PuzzlePhase.YOUR_MOVE)
                }
            }
        }
    }

    private fun show(game: GameState, phase: PuzzlePhase) = _uiState.update {
        it.copy(
            game = game,
            phase = phase,
            selectedSquare = null,
            legalTargets = emptySet(),
            pendingPromotion = emptyList(),
            hint = null,
        )
    }

    private companion object {
        const val KEY = "solved_puzzles"
    }
}
