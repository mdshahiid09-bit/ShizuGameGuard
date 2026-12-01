package dev.shizugameguard.app.ui.components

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap

enum class ShieldVisualMode {
    IDLE,
    WATCHING,
    GAME_ACTIVE
}

@Composable
fun PulseShieldIndicator(
    mode: ShieldVisualMode,
    modifier: Modifier = Modifier,
    size: Dp = 112.dp
) {
    val targetColor = when (mode) {
        ShieldVisualMode.IDLE -> MaterialTheme.colorScheme.outline
        ShieldVisualMode.WATCHING -> MaterialTheme.colorScheme.primary
        ShieldVisualMode.GAME_ACTIVE -> MaterialTheme.colorScheme.tertiary
    }
    val ringColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(500),
        label = "shieldColor"
    )

    val transition = rememberInfiniteTransition(label = "pulse")
    val duration = if (mode == ShieldVisualMode.GAME_ACTIVE) 1100 else 2200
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
        if (mode != ShieldVisualMode.IDLE) {
            Canvas(modifier = Modifier.size(size)) {
                val maxRadius = this.size.minDimension / 2f
                val innerRadius = maxRadius * 0.56f
                val radius1 = innerRadius + (maxRadius - innerRadius) * pulseProgress
                val alpha1 = (1f - pulseProgress) * 0.55f

                drawCircle(
                    color = ringColor.copy(alpha = alpha1),
                    radius = radius1,
                    style = Stroke(width = 4.dp.toPx())
                )

                val secondProgress = (pulseProgress + 0.5f) % 1f
                val radius2 = innerRadius + (maxRadius - innerRadius) * secondProgress
                val alpha2 = (1f - secondProgress) * 0.35f
                drawCircle(
                    color = ringColor.copy(alpha = alpha2),
                    radius = radius2,
                    style = Stroke(width = 3.dp.toPx())
                )
            }
        }

        Box(
            modifier = Modifier
                .size(size * 0.62f)
                .clip(CircleShape)
                .background(ringColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(targetState = mode, label = "shieldIcon") { currentMode ->
                val icon = when (currentMode) {
                    ShieldVisualMode.IDLE -> Icons.Rounded.Shield
                    ShieldVisualMode.WATCHING -> Icons.Rounded.VerifiedUser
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
        drawable?.let {
            runCatching { it.toBitmap(width = 96, height = 96).asImageBitmap() }.getOrNull()
        }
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
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
