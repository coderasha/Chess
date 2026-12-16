package com.chessking.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessking.app.ui.theme.Gold
import com.chessking.app.ui.theme.Muted

@Composable
fun AudioControls(
    isAudioEnabled: Boolean,
    isAudioMuted: Boolean,
    isOpponentMuted: Boolean,
    onToggleAudio: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleOpponentMute: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Audio enable/disable button
        if (!isAudioEnabled) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(
                        color = Muted.copy(alpha = 0.2f),
                        shape = CircleShape,
                    )
                    .clickable(onClick = onToggleAudio)
                    .padding(6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("🎤", fontSize = 12.sp)
            }
        } else {
            // Mute/unmute own audio
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(
                        color = if (isAudioMuted) Muted.copy(alpha = 0.2f) else Gold.copy(alpha = 0.2f),
                        shape = CircleShape,
                    )
                    .clickable(onClick = onToggleMute)
                    .padding(6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (isAudioMuted) "🔇" else "🎤", fontSize = 12.sp)
            }

            Spacer(modifier = Modifier.padding(4.dp))

            // Mute/unmute opponent
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(
                        color = if (isOpponentMuted) Muted.copy(alpha = 0.2f) else Gold.copy(alpha = 0.2f),
                        shape = CircleShape,
                    )
                    .clickable(onClick = onToggleOpponentMute)
                    .padding(6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (isOpponentMuted) "🔇" else "🔊", fontSize = 12.sp)
            }
        }
    }
}
