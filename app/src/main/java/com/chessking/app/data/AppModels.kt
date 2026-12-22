package com.chessking.app.data

import androidx.compose.ui.graphics.Color
import com.chessking.app.chess.Color as PieceColor

enum class GameMode { COMPUTER, LOCAL, ONLINE }

enum class ViewMode(val label: String, val shortLabel: String) {
    TWO_D("2D View", "2D"),
    THREE_D("3D View", "3D");

    fun toServerValue(): String = if (this == TWO_D) "2d" else "3d"

    companion object {
        fun fromServerValue(value: String?): ViewMode = when (value?.lowercase()) {
            "3d" -> THREE_D
            else -> TWO_D
        }
    }
}

data class ViewChangeRequest(
    val requestedBy: com.chessking.app.chess.Color,
    val requestedMode: ViewMode,
    val expiresAtMs: Long,
)

enum class TimeControl(val label: String, val millis: Long?, val incrementMillis: Long = 0) {
    BULLET_1("1 min", 60_000),
    BULLET_2("2 min", 120_000),
    BLITZ_3_2("3 | 2", 180_000, 2_000),
    BLITZ_5("5 min", 300_000),
    BLITZ_5_3("5 | 3", 300_000, 3_000),
    RAPID_10("10 min", 600_000),
    RAPID_15("15 min", 900_000),
    CLASSICAL_30("30 min", 1_800_000),
    CLASSICAL_60("1 hour", 3_600_000),
    UNLIMITED("No limit", null),
}

data class GameConfig(
    val mode: GameMode = GameMode.COMPUTER,
    val timeControl: TimeControl = TimeControl.RAPID_10,
    val aiLevel: Int = 5,
    val playerColor: PieceColor = PieceColor.WHITE,
    val viewMode: ViewMode = ViewMode.TWO_D,
)

data class BoardSkin(
    val name: String,
    val subtitle: String,
    val light: Color,
    val dark: Color,
    val accent: Color,
)

val boardSkins = listOf(
    BoardSkin("Royal Emerald", "Deep green & ivory", Color(0xFFE9E4D0), Color(0xFF476B5B), Color(0xFFD6AC62)),
    BoardSkin("Midnight Gold", "Obsidian & champagne", Color(0xFFD8CBAF), Color(0xFF30343B), Color(0xFFE3B967)),
    BoardSkin("Classic Walnut", "Warm carved timber", Color(0xFFF0D9B5), Color(0xFF946A4A), Color(0xFFC68A4A)),
    BoardSkin("Arctic", "Frost & deep ocean", Color(0xFFE8F1F5), Color(0xFF547A91), Color(0xFF79C6E3)),
    BoardSkin("Imperial Ruby", "Pearl & burgundy", Color(0xFFF1E1D7), Color(0xFF8A3F50), Color(0xFFD9A65A)),
    BoardSkin("Royal Amethyst", "Lavender & plum", Color(0xFFE9E0F0), Color(0xFF70577F), Color(0xFFC29BDD)),
    BoardSkin("Carbon", "Silver & graphite", Color(0xFFD3D6D8), Color(0xFF454B52), Color(0xFF64D8CB)),
    BoardSkin("Sapphire", "Porcelain & navy", Color(0xFFDAE5ED), Color(0xFF365873), Color(0xFF79AEE3)),
    BoardSkin("Rosewood", "Cream & mahogany", Color(0xFFF2DFCB), Color(0xFF7A443F), Color(0xFFE7A17D)),
    BoardSkin("Tournament", "Modern neutral", Color(0xFFEEEED2), Color(0xFF769656), Color(0xFFF5D76E)),
)
