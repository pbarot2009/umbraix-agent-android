package com.umbraix.agent.overlay

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Single-pass AGSL glowing screen border (inspired by border-beam-android).
 * Runs inside a FLAG_NOT_TOUCHABLE WindowManager layer so all taps pass straight through.
 */
private const val EDGE_GLOW_AGSL = """
uniform float2 iResolution;
uniform float iTime;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / iResolution;
    float edgeDist = min(min(fragCoord.x, iResolution.x - fragCoord.x),
                         min(fragCoord.y, iResolution.y - fragCoord.y));

    float thickness = 26.0;
    float glow = exp(-edgeDist / (thickness * 0.42));
    float crispBorder = smoothstep(5.5, 0.0, edgeDist);

    float2 centered = uv - 0.5;
    float angle = atan(centered.y, centered.x);
    float wave = 0.5 + 0.5 * sin(angle * 2.0 + iTime * 1.9);
    float wave2 = 0.5 + 0.5 * cos(angle * 3.0 - iTime * 1.4);

    float3 cyan = float3(0.14, 0.78, 0.96);
    float3 indigo = float3(0.35, 0.42, 0.98);
    float3 violet = float3(0.68, 0.34, 0.98);

    float3 col = mix(mix(cyan, indigo, wave), violet, wave2 * 0.6);
    float alpha = clamp(glow * 0.42 + crispBorder * 0.65, 0.0, 0.85);

    return half4(half3(col * alpha), half(alpha));
}
"""

@Composable
fun EdgeGlowOverlay() {
    val infiniteTransition = rememberInfiniteTransition(label = "edgeGlow")
    val time by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 62.83185f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "edgeGlowTime"
    )

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = remember { RuntimeShader(EDGE_GLOW_AGSL) }
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.width > 0f && size.height > 0f) {
                shader.setFloatUniform("iResolution", size.width, size.height)
                shader.setFloatUniform("iTime", time)
                drawRect(brush = ShaderBrush(shader))
            }
        }
    } else {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color(0xAA38BDF8),
                        Color(0xAA4F46E5),
                        Color(0xAAA855F7),
                        Color(0xAA38BDF8)
                    )
                ),
                style = Stroke(width = 8.dp.toPx())
            )
        }
    }
}
