package com.chessking.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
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
import com.chessking.app.data.SavedGame
import com.chessking.app.data.SavedGameStore
import com.chessking.app.data.TimeControl
import com.chessking.app.data.ViewChangeRequest
import com.chessking.app.data.ViewMode
import com.chessking.app.online.ActiveMatch
import com.chessking.app.online.OnlineClient
import com.chessking.app.online.OnlineEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where an online match stands; null for games on this device. */
enum class OnlinePhase { CONNECTING, SEARCHING, PLAYING, RECONNECTING, FINISHED, CLOSED }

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
    val onlinePhase: OnlinePhase? = null,
    val onlineMessage: String? = null,
    val matchStarted: Boolean = false,
    val stake: Int = 0,
    val opponentName: String? = null,
    val opponentRating: Int? = null,
    val opponentCountry: String? = null,
    val opponentConnected: Boolean = true,
    val drawOfferReceived: Boolean = false,
    val drawOfferSent: Boolean = false,
    val tokenChange: Int? = null,
    val newBalance: Int? = null,
    val ratingChange: Int? = null,
    val newRating: Int? = null,
    val viewMode: ViewMode = config.viewMode,
    val viewRequest: ViewChangeRequest? = null,
    val viewStatusMessage: String? = null,
    val viewCooldownUntilMs: Long = 0L,
    val coachMessage: String? = null,
) {
    val isOnline: Boolean get() = config.mode == GameMode.ONLINE
    val onlineReady: Boolean get() = onlinePhase == OnlinePhase.PLAYING
}

