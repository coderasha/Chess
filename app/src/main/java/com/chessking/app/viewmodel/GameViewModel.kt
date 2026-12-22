package com.chessking.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chessking.app.ai.ChessAi
import com.chessking.app.chess.ChessRules
import com.chessking.app.chess.Color
import com.chessking.app.chess.GameEnd
import com.chessking.app.chess.GameOutcome
import com.chessking.app.chess.GameState
import com.chessking.app.chess.Move
import com.chessking.app.chess.PieceType
import com.chessking.app.chess.squareName
import com.chessking.app.data.GameConfig
import com.chessking.app.data.GameMode
import com.chessking.app.data.TimeControl
import com.chessking.app.data.ViewChangeRequest
import com.chessking.app.data.ViewMode
import com.chessking.app.online.OnlineClient
import com.chessking.app.online.OnlineEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GameUiState(
    val game: GameState = GameState.initial(),
    val config: GameConfig = GameConfig(),
    val selectedSquare: Int? = null,
    val legalTargets: Set<Int> = emptySet(),
    val whiteTimeMs: Long? = config.timeControl.millis,
    val blackTimeMs: Long? = config.timeControl.millis,
    val outcome: GameOutcome? = null,
    val isAiThinking: Boolean = false,
    val pendingPromotion: List<Move> = emptyList(),
    val onlineStatus: String? = null,
    val onlineReady: Boolean = false,
    val viewMode: ViewMode = config.viewMode,
    val viewRequest: ViewChangeRequest? = null,
    val viewStatusMessage: String? = null,
    val viewCooldownUntilMs: Long = 0L,
    val isAudioEnabled: Boolean = false,
    val isAudioMuted: Boolean = false,
    val isOpponentMuted: Boolean = false,
    val coachMessage: String? = null,
)

class GameViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(GameUiState())
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()
    private var clockJob: Job? = null
    private var aiJob: Job? = null
    private val previousPositions = mutableListOf<GameState>()
    private val onlineClient = OnlineClient()

    fun startGame(config: GameConfig) {
        onlineClient.disconnect()
        aiJob?.cancel()
        previousPositions.clear()
        val game = GameState.initial()
        _uiState.value = GameUiState(
            game = game,
            config = config,
            whiteTimeMs = config.timeControl.millis,
            blackTimeMs = config.timeControl.millis,
            viewMode = config.viewMode,
        )
        startClock()
        maybePlayAi()
    }

    fun startOnlineGame(serverUrl: String, timeControl: TimeControl, viewMode: ViewMode) {
        aiJob?.cancel()
        clockJob?.cancel()
        previousPositions.clear()
        val duration = timeControl.millis ?: 600_000L
        _uiState.value = GameUiState(
            game = GameState.initial(),
            config = GameConfig(mode = GameMode.ONLINE, timeControl = timeControl, viewMode = viewMode),
            whiteTimeMs = duration,
            blackTimeMs = duration,
            onlineStatus = "Connecting…",
            viewMode = viewMode,
        )
        onlineClient.connect(serverUrl.trim(), duration, timeControl.incrementMillis, ::handleOnlineEvent)
    }

    fun tapSquare(square: Int) {
        val ui = _uiState.value
        if (ui.outcome != null || ui.isAiThinking || ui.pendingPromotion.isNotEmpty()) return
        if (ui.config.mode == GameMode.ONLINE &&
            (!ui.onlineReady || ui.game.sideToMove != ui.config.playerColor)
        ) return
        if (ui.config.mode == GameMode.COMPUTER &&
            ui.game.sideToMove != ui.config.playerColor
        ) return

        val selected = ui.selectedSquare
        if (selected != null) {
            val candidates = ChessRules.legalMovesFrom(ui.game, selected).filter { it.to == square }
            if (candidates.size == 1) {
                makeMove(candidates.first())
                return
            }
            if (candidates.size > 1) {
                _uiState.update { it.copy(pendingPromotion = candidates) }
                return
            }
        }

        val piece = ui.game.board[square]
        if (piece?.color == ui.game.sideToMove) {
            val moves = ChessRules.legalMovesFrom(ui.game, square)
            _uiState.update {
                it.copy(selectedSquare = square, legalTargets = moves.map(Move::to).toSet())
            }
        } else {
            clearSelection()
        }
    }

    fun choosePromotion(pieceType: PieceType) {
        val move = _uiState.value.pendingPromotion.firstOrNull { it.promotion == pieceType } ?: return
        makeMove(move)
    }

    fun dismissPromotion() {
        _uiState.update { it.copy(pendingPromotion = emptyList()) }
    }

    fun resign() {
        val ui = _uiState.value
        if (ui.outcome == null) {
            if (ui.config.mode == GameMode.ONLINE) onlineClient.resign()
            val winner = when (ui.config.mode) {
                GameMode.LOCAL -> ui.game.sideToMove.opposite()
                GameMode.COMPUTER, GameMode.ONLINE -> ui.config.playerColor.opposite()
            }
            aiJob?.cancel()
            _uiState.update {
                it.copy(
                    outcome = GameOutcome(GameEnd.RESIGNATION, winner),
                    selectedSquare = null,
                    legalTargets = emptySet(),
                )
            }
            clockJob?.cancel()
        }
    }

    fun claimDraw() {
        val ui = _uiState.value
        if (ui.outcome != null) return
        if (ui.config.mode == GameMode.ONLINE) {
            onlineClient.claimDraw()
            return
        }
        val reason = when {
            ChessRules.canClaimThreefoldRepetition(ui.game) -> GameEnd.THREEFOLD_REPETITION
            ChessRules.canClaimFiftyMoveRule(ui.game) -> GameEnd.FIFTY_MOVE_RULE
            else -> return
        }
        _uiState.update { it.copy(outcome = GameOutcome(reason), selectedSquare = null, legalTargets = emptySet()) }
        clockJob?.cancel()
    }

    fun undoLastMove() {
        val ui = _uiState.value
        if (ui.config.mode == GameMode.ONLINE || previousPositions.isEmpty() || ui.pendingPromotion.isNotEmpty()) return
        aiJob?.cancel()
        // In a computer game, return to the player's decision point when possible.
        val plies = if (ui.config.mode == GameMode.COMPUTER &&
            ui.game.sideToMove == ui.config.playerColor && previousPositions.size >= 2) 2 else 1
        var restored = ui.game
        repeat(plies) { restored = previousPositions.removeLast() }
        _uiState.update { it.copy(
            game = restored,
            outcome = null,
            selectedSquare = null,
            legalTargets = emptySet(),
            coachMessage = "Move undone",
        ) }
    }

    fun requestHint() {
        val snapshot = _uiState.value
        if (snapshot.outcome != null || snapshot.isAiThinking || snapshot.pendingPromotion.isNotEmpty()) return
        viewModelScope.launch {
            val move = ChessAi.chooseMove(snapshot.game, maxOf(5, snapshot.config.aiLevel))
            _uiState.update { current ->
                if (current.game == snapshot.game) current.copy(
                    coachMessage = move?.let { "Hint: consider ${squareName(it.from)} → ${squareName(it.to)}" } ?: "No legal move available",
                ) else current
            }
        }
    }

    fun requestAnalysis() {
        val ui = _uiState.value
        val legal = ChessRules.legalMoves(ui.game).size
        val material = ui.game.board.filterNotNull().sumOf { piece ->
            (if (piece.color == Color.WHITE) 1 else -1) * piece.type.value
        }
        val verdict = when {
            material > 100 -> "White is ahead"
            material < -100 -> "Black is ahead"
            else -> "Material is level"
        }
        _uiState.update { it.copy(coachMessage = "$verdict · $legal legal moves") }
    }

    fun leaveGame() {
        val ui = _uiState.value
        if (ui.config.mode == GameMode.ONLINE && ui.onlineReady && ui.outcome == null) {
            onlineClient.resign()
        }
        onlineClient.disconnect()
        clockJob?.cancel()
        aiJob?.cancel()
    }

    private fun makeMove(move: Move, sendOnline: Boolean = true) {
        val current = _uiState.value
        if (current.config.mode != GameMode.ONLINE) previousPositions += current.game
        val next = ChessRules.applyMove(current.game, move)
        val increment = if (current.config.mode == GameMode.ONLINE) 0L else current.config.timeControl.incrementMillis
        _uiState.update {
            val whiteTime = if (current.game.sideToMove == Color.WHITE && it.whiteTimeMs != null) {
                it.whiteTimeMs + increment
            } else it.whiteTimeMs
            val blackTime = if (current.game.sideToMove == Color.BLACK && it.blackTimeMs != null) {
                it.blackTimeMs + increment
            } else it.blackTimeMs
            it.copy(
                game = next,
                whiteTimeMs = whiteTime,
                blackTimeMs = blackTime,
                selectedSquare = null,
                legalTargets = emptySet(),
                pendingPromotion = emptyList(),
                outcome = ChessRules.outcome(next),
                coachMessage = null,
            )
        }
        if (sendOnline && current.config.mode == GameMode.ONLINE) onlineClient.sendMove(move)
        if (_uiState.value.outcome != null) {
            clockJob?.cancel()
        } else {
            maybePlayAi()
        }
    }

    private fun maybePlayAi() {
        val ui = _uiState.value
        if (ui.config.mode != GameMode.COMPUTER ||
            ui.game.sideToMove == ui.config.playerColor ||
            ui.outcome != null
        ) return
        aiJob = viewModelScope.launch {
            _uiState.update { it.copy(isAiThinking = true) }
            delay(250)
            val snapshot = _uiState.value
            val move = ChessAi.chooseMove(snapshot.game, snapshot.config.aiLevel)
            _uiState.update { it.copy(isAiThinking = false) }
            if (move != null && _uiState.value.game == snapshot.game) makeMove(move)
        }
    }

    private fun startClock() {
        clockJob?.cancel()
        if (_uiState.value.config.timeControl.millis == null) return
        clockJob = viewModelScope.launch {
            var lastTick = System.currentTimeMillis()
            while (true) {
                delay(100)
                val now = System.currentTimeMillis()
                val elapsed = now - lastTick
                lastTick = now
                _uiState.update { ui ->
                    if (ui.outcome != null) return@update ui
                    if (ui.game.sideToMove == Color.WHITE) {
                        val remaining = (ui.whiteTimeMs ?: 0L) - elapsed
                        if (remaining <= 0) {
                            ui.copy(
                                whiteTimeMs = 0,
                                outcome = timeoutOutcome(ui.game, Color.BLACK),
                            )
                        } else ui.copy(whiteTimeMs = remaining)
                    } else {
                        val remaining = (ui.blackTimeMs ?: 0L) - elapsed
                        if (remaining <= 0) {
                            ui.copy(
                                blackTimeMs = 0,
                                outcome = timeoutOutcome(ui.game, Color.WHITE),
                            )
                        } else ui.copy(blackTimeMs = remaining)
                    }
                }
                if (_uiState.value.outcome != null) return@launch
            }
        }
    }

    private fun clearSelection() {
        _uiState.update { it.copy(selectedSquare = null, legalTargets = emptySet()) }
    }

    private fun timeoutOutcome(position: GameState, opponent: Color): GameOutcome =
        if (ChessRules.isDeadPosition(position)) GameOutcome(GameEnd.TIMEOUT_DRAW)
        else GameOutcome(GameEnd.TIMEOUT, opponent)

    private fun handleOnlineEvent(event: OnlineEvent) {
        when (event) {
            OnlineEvent.Waiting -> _uiState.update { it.copy(onlineStatus = "Finding a worthy opponent…") }
            is OnlineEvent.Matched -> {
                _uiState.update {
                    it.copy(
                        config = it.config.copy(playerColor = event.color),
                        whiteTimeMs = event.whiteTimeMs,
                        blackTimeMs = event.blackTimeMs,
                        onlineStatus = "Opponent found",
                        onlineReady = true,
                    )
                }
                startClock()
            }
            is OnlineEvent.MoveReceived -> {
                val ui = _uiState.value
                if (ui.outcome == null && event.move in ChessRules.legalMoves(ui.game)) {
                    _uiState.update {
                        it.copy(
                            whiteTimeMs = event.whiteTimeMs,
                            blackTimeMs = event.blackTimeMs,
                        )
                    }
                    makeMove(event.move, sendOnline = false)
                }
            }
            is OnlineEvent.MoveAccepted -> _uiState.update {
                it.copy(
                    whiteTimeMs = event.whiteTimeMs,
                    blackTimeMs = event.blackTimeMs,
                )
            }
            is OnlineEvent.GameFinished -> {
                val reason = when (event.reason) {
                    "timeout" -> GameEnd.TIMEOUT
                    "resignation", "disconnect" -> GameEnd.RESIGNATION
                    "checkmate" -> GameEnd.CHECKMATE
                    "threefold repetition" -> GameEnd.THREEFOLD_REPETITION
                    "insufficient material" -> GameEnd.INSUFFICIENT_MATERIAL
                    "fifty-move rule" -> GameEnd.FIFTY_MOVE_RULE
                    else -> GameEnd.STALEMATE
                }
                _uiState.update {
                    it.copy(
                        outcome = GameOutcome(reason, event.winner),
                        onlineStatus = event.reason.replaceFirstChar { char -> char.uppercase() },
                    )
                }
                clockJob?.cancel()
            }
            is OnlineEvent.Failed -> _uiState.update {
                it.copy(onlineStatus = event.message)
            }
            is OnlineEvent.ViewChangeRequested -> _uiState.update {
                it.copy(
                    viewRequest = ViewChangeRequest(
                        requestedBy = event.requestedBy,
                        requestedMode = event.mode,
                        expiresAtMs = event.expiresAtMs,
                    ),
                    viewStatusMessage = "${if (event.requestedBy == it.config.playerColor) "You" else "Opponent"} requested ${event.mode.label}",
                )
            }
            is OnlineEvent.ViewModeChanged -> updateViewModeFromServer(event.mode)
            is OnlineEvent.ViewChangeDeclined -> _uiState.update {
                it.copy(
                    viewRequest = null,
                    viewStatusMessage = "View request declined",
                )
            }
            is OnlineEvent.ViewChangeExpired -> _uiState.update {
                it.copy(
                    viewRequest = null,
                    viewStatusMessage = "View request expired",
                )
            }
        }
    }

    fun requestViewModeChange(mode: ViewMode) {
        val ui = _uiState.value
        if (ui.viewMode == mode) return
        if (ui.viewRequest != null || ui.viewCooldownUntilMs > System.currentTimeMillis()) return

        when (ui.config.mode) {
            GameMode.COMPUTER -> {
                _uiState.update { it.copy(viewMode = mode, config = it.config.copy(viewMode = mode), viewStatusMessage = "Display switched to ${mode.label}", viewCooldownUntilMs = System.currentTimeMillis() + 3_000L) }
            }
            GameMode.LOCAL -> {
                _uiState.update { it.copy(viewMode = mode, config = it.config.copy(viewMode = mode), viewStatusMessage = "Local table display switched to ${mode.label}", viewCooldownUntilMs = System.currentTimeMillis() + 3_000L) }
            }
            GameMode.ONLINE -> {
                if (!ui.onlineReady || ui.outcome != null) return
                val expiresAt = System.currentTimeMillis() + 15_000L
                _uiState.update {
                    it.copy(
                        viewRequest = ViewChangeRequest(
                            requestedBy = ui.config.playerColor,
                            requestedMode = mode,
                            expiresAtMs = expiresAt,
                        ),
                        viewStatusMessage = "View request sent. Waiting for opponent approval…",
                    )
                }
                onlineClient.requestViewChange(mode)
            }
        }
    }

    fun respondToViewRequest(accepted: Boolean) {
        val ui = _uiState.value
        val request = ui.viewRequest ?: return
        if (ui.config.mode != GameMode.ONLINE || !ui.onlineReady) return
        onlineClient.respondViewChange(accepted)
        if (accepted) {
            _uiState.update {
                it.copy(
                    viewMode = request.requestedMode,
                    config = it.config.copy(viewMode = request.requestedMode),
                    viewRequest = null,
                    viewStatusMessage = "View switched to ${request.requestedMode.label}",
                    viewCooldownUntilMs = System.currentTimeMillis() + 3_000L,
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    viewRequest = null,
                    viewStatusMessage = "View request declined",
                )
            }
        }
    }

    fun updateViewModeFromServer(mode: ViewMode) {
        _uiState.update {
            it.copy(
                viewMode = mode,
                config = it.config.copy(viewMode = mode),
                viewRequest = null,
                viewStatusMessage = "View switched to ${mode.label}",
                viewCooldownUntilMs = System.currentTimeMillis() + 3_000L,
            )
        }
    }

    override fun onCleared() {
        onlineClient.disconnect()
        super.onCleared()
    }
}
