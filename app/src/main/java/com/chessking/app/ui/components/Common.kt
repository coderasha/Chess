package com.chessking.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessking.app.data.boardSkins
import com.chessking.app.ui.theme.Gold
import com.chessking.app.ui.theme.GoldLight
import com.chessking.app.ui.theme.Ink
import com.chessking.app.ui.theme.Ivory
import com.chessking.app.ui.theme.Muted

val PanelColor = Color(0xFF15161A)
val PanelBorder = Color(0x33D6AC62)
private val GoldBrush = Brush.horizontalGradient(listOf(GoldLight, Gold, Color(0xFFC08A35)))

fun formatTokens(amount: Int): String = "%,d".format(amount)

fun formatTokenChange(amount: Int): String = when {
    amount > 0 -> "+${formatTokens(amount)}"
    amount < 0 -> "−${formatTokens(-amount)}"
    else -> "0"
}

/** The gold crown coin that stands for tokens everywhere in the app. */
@Composable
fun TokenIcon(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2
        drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFE9B5), Color(0xFFB87F2B))), r)
        drawCircle(Color(0xFFD9A648), r * 0.82f)
        drawCircle(Color(0xFF8A5A17), r * 0.82f, style = Stroke(r * 0.06f))
        val crown = Path().apply {
            fun at(x: Float, y: Float) = Offset(center.x + r * x, center.y + r * y)
            val points = listOf(
                at(-.44f, .34f), at(-.5f, -.22f), at(-.22f, .02f), at(0f, -.42f),
                at(.22f, .02f), at(.5f, -.22f), at(.44f, .34f),
            )
            moveTo(points[0].x, points[0].y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
        drawPath(crown, Color(0xFF5E3B0B))
    }
}

@Composable
fun TokenAmount(
    amount: Int,
    modifier: Modifier = Modifier,
    fontSize: Int = 15,
    color: Color = Ivory,
) {
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = "${formatTokens(amount)} tokens" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TokenIcon((fontSize * 1.25f).dp)
        Spacer(Modifier.width((fontSize * 0.4f).dp))
        Text(formatTokens(amount), color = color, fontSize = fontSize.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun BalanceChip(balance: Int, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = PanelColor, border = BorderStroke(1.dp, PanelBorder)) {
        TokenAmount(balance, Modifier.padding(horizontal = 12.dp, vertical = 9.dp))
    }
}

@Composable
fun GoldButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
) {
    val active = enabled && !busy
    Button(
        onClick = onClick,
        enabled = active,
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(CircleShape)
            .background(if (enabled) GoldBrush else Brush.horizontalGradient(listOf(Color(0xFF2B2A28), Color(0xFF2B2A28)))),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = Ink,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = Muted,
        ),
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Ink, strokeWidth = 2.5.dp)
        else Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(PanelColor)
            .border(1.dp, PanelBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
    ) {
        if (title != null) {
            Text(title, color = GoldLight, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
        }
        content()
    }
}

@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Ivory)
            }
            Spacer(Modifier.width(4.dp))
        }
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, color = Ivory)
        trailing()
    }
}

@Composable
fun SoundToggle(on: Boolean, onChange: (Boolean) -> Unit) {
    IconButton(onClick = { onChange(!on) }) {
        Icon(
            if (on) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
            contentDescription = if (on) "Turn sound off" else "Turn sound on",
            tint = if (on) GoldLight else Muted,
        )
    }
}

@Composable
fun SelectPill(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) GoldBrush else Brush.horizontalGradient(listOf(Color(0xFF24242A), Color(0xFF1D1D22))))
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.invoke()
        Text(
            text,
            color = if (selected) Ink else if (enabled) Ivory else Muted.copy(alpha = 0.45f),
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MiniBoard(index: Int, side: Dp = 54.dp) {
    val skin = boardSkins[index]
    Column(Modifier.size(side).clip(RoundedCornerShape(10.dp))) {
        repeat(4) { row ->
            Row(Modifier.weight(1f)) {
                repeat(4) { col ->
                    Box(
                        Modifier.weight(1f).fillMaxSize()
                            .background(if ((row + col) % 2 == 0) skin.light else skin.dark),
                    )
                }
            }
        }
    }
}

/** Artwork whose edges dissolve into whatever is behind it. */
@Composable
fun FadedArt(
    @DrawableRes image: Int,
    modifier: Modifier = Modifier,
    fadeStart: Boolean = false,
    fadeEnd: Boolean = false,
    fadeBottom: Boolean = false,
    alignment: Alignment = Alignment.Center,
) {
    Image(
        painter = painterResource(image),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        alignment = alignment,
        modifier = modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val clear = Color.Transparent
                val solid = Color.Black
                if (fadeStart) drawRect(Brush.horizontalGradient(0f to clear, 0.45f to solid), blendMode = BlendMode.DstIn)
                if (fadeEnd) drawRect(Brush.horizontalGradient(0.55f to solid, 1f to clear), blendMode = BlendMode.DstIn)
                if (fadeBottom) drawRect(Brush.verticalGradient(0.65f to solid, 1f to clear), blendMode = BlendMode.DstIn)
            },
    )
}

/** Centered message for loading, empty, and error states. */
@Composable
fun StatusMessage(text: String, modifier: Modifier = Modifier, loading: Boolean = false) {
    Column(
        modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(28.dp), color = Gold, strokeWidth = 3.dp)
        else Text(text, color = Muted, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

enum class MainTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    COMPETE("Compete", Icons.Rounded.Public),
    LEADERS("Leaders", Icons.Rounded.EmojiEvents),
    LEARN("Learn", Icons.Rounded.School),
    PROFILE("Profile", Icons.Rounded.Person),
}

@Composable
fun MainNavigation(current: MainTab, onSelect: (MainTab) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF101116))
            .navigationBarsPadding()
            .padding(horizontal = 6.dp, vertical = 6.dp),
    ) {
        MainTab.entries.forEach { tab ->
            val selected = tab == current
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .selectable(selected = selected, role = Role.Tab) { onSelect(tab) }
                    .padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(tab.icon, contentDescription = null, tint = if (selected) GoldLight else Muted)
                Spacer(Modifier.height(3.dp))
                Text(
                    tab.label,
                    color = if (selected) GoldLight else Muted,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}

/** A tappable row used for secondary destinations. */
@Composable
fun LinkRow(text: String, onClick: () -> Unit, color: Color = Ivory) {
    Text(
        text,
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 14.dp),
        color = color,
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
    )
}
