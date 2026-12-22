package com.chessking.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessking.app.chess.Color
import com.chessking.app.chess.Piece
import com.chessking.app.chess.PieceType
import com.chessking.app.ui.components.LinkRow
import com.chessking.app.ui.components.Panel
import com.chessking.app.ui.components.PieceImage
import com.chessking.app.ui.components.ScreenHeader
import com.chessking.app.ui.theme.GoldLight
import com.chessking.app.ui.theme.Ivory
import com.chessking.app.ui.theme.Muted
import com.chessking.app.ui.theme.SurfaceRaised

private class Lesson(val piece: PieceType, val title: String, val points: List<String>)

private val lessons = listOf(
    Lesson(PieceType.KING, "How to win", listOf(
        "Attack the enemy king so that it cannot escape. That is checkmate, and it ends the game.",
        "A king under attack is in check. You must answer check at once: move the king, block the attack, or capture the attacker.",
        "You also win if your opponent resigns or runs out of time while you still have pieces that could give checkmate.",
    )),
    Lesson(PieceType.KNIGHT, "How the pieces move", listOf(
        "King: one square in any direction.",
        "Queen: any distance in a straight line or diagonally.",
        "Rook: any distance along a row or column.",
        "Bishop: any distance diagonally, so it always stays on one color.",
        "Knight: an L shape, two squares one way and one to the side. It can jump over pieces.",
        "Pawn: one square forward, or two from its starting square. It captures one square diagonally forward.",
    )),
    Lesson(PieceType.ROOK, "Special moves", listOf(
        "Castling: move the king two squares toward a rook, and the rook crosses to its other side. Neither may have moved, the squares between must be empty, and the king may not start in, cross, or land in check.",
        "En passant: when a pawn advances two squares and lands beside yours, you may capture it as if it had moved one. You must do so on the very next move.",
        "Promotion: a pawn that reaches the far side becomes a queen, rook, bishop, or knight.",
    )),
    Lesson(PieceType.BISHOP, "When a game is drawn", listOf(
        "Stalemate: the player to move has no legal move but is not in check.",
        "Agreement: in an online match, tap Draw to offer one.",
        "Repetition: tap Draw to claim when the same position has occurred three times.",
        "Fifty moves: tap Draw to claim after fifty moves by each side without a capture or pawn move.",
        "Neither side has enough pieces left to give checkmate.",
    )),
    Lesson(PieceType.QUEEN, "Tokens and stakes", listOf(
        "Every new account receives 1,000 tokens.",
        "Both players put in the same stake when an online match begins, and the winner takes both.",
        "A draw returns each player's stake.",
        "If you lose your connection you have one minute to come back before the match is forfeited. Your clock keeps running.",
        "If someone drops out before both players have moved, the match is cancelled and stakes are returned.",
        "Collect 100 free tokens every day from Home. Free matches are always open too.",
        "You can play the same person for tokens three times a day. After that, your matches together are free.",
    )),
    Lesson(PieceType.ROOK, "Ratings and fair matches", listOf(
        "Everyone starts at 1000. Beating a stronger player raises your rating more than beating a weaker one.",
        "A question mark, as in 1000?, means you haven't played enough for the rating to be reliable. It moves in big steps until then.",
        "We look for opponents close to your rating first, then widen the search while you wait.",
        "Help from a chess program or another person is not allowed in online matches.",
    )),
    Lesson(PieceType.PAWN, "Opening advice", listOf(
        "Put a pawn in the center early, usually on e4 or d4.",
        "Bring out knights and bishops before the queen.",
        "Castle early to protect your king.",
        "Before every move, check what your opponent's last move is threatening.",
    )),
)

@Composable
fun LearnScreen() {
    var open by rememberSaveable { mutableIntStateOf(0) }
    var showCredits by remember { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { ScreenHeader("Learn chess") }
        itemsIndexed(lessons) { index, lesson ->
            val expanded = open == index
            Panel(Modifier.clickable(onClickLabel = if (expanded) "Collapse" else "Expand") { open = if (expanded) -1 else index }) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PieceImage(Piece(Color.WHITE, lesson.piece), Modifier.size(34.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(lesson.title, Modifier.weight(1f), color = Ivory, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, tint = Muted)
                }
                AnimatedVisibility(expanded) {
                    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        lesson.points.forEach { Text(it, color = Ivory.copy(alpha = 0.82f), fontSize = 14.sp, lineHeight = 20.sp) }
                    }
                }
            }
        }
        item {
            LinkRow("Credits and licenses", { showCredits = true }, Muted)
            Spacer(Modifier.height(12.dp))
        }
    }
    if (showCredits) CreditsDialog { showCredits = false }
}

@Composable
private fun CreditsDialog(onDismiss: () -> Unit) {
    val assets = LocalContext.current.assets
    val text = remember { assets.open("licenses.txt").bufferedReader().use { it.readText() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceRaised,
        title = { Text("Credits and licenses", color = Ivory) },
        text = { Text(text, Modifier.verticalScroll(rememberScrollState()), color = Muted, fontSize = 13.sp) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = GoldLight) } },
    )
}
