package com.chessking.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessking.app.audio.GameSounds
import com.chessking.app.audio.MoveFeedback
import com.chessking.app.chess.Color as PieceColor
import com.chessking.app.data.ViewMode
import com.chessking.app.data.boardSkins
import com.chessking.app.rendering.GameBoardRenderers
import com.chessking.app.ui.components.GoldButton
import com.chessking.app.ui.components.PanelColor
import com.chessking.app.ui.components.ScreenHeader
import com.chessking.app.ui.components.SoundToggle
import com.chessking.app.ui.theme.Danger
import com.chessking.app.ui.theme.Gold
import com.chessking.app.ui.theme.GoldLight
import com.chessking.app.ui.theme.Ivory
import com.chessking.app.ui.theme.Muted
import com.chessking.app.ui.theme.Success
import com.chessking.app.viewmodel.PuzzlePhase
import com.chessking.app.viewmodel.PuzzleUiState
import com.chessking.app.viewmodel.PuzzleViewModel

private const val COLUMNS = 5

@Composable
fun PuzzleListScreen(state: PuzzleUiState, onOpen: (Int) -> Unit, onBack: () -> Unit) {
    val solvedCount = state.puzzles.count { it.fen in state.solved }
    // Opens near the current puzzle, with a few rows above it. Each section heading is an item too.
    val currentItem = state.index + (state.current?.moves ?: 0)
    val grid = rememberLazyGridState(initialFirstVisibleItemIndex = (currentItem - 3 * COLUMNS).coerceAtLeast(0))
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        ScreenHeader("Checkmate puzzles", onBack = onBack)
        Text("$solvedCount of ${state.puzzles.size} solved. Puzzle 1 is the easiest, ${state.puzzles.size} the hardest.", color = Muted, fontSize = 14.sp)
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { if (state.puzzles.isEmpty()) 0f else solvedCount / state.puzzles.size.toFloat() },
            modifier = Modifier.fillMaxWidth(),
            color = Gold,
            trackColor = PanelColor,
            drawStopIndicator = {},
        )
        LazyVerticalGrid(
            GridCells.Fixed(COLUMNS),
            state = grid,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.puzzles.indices.groupBy { state.puzzles[it].moves }.forEach { (moves, indices) ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "Checkmate in $moves",
                        Modifier.padding(top = 20.dp, bottom = 4.dp),
                        color = GoldLight,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                items(indices) { index ->
                    val solved = state.puzzles[index].fen in state.solved
                    val number = index + 1
                    Box(
                        Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (solved) Gold.copy(alpha = 0.22f) else PanelColor)
                            .border(1.dp, if (solved) Gold else Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                            .clickable { onOpen(index) }
                            .semantics { contentDescription = "Puzzle $number, mate in $moves" + if (solved) ", solved" else "" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("$number", color = if (solved) GoldLight else Ivory, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.navigationBarsPadding().height(16.dp)) }
        }
    }
}

@Composable
fun PuzzleScreen(
    state: PuzzleUiState,
    viewModel: PuzzleViewModel,
    skinIndex: Int,
    viewMode: ViewMode,
    sounds: GameSounds,
    soundOn: Boolean,
    onSound: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val puzzle = state.current ?: return
    val attacker = puzzle.start.sideToMove
    MoveFeedback(state.game, sounds, soundOn)

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ScreenHeader("Puzzle ${state.index + 1} of ${state.puzzles.size}", onBack = onBack) { SoundToggle(soundOn, onSound) }
        Text(
            "${if (attacker == PieceColor.WHITE) "White" else "Black"} to move. Checkmate in ${puzzle.moves}.",
            Modifier.padding(vertical = 10.dp),
            color = Ivory,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Box(Modifier.weight(1f, fill = false).aspectRatio(1f)) {
            GameBoardRenderers.resolve(viewMode).Render(
                game = state.game,
                skin = boardSkins[skinIndex],
                selectedSquare = state.selectedSquare,
                legalTargets = state.legalTargets,
                flipped = attacker == PieceColor.BLACK,
                onSquareTap = viewModel::tapSquare,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)),
            )
        }
        Text(
            when (state.phase) {
                PuzzlePhase.WRONG -> "That lets the king escape. Try again."
                PuzzlePhase.SOLVED -> "Checkmate. Well played."
                else -> state.hint
                    ?: when (state.movesLeft) {
                        puzzle.moves -> "Any move that forces mate in time counts."
                        1 -> "Good move. Now finish it."
                        else -> "Good move. Now checkmate in ${state.movesLeft}."
                    }
            },
            Modifier.padding(16.dp),
            color = when (state.phase) {
                PuzzlePhase.WRONG -> Danger
                PuzzlePhase.SOLVED -> Success
                else -> if (state.hint != null) GoldLight else Muted
            },
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
        )
        if (state.phase == PuzzlePhase.SOLVED) {
            val next = viewModel.nextUnsolved()
            GoldButton(
                if (next == null) "All puzzles solved" else "Next puzzle",
                { if (next == null) onBack() else viewModel.open(next) },
                Modifier.padding(horizontal = 12.dp),
            )
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(viewModel::restart, Modifier.weight(1f).height(52.dp)) { Text("Start over", color = Ivory) }
                OutlinedButton(viewModel::hint, Modifier.weight(1f).height(52.dp)) { Text("Hint", color = GoldLight) }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (state.pendingPromotion.isNotEmpty()) PromotionDialog(attacker, viewModel::choosePromotion, viewModel::dismissPromotion)
}
