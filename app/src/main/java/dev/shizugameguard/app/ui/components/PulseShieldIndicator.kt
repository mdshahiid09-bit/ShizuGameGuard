package dev.shizugameguard.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.shizugameguard.app.ui.theme.NeonCyan
import dev.shizugameguard.app.ui.theme.NeonGreen
import dev.shizugameguard.app.ui.theme.NeonMagenta

enum class ShieldVisualMode {
    IDLE,
    CONNECTED,
    WATCHING,
    GAME_ACTIVE
}

@Composable
fun PulseShieldIndicator(
    mode: ShieldVisualMode,
    modifier: Modifier = Modifier,
    size: Dp = 116.dp
) {
    val targetColor = when (mode) {
        ShieldVisualMode.IDLE -> MaterialTheme.colorScheme.outline
        ShieldVisualMode.CONNECTED -> NeonGreen
        ShieldVisualMode.WATCHING -> NeonCyan
        ShieldVisualMode.GAME_ACTIVE -> NeonMagenta
    }
    val ringColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(450),
        label = "shieldColor"
    )

    val transition = rememberInfiniteTransition(label = "pulse")
    val duration = when (mode) {
        ShieldVisualMode.GAME_ACTIVE -> 1100
        ShieldVisualMode.WATCHING -> 2400
        else -> 3200
    }
    val pulseProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = duration, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseProgress"
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        if (mode == ShieldVisualMode.WATCHING || mode == ShieldVisualMode.GAME_ACTIVE) {
            Canvas(modifier = Modifier.size(size)) {
                val maxRadius = this.size.minDimension / 2f
                val innerRadius = maxRadius * 0.56f
                val radius1 = innerRadius + (maxRadius - innerRadius) * pulseProgress
                val alpha1 = (1f - pulseProgress) * 0.65f

                drawCircle(
                    color = ringColor.copy(alpha = alpha1),
                    radius = radius1,
                    style = Stroke(width = 3.5.dp.toPx())
                )

                val secondProgress = (pulseProgress + 0.5f) % 1f
                val radius2 = innerRadius + (maxRadius - innerRadius) * secondProgress
                val alpha2 = (1f - secondProgress) * 0.38f
                drawCircle(
                    color = ringColor.copy(alpha = alpha2),
                    radius = radius2,
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }
        }

        val borderBrush = Brush.linearGradient(
            colors = listOf(ringColor.copy(alpha = 0.85f), ringColor.copy(alpha = 0.25f))
        )

        Box(
            modifier = Modifier
                .size(size * 0.62f)
                .clip(CircleShape)
                .background(ringColor.copy(alpha = 0.16f))
                .border(1.5.dp, borderBrush, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(targetState = mode, label = "shieldIcon") { currentMode ->
                val icon = when (currentMode) {
                    ShieldVisualMode.IDLE -> Icons.Rounded.Shield
                    ShieldVisualMode.CONNECTED -> Icons.Rounded.VerifiedUser
                    ShieldVisualMode.WATCHING -> Icons.Rounded.Shield
                    ShieldVisualMode.GAME_ACTIVE -> Icons.Rounded.SportsEsports
                }
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ringColor,
                    modifier = Modifier.size(size * 0.32f)
                )
            }
        }
    }
}

@Composable
fun AppIconImage(
    drawable: Drawable?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp
) {
    val bitmap = remember(drawable) {
        drawable?.let { renderDrawableToBitmap(it, 96) }?.asImageBitmap()
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Android,
                contentDescription = contentDescription,
                tint = NeonCyan,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

private fun renderDrawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap? {
    return runCatching {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        bitmap
    }.getOrNull()
}
