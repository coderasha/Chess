package com.chessking.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessking.app.R
import com.chessking.app.chess.Color as PieceColor
import com.chessking.app.chess.Piece
import com.chessking.app.chess.PieceType
import com.chessking.app.data.GameMode
import com.chessking.app.data.TimeControl
import com.chessking.app.data.ViewMode
import com.chessking.app.data.boardSkins
import com.chessking.app.ui.components.FadedArt
import com.chessking.app.ui.components.GoldButton
import com.chessking.app.ui.components.MiniBoard
import com.chessking.app.ui.components.Panel
import com.chessking.app.ui.components.PanelBorder
import com.chessking.app.ui.components.PanelColor
import com.chessking.app.ui.components.PieceImage
import com.chessking.app.ui.components.ScreenHeader
import com.chessking.app.ui.components.SelectPill
import com.chessking.app.ui.theme.Gold
import com.chessking.app.ui.theme.GoldLight
import com.chessking.app.ui.theme.Ivory
import com.chessking.app.ui.theme.Muted
import kotlin.math.roundToInt

@Composable
fun SetupScreen(
    mode: GameMode,
    selectedSkin: Int,
    viewMode: ViewMode,
    level: Int,
    time: TimeControl,
    side: PieceColor,
    onLevel: (Int) -> Unit,
    onTime: (TimeControl) -> Unit,
    onSide: (PieceColor) -> Unit,
    onBack: () -> Unit,
    onSkins: () -> Unit,
    onSelectViewMode: (ViewMode) -> Unit,
    onStart: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        FadedArt(
            R.drawable.art_setup,
            Modifier.align(Alignment.TopEnd).width(210.dp).height(148.dp),
            fadeStart = true,
            fadeBottom = true,
        )
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            ScreenHeader(if (mode == GameMode.COMPUTER) "Computer match" else "Two players", onBack = onBack)
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Spacer(Modifier.height(12.dp))
                if (mode == GameMode.COMPUTER) {
                    Panel(title = "Opponent strength") {
                        Text("Level $level", style = MaterialTheme.typography.headlineMedium, color = Ivory)
                        Text(levelLabel(level), color = GoldLight, fontSize = 15.sp)
                        Slider(
                            value = level.toFloat(),
                            onValueChange = { onLevel(it.roundToInt().coerceIn(1, 10)) },
                            valueRange = 1f..10f,
                            steps = 8,
                            modifier = Modifier.semantics { contentDescription = "Opponent strength" },
                            colors = SliderDefaults.colors(
                                thumbColor = GoldLight,
                                activeTrackColor = Gold,
                                inactiveTrackColor = Color(0xFF3A3834),
                                activeTickColor = Color(0xFF7A5A24),
                                inactiveTickColor = Muted,
                            ),
                        )
                    }
                }
                Panel(title = "Time control") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TimeControl.entries.chunked(4).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { SelectPill(it.label, time == it, Modifier.weight(1f)) { onTime(it) } }
                            }
                        }
                    }
                }
                if (mode == GameMode.COMPUTER) {
                    Panel(title = "Play as") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SelectPill("White", side == PieceColor.WHITE, Modifier.weight(1f), icon = { KingIcon(PieceColor.WHITE) }) { onSide(PieceColor.WHITE) }
                            SelectPill("Black", side == PieceColor.BLACK, Modifier.weight(1f), icon = { KingIcon(PieceColor.BLACK) }) { onSide(PieceColor.BLACK) }
                        }
                    }
                }
                Panel(title = "Board") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MiniBoard(selectedSkin, 56.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(boardSkins[selectedSkin].name, color = Ivory, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(boardSkins[selectedSkin].subtitle, color = Muted, fontSize = 13.sp)
                        }
                        OutlinedButton(onClick = onSkins, border = BorderStroke(1.dp, PanelBorder)) {
                            Text("Change", color = GoldLight)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    ViewModePicker(viewMode, onSelectViewMode)
                }
                Spacer(Modifier.height(4.dp))
            }
            GoldButton("Start match", onStart, Modifier.padding(vertical = 12.dp))
        }
    }
}

@Composable
private fun KingIcon(color: PieceColor) =
    PieceImage(Piece(color, PieceType.KING), Modifier.padding(end = 6.dp).size(32.dp))

@Composable
fun ViewModePicker(selected: ViewMode, onSelect: (ViewMode) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ViewMode.entries.forEach { mode ->
            SelectPill(mode.label, selected == mode, Modifier.weight(1f)) { onSelect(mode) }
        }
    }
}

@Composable
fun SkinsScreen(selected: Int, onSelect: (Int) -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        ScreenHeader("Board themes", onBack = onBack)
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(boardSkins) { index, skin ->
                val isSelected = index == selected
                Surface(
                    onClick = { onSelect(index) },
                    shape = RoundedCornerShape(18.dp),
                    color = if (isSelected) Color(0xFF2A2215) else PanelColor,
                    border = BorderStroke(1.dp, if (isSelected) Gold else Color.White.copy(alpha = 0.07f)),
                ) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        MiniBoard(index)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(skin.name, color = Ivory, fontWeight = FontWeight.Bold)
                            Text(skin.subtitle, color = Muted, fontSize = 13.sp)
                        }
                        if (isSelected) Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = GoldLight)
                    }
                }
            }
            item { Spacer(Modifier.navigationBarsPadding().height(16.dp)) }
        }
    }
}

private fun levelLabel(level: Int): String = when (level) {
    1 -> "First Steps"
    2 -> "Apprentice"
    3 -> "Club Beginner"
    4 -> "Club Player"
    5 -> "Challenger"
    6 -> "Advanced"
    7 -> "Expert"
    8 -> "Master"
    9 -> "Grandmaster"
    else -> "The King"
}
