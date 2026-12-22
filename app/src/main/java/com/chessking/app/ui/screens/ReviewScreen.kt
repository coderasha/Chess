package com.chessking.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.LastPage
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessking.app.chess.ChessRules
import com.chessking.app.chess.GameState
import com.chessking.app.chess.Move
import com.chessking.app.data.ViewMode
import com.chessking.app.data.boardSkins
import com.chessking.app.rendering.GameBoardRenderers
import com.chessking.app.ui.components.ScreenHeader
import com.chessking.app.ui.components.StatusMessage
import com.chessking.app.ui.theme.Gold
import com.chessking.app.ui.theme.GoldLight
import com.chessking.app.ui.theme.Ink
import com.chessking.app.ui.theme.Ivory
import com.chessking.app.ui.theme.Muted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A finished game to step through. */
data class GameReview(val title: String, val result: String, val moves: List<Move>, val flipped: Boolean)

@Composable
fun ReviewScreen(review: GameReview, skinIndex: Int, viewMode: ViewMode, onBack: () -> Unit) {
    var positions by remember(review) { mutableStateOf<List<GameState>?>(null) }
    LaunchedEffect(review) {
        positions = withContext(Dispatchers.Default) { review.moves.runningFold(GameState.initial(), ChessRules::applyMove) }
    }
    val last = review.moves.size
    var ply by remember(review) { mutableIntStateOf(last) }
    val list = rememberLazyListState()
    LaunchedEffect(ply, positions) {
        if (positions != null) list.animateScrollToItem(((ply - 1) / 2 - 1).coerceAtLeast(0))
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ScreenHeader(review.title, onBack = onBack)
        Text(review.result, Modifier.fillMaxWidth().padding(start = 12.dp, bottom = 10.dp), color = Muted, fontSize = 14.sp)
        val shown = positions
        if (shown == null) {
            StatusMessage("", loading = true)
            return@Column
        }
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            GameBoardRenderers.resolve(viewMode).Render(
                game = shown[ply],
                skin = boardSkins[skinIndex],
                selectedSquare = null,
                legalTargets = emptySet(),
                flipped = review.flipped,
                onSquareTap = {},
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)),
            )
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            Step(Icons.Rounded.FirstPage, "Start position", ply > 0) { ply = 0 }
            Step(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous move", ply > 0) { ply-- }
            Step(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next move", ply < last) { ply++ }
            Step(Icons.Rounded.LastPage, "Final position", ply < last) { ply = last }
        }
        val notation = shown.last().sanHistory
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), state = list) {
            items((last + 1) / 2) { row ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${row + 1}.", Modifier.width(40.dp), color = Muted, fontSize = 15.sp)
                    for (index in row * 2..row * 2 + 1) {
                        val current = ply == index + 1
                        if (index < last) Text(
                            notation[index],
                            Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                                .background(if (current) Gold else Color.Transparent)
                                .clickable { ply = index + 1 }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            color = if (current) Ink else Ivory,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        ) else Spacer(Modifier.weight(1f))
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun Step(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick, enabled = enabled) {
        Icon(icon, contentDescription = label, tint = if (enabled) GoldLight else Muted.copy(alpha = 0.4f))
    }
}
