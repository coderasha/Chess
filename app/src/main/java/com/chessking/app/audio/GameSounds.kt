package com.chessking.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.view.HapticFeedbackConstants
import androidx.annotation.RawRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.chessking.app.R
import com.chessking.app.chess.Color
import com.chessking.app.chess.GameState
import com.chessking.app.data.GameMode
import com.chessking.app.viewmodel.GameUiState
import kotlinx.coroutines.delay

enum class GameSound(@RawRes val file: Int) {
    MOVE(R.raw.sound_move),
    CAPTURE(R.raw.sound_capture),
    CHECK(R.raw.sound_check),
    START(R.raw.sound_start),
    WIN(R.raw.sound_win),
    LOSE(R.raw.sound_lose),
    DRAW(R.raw.sound_draw),
    LOW_TIME(R.raw.sound_low_time),
}

class GameSounds(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(3)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val ids = GameSound.entries.associateWith { pool.load(context, it.file, 1) }

    fun play(sound: GameSound) {
        pool.play(ids.getValue(sound), 1f, 1f, 1, 0, 1f)
    }

    fun release() = pool.release()
}

@Composable
fun rememberGameSounds(): GameSounds {
    val context = LocalContext.current.applicationContext
    val sounds = remember { GameSounds(context) }
    DisposableEffect(Unit) { onDispose(sounds::release) }
    return sounds
}

/** Plays a sound and a light tap for each move made on [game]. */
@Composable
fun MoveFeedback(game: GameState, sounds: GameSounds, enabled: Boolean) {
    val view = LocalView.current
    val count = game.sanHistory.size
    var heard by remember { mutableIntStateOf(count) }
    LaunchedEffect(count) {
        // Undoing moves and catching up after a reconnect stay silent.
        val isNewMove = count == heard + 1
        heard = count
        if (!enabled || !isNewMove) return@LaunchedEffect
        val san = game.sanHistory.last()
        sounds.play(
            when {
                san.last() in "+#" -> GameSound.CHECK
                'x' in san -> GameSound.CAPTURE
                else -> GameSound.MOVE
            },
        )
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }
}

/** Sounds for a whole game: moves, the start and end of a match, and running low on time. */
@Composable
fun GameFeedback(state: GameUiState, sounds: GameSounds, enabled: Boolean) {
    MoveFeedback(state.game, sounds, enabled)
    LaunchedEffect(state.matchStarted) {
        if (enabled && state.matchStarted && state.game.moveHistory.isEmpty()) sounds.play(GameSound.START)
    }
    LaunchedEffect(state.outcome) {
        val outcome = state.outcome ?: return@LaunchedEffect
        if (!enabled) return@LaunchedEffect
        delay(350) // Lets the final move be heard first.
        sounds.play(
            when {
                outcome.winner == null -> GameSound.DRAW
                state.config.mode == GameMode.LOCAL || outcome.winner == state.config.playerColor -> GameSound.WIN
                else -> GameSound.LOSE
            },
        )
    }
    val clock = if (state.config.playerColor == Color.WHITE) state.whiteTimeMs else state.blackTimeMs
    val low = state.config.mode != GameMode.LOCAL && state.outcome == null && clock != null && clock in 1..10_000
    LaunchedEffect(low) { if (enabled && low) sounds.play(GameSound.LOW_TIME) }
}
