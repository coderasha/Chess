package com.chessking.app.data

import android.content.Context
import androidx.core.content.edit
import com.chessking.app.chess.Color
import com.chessking.app.chess.Move
import com.chessking.app.chess.parseMove
import org.json.JSONObject

/** An unfinished game on this device. */
data class SavedGame(
    val config: GameConfig,
    val moves: List<Move>,
    val whiteTimeMs: Long?,
    val blackTimeMs: Long?,
)

class SavedGameStore(context: Context) {
    private val preferences = context.getSharedPreferences("chess_king", Context.MODE_PRIVATE)

    /** Null when nothing is saved, or when the save came from an incompatible version. */
    fun load(): SavedGame? = runCatching {
        val json = JSONObject(preferences.getString(KEY, null) ?: return null)
        SavedGame(
            config = GameConfig(
                mode = GameMode.valueOf(json.getString("mode")),
                timeControl = TimeControl.valueOf(json.getString("time")),
                aiLevel = json.getInt("level"),
                playerColor = Color.valueOf(json.getString("color")),
                viewMode = ViewMode.valueOf(json.getString("view")),
            ),
            moves = json.getString("moves").split(' ').map(::parseMove),
            whiteTimeMs = if (json.has("white")) json.getLong("white") else null,
            blackTimeMs = if (json.has("black")) json.getLong("black") else null,
        )
    }.getOrNull()

    fun save(game: SavedGame) {
        val json = JSONObject()
            .put("mode", game.config.mode.name)
            .put("time", game.config.timeControl.name)
            .put("level", game.config.aiLevel)
            .put("color", game.config.playerColor.name)
            .put("view", game.config.viewMode.name)
            .put("moves", game.moves.joinToString(" ") { it.coordinateNotation })
            .putOpt("white", game.whiteTimeMs)
            .putOpt("black", game.blackTimeMs)
        preferences.edit { putString(KEY, json.toString()) }
    }

    fun clear() = preferences.edit { remove(KEY) }

    private companion object {
        const val KEY = "saved_game"
    }
}
