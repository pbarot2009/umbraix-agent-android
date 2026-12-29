package com.umbraix.agent.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class JarvisOrbState {
    IDLE,
    LISTENING,
    THINKING,
    OVERLAY_ACTIVE
}

/**
 * Theme-aware AGSL GPU shader for the Umbraix Jarvis Orb:
 * - Light mode: luminous white-pearl specular center + crisp vibrant sky-blue, royal indigo & violet liquid glass rim.
 * - Dark / AMOLED mode: radiant plasma bloom with sapphire, electric cyan & orchid glow.
 */
private const val JARVIS_ORB_AGSL = """
uniform float2 iResolution;
uniform float iTime;
uniform float iEnergy;
uniform float iIsLight;
uniform float3 iColorA;
uniform float3 iColorB;
uniform float3 iColorC;

half4 main(float2 fragCoord) {
    float2 uv = (fragCoord - 0.5 * iResolution) / min(iResolution.x, iResolution.y);
    float dist = length(uv);
    float angle = atan(uv.y, uv.x);

    // Subtle organic liquid wobble
    float wave1 = sin(angle * 3.0 + iTime * (1.8 + iEnergy * 2.2)) * (0.022 + 0.018 * iEnergy);
    float wave2 = cos(angle * 5.0 - iTime * (1.3 + iEnergy * 1.9)) * (0.014 + 0.012 * iEnergy);
    float radius = 0.34 + 0.028 * iEnergy + wave1 + wave2;

    // Rotating iridescent gradient
    float t1 = 0.5 + 0.5 * sin(angle + iTime * 1.15);
    float t2 = 0.5 + 0.5 * cos(angle * 2.0 - iTime * 0.9);
    float3 rimColor = mix(mix(iColorA, iColorB, t1), iColorC, t2 * 0.65);

    // Smooth core mask + soft ambient halo
    float coreMask = smoothstep(radius + 0.025, radius - 0.035, dist);
    float halo = exp(-max(dist - radius * 0.72, 0.0) * (5.2 - iEnergy * 1.2));

    // Specular inner sheen so Light Mode stays crystal-clear & luminous (never muddy)
    float innerGlow = smoothstep(radius, 0.0, dist);
    float highlight = smoothstep(0.28, 0.0, length(uv - float2(-0.09, -0.10)));

    float3 lightCore = mix(rimColor, float3(0.98, 0.99, 1.0), 0.38 * innerGlow + 0.45 * highlight);
    float3 darkCore = mix(rimColor, float3(0.92, 0.96, 1.0), 0.25 * innerGlow + 0.40 * highlight);

    float3 finalRgb = mix(darkCore, lightCore, iIsLight);
    float haloAlpha = mix(0.46, 0.24, iIsLight) * halo;
    float alpha = clamp(coreMask * 0.95 + haloAlpha, 0.0, 1.0);

    return half4(half3(finalRgb * alpha), half(alpha));
}
"""

@Composable
fun JarvisCoreOrb(
    state: JarvisOrbState,
    size: Dp = 112.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isLight = MaterialTheme.colorScheme.surface.luminance() > 0.5f

    val targetEnergy = when (state) {
        JarvisOrbState.IDLE -> 0.15f
        JarvisOrbState.LISTENING -> 0.92f
        JarvisOrbState.THINKING -> 0.68f
        JarvisOrbState.OVERLAY_ACTIVE -> 0.55f
    }
    val energy by animateFloatAsState(
        targetValue = targetEnergy,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 260f),
        label = "orbEnergy"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "jarvisOrbTime")
    val time by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 62.83185f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbTime"
    )

    // Vibrant curated luminous colors so both Light and Dark/AMOLED look jewel-like
    val (colorA, colorB, colorC) = when (state) {
        JarvisOrbState.OVERLAY_ACTIVE -> Triple(
            Color(0xFF06B6D4), // Cyan
            Color(0xFF2563EB), // Sapphire
            Color(0xFF10B981)  // Emerald
        )
        JarvisOrbState.LISTENING -> Triple(
            Color(0xFF3B82F6), // Bright Blue
            Color(0xFF8B5CF6), // Violet
            Color(0xFFEC4899)  // Rose accent
        )
        else -> Triple(
            Color(0xFF38BDF8), // Luminous Sky
            Color(0xFF4F46E5), // Royal Indigo
            Color(0xFFA855F7)  // Vibrant Orchid
        )
    }

    val clickableModifier = if (onClick != null) {
        modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick
        )
    } else {
        modifier
    }

    Box(
        modifier = clickableModifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val shader = remember { RuntimeShader(JARVIS_ORB_AGSL) }
            Canvas(modifier = Modifier.size(size)) {
                if (this.size.width > 0f && this.size.height > 0f) {
                    shader.setFloatUniform("iResolution", this.size.width, this.size.height)
                    shader.setFloatUniform("iTime", time)
                    shader.setFloatUniform("iEnergy", energy)
                    shader.setFloatUniform("iIsLight", if (isLight) 1f else 0f)
                    shader.setFloatUniform("iColorA", colorA.red, colorA.green, colorA.blue)
                    shader.setFloatUniform("iColorB", colorB.red, colorB.green, colorB.blue)
                    shader.setFloatUniform("iColorC", colorC.red, colorC.green, colorC.blue)
                    drawRect(brush = ShaderBrush(shader))
                }
            }
        } else {
            Canvas(modifier = Modifier.size(size)) {
                val radius = this.size.minDimension * (0.36f + energy * 0.04f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.85f),
                            colorA.copy(alpha = 0.85f),
                            colorB.copy(alpha = 0.55f),
                            Color.Transparent
                        ),
                        radius = radius * 1.45f
                    ),
                    radius = radius * 1.45f
                )
            }
        }

        Icon(
            imageVector = UmbraixIcons.Spark,
            contentDescription = "Umbraix Jarvis Core",
            tint = Color.White,
            modifier = Modifier.size(size * 0.27f)
        )
    }
}
