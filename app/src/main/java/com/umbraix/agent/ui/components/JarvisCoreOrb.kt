package com.umbraix.agent.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.umbraix.agent.ui.theme.LocalUmbraixChrome

enum class JarvisOrbState {
    IDLE,
    LISTENING,
    THINKING,
    OVERLAY_ACTIVE
}

/**
 * Calm, minimal GNOME 50 / Libadwaita matte-frosted circle mark with a crisp 4-point spark.
 * - IDLE: quiet matte slate surface with 1dp hairline border.
 * - LISTENING: subtle concentric ring responding smoothly to [audioLevel].
 * - THINKING: clean rotating thin arc (only animates while active; zero idle GPU burn).
 * - OVERLAY_ACTIVE: restrained accent tint and hairline ring, clearly distinct from THINKING.
 */
@Composable
fun JarvisCoreOrb(
    state: JarvisOrbState,
    audioLevel: Float = 0f,
    size: Dp = 104.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val chrome = LocalUmbraixChrome.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val clampedLevel = audioLevel.coerceIn(0f, 1f)
    val levelState = animateFloatAsState(
        targetValue = if (state == JarvisOrbState.LISTENING) clampedLevel else 0f,
        animationSpec = tween(durationMillis = 110),
        label = "orbAudioLevel"
    )

    val scaleState = animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "orbPressScale"
    )

    // Only allocate the infinite transition while THINKING so IDLE/OVERLAY_ACTIVE burn zero frames.
    val rotationState: State<Float>? = if (state == JarvisOrbState.THINKING) {
        val infiniteTransition = rememberInfiniteTransition(label = "orbThinkingArc")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1350, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "orbThinkingRotation"
        )
    } else {
        null
    }

    val targetFill = when (state) {
        JarvisOrbState.IDLE -> if (chrome.isDark) chrome.cardElevated else chrome.card
        JarvisOrbState.LISTENING -> lerp(
            if (chrome.isDark) chrome.cardElevated else chrome.card,
            chrome.accent,
            if (chrome.isDark) 0.16f else 0.10f
        )
        JarvisOrbState.THINKING -> if (chrome.isDark) chrome.card else chrome.cardElevated
        JarvisOrbState.OVERLAY_ACTIVE -> lerp(
            if (chrome.isDark) chrome.card else chrome.card,
            chrome.accent,
            if (chrome.isDark) 0.22f else 0.12f
        )
    }

    val targetBorder = when (state) {
        JarvisOrbState.IDLE -> chrome.chromeBorder
        JarvisOrbState.LISTENING -> chrome.accent.copy(alpha = 0.55f)
        JarvisOrbState.THINKING -> chrome.divider
        JarvisOrbState.OVERLAY_ACTIVE -> chrome.accent.copy(alpha = 0.65f)
    }

    val targetIconTint = when (state) {
        JarvisOrbState.IDLE -> chrome.textPrimary
        JarvisOrbState.LISTENING -> if (chrome.isDark) {
            lerp(chrome.accent, Color.White, 0.30f)
        } else {
            chrome.accent
        }
        JarvisOrbState.THINKING -> chrome.textSecondary
        JarvisOrbState.OVERLAY_ACTIVE -> if (chrome.isDark) {
            lerp(chrome.accent, Color.White, 0.26f)
        } else {
            chrome.accent
        }
    }

    val fillColor by animateColorAsState(
        targetValue = targetFill,
        animationSpec = tween(durationMillis = 200),
        label = "orbFill"
    )
    val borderColor by animateColorAsState(
        targetValue = targetBorder,
        animationSpec = tween(durationMillis = 200),
        label = "orbBorder"
    )
    val iconTint by animateColorAsState(
        targetValue = targetIconTint,
        animationSpec = tween(durationMillis = 200),
        label = "orbIconTint"
    )

    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(bounded = true, color = chrome.accent),
            role = Role.Button,
            onClickLabel = when (state) {
                JarvisOrbState.LISTENING -> "Send voice"
                JarvisOrbState.THINKING -> "Processing request"
                JarvisOrbState.OVERLAY_ACTIVE -> "Toggle overlay controls"
                JarvisOrbState.IDLE -> "Start Umbraix Voice"
            },
            onClick = onClick
        )
    } else {
        Modifier
    }

    val accentColor = chrome.accent
    val activeRingStrokeDp = if (state == JarvisOrbState.OVERLAY_ACTIVE) 1.35.dp else 1.dp

    Box(
        modifier = modifier
            .then(if (onClick != null) Modifier.minimumInteractiveComponentSize() else Modifier)
            .size(size)
            .graphicsLayer {
                val s = scaleState.value
                scaleX = s
                scaleY = s
            }
            .drawWithCache {
                val outerStrokePx = activeRingStrokeDp.toPx()
                val outerStroke = Stroke(width = outerStrokePx)
                val arcStrokePx = 1.8.dp.toPx()
                val arcStroke = Stroke(width = arcStrokePx, cap = StrokeCap.Round)
                val listenStrokePx = 1.1.dp.toPx()
                val listenStroke = Stroke(width = listenStrokePx)

                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val maxRadius = (minOf(this.size.width, this.size.height) / 2f)
                val coreRadius = maxRadius * 0.78f
                val arcInset = maxRadius - coreRadius - arcStrokePx
                val arcTopLeft = Offset(center.x - (coreRadius + arcInset * 0.45f), center.y - (coreRadius + arcInset * 0.45f))
                val arcDiameter = (coreRadius + arcInset * 0.45f) * 2f
                val arcSize = Size(arcDiameter, arcDiameter)

                onDrawBehind {
                    // Subtle concentric outer ring on LISTENING (reads State in draw phase; zero allocs)
                    if (state == JarvisOrbState.LISTENING) {
                        val level = levelState.value
                        val ringRadius = coreRadius + (maxRadius - coreRadius) * (0.38f + 0.56f * level)
                        drawCircle(
                            color = accentColor.copy(alpha = 0.20f + 0.28f * level),
                            radius = ringRadius,
                            center = center,
                            style = listenStroke
                        )
                    }

                    // Clean rotating thin arc on THINKING
                    val angle = rotationState?.value
                    if (angle != null) {
                        drawCircle(
                            color = borderColor.copy(alpha = 0.45f),
                            radius = coreRadius + arcInset * 0.45f,
                            center = center,
                            style = outerStroke
                        )
                        drawArc(
                            color = accentColor,
                            startAngle = angle - 90f,
                            sweepAngle = 78f,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = arcStroke
                        )
                    }

                    // Subtle halo hairline on OVERLAY_ACTIVE (static, calm, distinct from THINKING)
                    if (state == JarvisOrbState.OVERLAY_ACTIVE) {
                        drawCircle(
                            color = accentColor.copy(alpha = 0.22f),
                            radius = maxRadius - outerStrokePx,
                            center = center,
                            style = listenStroke
                        )
                    }

                    // Matte-frosted core circle border
                    drawCircle(
                        color = borderColor,
                        radius = coreRadius,
                        center = center,
                        style = outerStroke
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize(0.78f)
                .clip(CircleShape)
                .background(fillColor)
                .then(clickModifier),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = UmbraixIcons.Spark,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size((size * 0.27f).coerceAtLeast(14.dp))
            )
        }
    }
}
