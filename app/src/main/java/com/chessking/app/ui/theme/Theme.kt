package com.chessking.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Ink = Color(0xFF0B1018)
val Surface = Color(0xFF121A25)
val SurfaceRaised = Color(0xFF1A2431)
val Gold = Color(0xFFD6AC62)
val GoldLight = Color(0xFFF0D18E)
val Ivory = Color(0xFFF4F0E7)
val Muted = Color(0xFF98A3B2)
val Success = Color(0xFF6BCB9B)
val Danger = Color(0xFFE57373)

private val ChessKingColors = darkColorScheme(
    primary = Gold,
    onPrimary = Ink,
    primaryContainer = Color(0xFF453719),
    onPrimaryContainer = GoldLight,
    secondary = Color(0xFF8DB9A5),
    background = Ink,
    onBackground = Ivory,
    surface = Surface,
    onSurface = Ivory,
    surfaceVariant = SurfaceRaised,
    onSurfaceVariant = Muted,
    error = Danger,
)

@Composable
fun ChessKingTheme(
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = ChessKingColors,
        typography = androidx.compose.material3.Typography(
            displayLarge = TextStyle(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 44.sp,
                letterSpacing = (-1).sp,
            ),
            headlineLarge = TextStyle(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp,
            ),
            headlineMedium = TextStyle(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 24.sp,
            ),
            titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
            titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
            bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
            bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
            labelLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp),
        ),
        content = content,
    )
}