class GameViewModel(application: Application) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(GameUiState())
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()
    private val saves = SavedGameStore(application)
    private val _savedGame = MutableStateFlow(saves.load())

    /** The unfinished offline game that Home offers to continue. */
    val savedGame: StateFlow<SavedGame?> = _savedGame.asStateFlow()
    private var clockJob: Job? = null
    private var aiJob: Job? = null
    private val previousPositions = mutableListOf<GameState>()
    private val onlineClient = OnlineClient(viewModelScope, ::handleOnlineEvent)

    /** False after the process was recreated and no game exists to return to. */
    var hasGame = false
        private set

    fun startGame(config: GameConfig) {
        hasGame = true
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

    fun continueSavedGame() {
        val saved = _savedGame.value ?: return
        val positions = runCatching { saved.moves.runningFold(GameState.initial(), ChessRules::applyMove) }.getOrNull()
        if (positions == null) {
            clearSavedGame()
            return
        }
        hasGame = true
        onlineClient.disconnect()
        aiJob?.cancel()
        previousPositions.clear()
        previousPositions += positions.dropLast(1)
        _uiState.value = GameUiState(
            game = positions.last(),
            config = saved.config,
            whiteTimeMs = saved.whiteTimeMs,
            blackTimeMs = saved.blackTimeMs,
            viewMode = saved.config.viewMode,
        )
        startClock()
        maybePlayAi()
    }

    /** Stops an offline clock while nobody can see the board. Online clocks belong to the server. */
    fun pause() {
        if (!hasGame || _uiState.value.isOnline) return
        clockJob?.cancel()
        saveGame()
    }

    fun unpause() {
        val ui = _uiState.value
        if (hasGame && !ui.isOnline && ui.outcome == null) startClock()
    }

    private fun saveGame() {
        val ui = _uiState.value
        if (ui.isOnline || ui.outcome != null) return
        if (ui.game.moveHistory.isEmpty()) return // Keeps an older save until this game really begins.
        val saved = SavedGame(ui.config, ui.game.moveHistory, ui.whiteTimeMs, ui.blackTimeMs)
        saves.save(saved)
        _savedGame.value = saved
    }

    private fun clearSavedGame() {
        saves.clear()
        _savedGame.value = null
    }

    fun startOnlineGame(token: String, timeControl: TimeControl, stake: Int, viewMode: ViewMode) {
        prepareOnlineGame(timeControl, stake, viewMode)
        val duration = timeControl.millis ?: 600_000L
        onlineClient.join(token, duration, timeControl.incrementMillis, stake)
    }

    /** Returns to a match the server is still holding for this player. */
    fun resumeOnlineGame(token: String, match: ActiveMatch, viewMode: ViewMode) {
        prepareOnlineGame(TimeControl.RAPID_10, match.stake, viewMode)
        onlineClient.resume(token, match.id)
    }

    private fun prepareOnlineGame(timeControl: TimeControl, stake: Int, viewMode: ViewMode) {
        hasGame = true
        aiJob?.cancel()
        clockJob?.cancel()
        previousPositions.clear()
        _uiState.value = GameUiState(
            config = GameConfig(mode = GameMode.ONLINE, timeControl = timeControl, viewMode = viewMode),
            onlinePhase = OnlinePhase.CONNECTING,
            stake = stake,
            viewMode = viewMode,
        )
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
        if (ui.outcome != null) return
        if (ui.isOnline) {
            // The server decides the result and moves the tokens.
            if (ui.onlineReady) onlineClient.resign()
            return
        }
        val winner = if (ui.config.mode == GameMode.LOCAL) ui.game.sideToMove.opposite()
        else ui.config.playerColor.opposite()
        endLocalGame(GameOutcome(GameEnd.RESIGNATION, winner))
    }

    /** Claims a draw when the rules allow one; online, otherwise offers one. */
    fun requestDraw() {
        val ui = _uiState.value
        if (ui.outcome != null) return
        val claim = when {
            ChessRules.canClaimThreefoldRepetition(ui.game) -> GameEnd.THREEFOLD_REPETITION
            ChessRules.canClaimFiftyMoveRule(ui.game) -> GameEnd.FIFTY_MOVE_RULE
            else -> null
        }
        when {
            !ui.isOnline -> if (claim != null) endLocalGame(GameOutcome(claim))
            !ui.onlineReady -> Unit
            claim != null -> onlineClient.claimDraw()
            ui.drawOfferReceived -> respondToDraw(true)
            !ui.drawOfferSent -> {
                _uiState.update { it.copy(drawOfferSent = true, coachMessage = "Draw offered") }
                onlineClient.offerDraw()
            }
        }
    }

    fun respondToDraw(accepted: Boolean) {
        _uiState.update { it.copy(drawOfferReceived = false) }
        onlineClient.respondDraw(accepted)
    }

    private fun endLocalGame(outcome: GameOutcome) {
        aiJob?.cancel()
        clockJob?.cancel()
        _uiState.update {
            it.copy(
                outcome = outcome,
                isAiThinking = false,
                selectedSquare = null,
                legalTargets = emptySet(),
                pendingPromotion = emptyList(),
            )
        }
        clearSavedGame()
    }

    fun undoLastMove() {
        val ui = _uiState.value
        if (ui.config.mode == GameMode.ONLINE || previousPositions.isEmpty() || ui.pendingPromotion.isNotEmpty()) return
        aiJob?.cancel()
        // In a computer game, return to the player's decision point when possible.
        val plies = if (ui.config.mode == GameMode.COMPUTER &&
            ui.game.sideToMove == ui.config.playerColor && previousPositions.size >= 2) 2 else 1
        var restored = ui.game
        repeat(plies) { restored = previousPositions.removeAt(previousPositions.lastIndex) }
        _uiState.update { it.copy(
            game = restored,
            outcome = null,
            isAiThinking = false,
            selectedSquare = null,
            legalTargets = emptySet(),
            coachMessage = "Move undone",
        ) }
        if (restored.moveHistory.isEmpty()) clearSavedGame() else saveGame()
        maybePlayAi()
    }

    fun requestHint() {
        val snapshot = _uiState.value
        // Engine help in a match against a real player would be cheating.
        if (snapshot.isOnline || snapshot.outcome != null || snapshot.isAiThinking || snapshot.pendingPromotion.isNotEmpty()) return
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
        if (ui.isOnline) return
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

    /** Leaves the board. An offline game is kept; a live online match must be resigned first. */
    fun leaveGame() {
        pause()
        hasGame = false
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
                outcome = if (it.isOnline) null else ChessRules.outcome(next),
                coachMessage = null,
                drawOfferReceived = false,
                drawOfferSent = false,
            )
        }
        if (sendOnline && current.config.mode == GameMode.ONLINE) onlineClient.sendMove(move)
        if (_uiState.value.outcome != null) {
            clockJob?.cancel()
            if (!current.isOnline) clearSavedGame()
        } else {
            saveGame()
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
                            if (ui.isOnline) ui.copy(whiteTimeMs = 0) else ui.copy(
                                whiteTimeMs = 0,
                                outcome = timeoutOutcome(ui.game, Color.BLACK),
                            )
                        } else ui.copy(whiteTimeMs = remaining)
                    } else {
                        val remaining = (ui.blackTimeMs ?: 0L) - elapsed
                        if (remaining <= 0) {
                            if (ui.isOnline) ui.copy(blackTimeMs = 0) else ui.copy(
                                blackTimeMs = 0,
                                outcome = timeoutOutcome(ui.game, Color.WHITE),
                            )
                        } else ui.copy(blackTimeMs = remaining)
                    }
                }
                if (_uiState.value.outcome != null) {
                    if (!_uiState.value.isOnline) clearSavedGame()
                    return@launch
                }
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
            OnlineEvent.Waiting -> _uiState.update { it.copy(onlinePhase = OnlinePhase.SEARCHING) }
            OnlineEvent.Reconnecting -> _uiState.update {
                it.copy(
                    onlinePhase = if (it.matchStarted) OnlinePhase.RECONNECTING else OnlinePhase.CONNECTING,
                    selectedSquare = null,
                    legalTargets = emptySet(),
                    pendingPromotion = emptyList(),
                )
            }
            is OnlineEvent.MatchState -> {
                val game = GameState.after(event.moves)
                _uiState.update {
                    val viewMode = event.viewMode ?: it.viewMode
                    it.copy(
                        game = game,
                        config = it.config.copy(playerColor = event.color, viewMode = viewMode),
                        viewMode = viewMode,
                        whiteTimeMs = event.whiteTimeMs,
                        blackTimeMs = event.blackTimeMs,
                        onlinePhase = OnlinePhase.PLAYING,
                        matchStarted = true,
                        stake = event.stake,
                        opponentName = event.opponent,
                        opponentRating = event.opponentRating,
                        opponentCountry = event.opponentCountry,
                        opponentConnected = event.opponentConnected,
                        drawOfferReceived = event.drawOffered,
                        drawOfferSent = false,
                        viewRequest = null,
                        selectedSquare = null,
                        legalTargets = emptySet(),
                        pendingPromotion = emptyList(),
                    )
                }
                startClock()
            }
            is OnlineEvent.MoveReceived -> {
                if (event.move in ChessRules.legalMoves(_uiState.value.game)) {
                    makeMove(event.move, sendOnline = false)
                    _uiState.update { it.copy(whiteTimeMs = event.whiteTimeMs, blackTimeMs = event.blackTimeMs) }
                }
            }
            is OnlineEvent.MoveAccepted -> _uiState.update {
                it.copy(whiteTimeMs = event.whiteTimeMs, blackTimeMs = event.blackTimeMs)
            }
            is OnlineEvent.GameFinished -> {
                clockJob?.cancel()
                _uiState.update {
                    it.copy(
                        outcome = GameOutcome(gameEndFor(event.reason), event.winner),
                        onlinePhase = OnlinePhase.FINISHED,
                        matchStarted = true,
                        tokenChange = event.tokenChange,
                        newBalance = event.balance,
                        ratingChange = event.ratingChange,
                        newRating = event.rating,
                        drawOfferReceived = false,
                        viewRequest = null,
                        pendingPromotion = emptyList(),
                        selectedSquare = null,
                        legalTargets = emptySet(),
                    )
                }
            }
            is OnlineEvent.OpponentConnection -> _uiState.update { it.copy(opponentConnected = event.connected) }
            OnlineEvent.DrawOffered -> _uiState.update { it.copy(drawOfferReceived = true) }
            OnlineEvent.DrawDeclined -> _uiState.update { it.copy(coachMessage = "Draw declined") }
            is OnlineEvent.Notice -> _uiState.update { it.copy(coachMessage = event.message) }
            is OnlineEvent.Closed -> {
                clockJob?.cancel()
                _uiState.update { it.copy(onlinePhase = OnlinePhase.CLOSED, onlineMessage = event.message) }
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
            OnlineEvent.ViewChangeDeclined -> _uiState.update {
                it.copy(
                    viewRequest = null,
                    viewStatusMessage = "View request declined",
                )
            }
            OnlineEvent.ViewChangeExpired -> _uiState.update {
                it.copy(
                    viewRequest = null,
                    viewStatusMessage = "View request expired",
                )
            }
        }
    }

    private fun gameEndFor(reason: String): GameEnd = when (reason) {
        "checkmate" -> GameEnd.CHECKMATE
        "timeout" -> GameEnd.TIMEOUT
        "timeout draw" -> GameEnd.TIMEOUT_DRAW
        "resignation" -> GameEnd.RESIGNATION
        "disconnect" -> GameEnd.DISCONNECT
        "threefold repetition" -> GameEnd.THREEFOLD_REPETITION
        "fivefold repetition" -> GameEnd.FIVEFOLD_REPETITION
        "fifty-move rule" -> GameEnd.FIFTY_MOVE_RULE
        "seventy-five-move rule" -> GameEnd.SEVENTY_FIVE_MOVE_RULE
        "insufficient material" -> GameEnd.INSUFFICIENT_MATERIAL
        "stalemate" -> GameEnd.STALEMATE
        "draw agreement" -> GameEnd.DRAW_AGREEMENT
        else -> GameEnd.ABORTED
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
