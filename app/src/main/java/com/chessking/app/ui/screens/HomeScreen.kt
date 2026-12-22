package com.chessking.app.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessking.app.R
import com.chessking.app.data.GameMode
import com.chessking.app.data.SavedGame
import com.chessking.app.data.boardSkins
import com.chessking.app.online.UserProfile
import com.chessking.app.online.WELCOME_TOKENS
import com.chessking.app.ui.components.BalanceChip
import com.chessking.app.ui.components.FadedArt
import com.chessking.app.ui.components.LinkRow
import com.chessking.app.ui.components.PanelBorder
import com.chessking.app.ui.components.PanelColor
import com.chessking.app.ui.components.TokenIcon
import com.chessking.app.ui.components.formatTokens
import com.chessking.app.ui.theme.Gold
import com.chessking.app.ui.theme.GoldLight
import com.chessking.app.ui.theme.Ivory
import com.chessking.app.ui.theme.Muted
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    user: UserProfile?,
    savedGame: SavedGame?,
    onContinue: () -> Unit,
    onClaimBonus: () -> Unit,
    onPuzzles: () -> Unit,
    onOnline: () -> Unit,
    onProfile: () -> Unit,
    onSkins: () -> Unit,
    onOffline: (GameMode) -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(290.dp)) {
            FadedArt(
                R.drawable.art_king,
                Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(250.dp),
                fadeStart = true,
                fadeBottom = true,
            )
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Chess King",
                    Modifier.weight(1f),
                    color = GoldLight,
                    fontFamily = FontFamily.Serif,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (user != null) {
                    BalanceChip(user.balance, onProfile)
                } else {
                    Surface(onClick = onProfile, shape = CircleShape, color = PanelColor, border = BorderStroke(1.dp, PanelBorder)) {
                        Text("Sign in", Modifier.padding(horizontal = 16.dp, vertical = 10.dp), color = Ivory, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
            Text(
                buildAnnotatedString {
                    append("Master the\n")
                    withStyle(SpanStyle(color = GoldLight)) { append("Royal Game") }
                },
                Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 32.dp),
                color = Ivory,
                fontFamily = FontFamily.Serif,
                fontSize = 33.sp,
                lineHeight = 40.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        Column(
            Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (user == null) {
                TokenBanner("Get ${formatTokens(WELCOME_TOKENS)} tokens", "Create an account to play people online", onProfile)
            } else if (user.activeMatch != null) {
                TokenBanner("Your match is still running", "Rejoin before your place is lost", onOnline)
            }
            if (user?.nextBonusAt != null) DailyBonus(user.dailyBonus, user.nextBonusAt, onClaimBonus)
            if (savedGame != null) {
                val opponent = if (savedGame.config.mode == GameMode.LOCAL) "Two players" else "Computer, level ${savedGame.config.aiLevel}"
                Banner("Continue your game", "$opponent, move ${savedGame.moves.size / 2 + 1}", onContinue) {
                    Icon(Icons.Rounded.PlayCircle, contentDescription = null, Modifier.size(40.dp), tint = GoldLight)
                }
            }
            ModeCard(
                "Play online",
                "Stake tokens against players worldwide",
                R.drawable.art_globe,
                Color(0xFF14251F),
                onOnline,
            )
            ModeCard(
                "Play the computer",
                "Ten levels, from beginner to master",
                R.drawable.art_knight,
                Color(0xFF17171C),
            ) { onOffline(GameMode.COMPUTER) }
            ModeCard(
                "Two players",
                "Share this device with a friend",
                R.drawable.art_pawns,
                Color(0xFF281E19),
            ) { onOffline(GameMode.LOCAL) }
            ModeCard(
                "Checkmate puzzles",
                "Find the winning move, even offline",
                R.drawable.art_setup,
                Color(0xFF1B1F2B),
                onPuzzles,
            )
            LinkRow("Board themes (${boardSkins.size})", onSkins, GoldLight)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun DailyBonus(amount: Int, opensAt: Long, onClaim: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(opensAt) {
        while (true) {
            now = System.currentTimeMillis()
            delay(10_000)
        }
    }
    if (now >= opensAt) {
        TokenBanner("Collect $amount tokens", "Your daily bonus is ready", onClaim)
    } else {
        val minutes = (opensAt - now) / 60_000 + 1
        Text(
            "Next $amount free tokens in ${if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"}",
            Modifier.fillMaxWidth(),
            color = Muted,
            fontSize = 14.sp,
        )
    }
}

@Composable
private fun TokenBanner(title: String, subtitle: String, onClick: () -> Unit) =
    Banner(title, subtitle, onClick) { TokenIcon(40.dp) }

@Composable
private fun Banner(title: String, subtitle: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF2C2212),
        border = BorderStroke(1.dp, Gold.copy(alpha = 0.6f)),
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            icon()
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = GoldLight, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = Ivory.copy(alpha = 0.8f), fontSize = 13.sp)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = GoldLight)
        }
    }
}

@Composable
private fun ModeCard(
    title: String,
    subtitle: String,
    @DrawableRes art: Int,
    tint: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
    ) {
        Row(
            Modifier.fillMaxWidth().height(96.dp)
                .background(Brush.horizontalGradient(listOf(tint, PanelColor))),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FadedArt(art, Modifier.width(92.dp).fillMaxHeight(), fadeEnd = true)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Serif, color = Ivory)
                Spacer(Modifier.height(3.dp))
                Text(subtitle, color = Muted, fontSize = 13.sp)
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = Ivory,
                modifier = Modifier.padding(end = 14.dp),
            )
        }
    }
}
