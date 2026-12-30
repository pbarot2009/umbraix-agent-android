package com.umbraix.agent.overlay

import android.database.ContentObserver
import android.graphics.RuntimeShader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.RoundedCorner
import android.view.View
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp

private const val EDGE_GLOW_AGSL = """
uniform float2 iResolution;
uniform float iDensity;
uniform float iTime;
uniform float3 iColorA;
uniform float3 iColorB;
uniform float3 iColorC;
uniform float iCornerRadius;
uniform float iIntensity;
uniform float iAudioLevel;

half4 main(float2 fragCoord) {
    float d = max(iDensity, 1.0);
    float2 halfSize = iResolution * 0.5;
    float radius = min(iCornerRadius, min(halfSize.x, halfSize.y));
    float2 p = abs(fragCoord - halfSize) - (halfSize - radius);
    float outerDist = length(max(p, 0.0)) + min(max(p.x, p.y), 0.0) - radius;
    float edgeDist = abs(outerDist);

    // Wide, feathered aura along the display perimeter scaled consistently in dp
    float spread = (22.0 + iAudioLevel * 18.0) * d;
    float softHalo = exp(-edgeDist / spread);
    float innerMist = exp(-edgeDist / (56.0 * d)) * 0.22;
    float crispRim = smoothstep(3.5 * d, 0.0, edgeDist);

    float2 uv = fragCoord / iResolution - 0.5;
    float angle = atan(uv.y, uv.x);
    float w1 = 0.5 + 0.5 * sin(angle * 2.0 + iTime * 0.9);
    float w2 = 0.5 + 0.5 * cos(angle * 3.0 - iTime * 0.7);

    float3 col = mix(iColorA, iColorB, w1);
    col = mix(col, iColorC, w2 * 0.55);

    float audioBoost = 1.0 + iAudioLevel * 0.45;
    float rawAlpha = (softHalo * 0.30 + innerMist + crispRim * 0.36) * iIntensity * audioBoost;
    float alpha = clamp(rawAlpha, 0.0, 0.72);

    return half4(half3(col * alpha), half(alpha));
}
"""

/**
 * Feathered edge glow driven by colorScheme.primary / tertiary / secondary
 * (or error), hugging WindowInsets.getRoundedCorner() on API 31+, audio-reactive during
 * Live voice, and honoring live reduced motion (ANIMATOR_DURATION_SCALE).
 * Screen-off lifecycle pausing is handled once by JarvisOverlayService.
 */
@Composable
fun EdgeGlowOverlay(
    isError: Boolean = false,
    isActive: Boolean = true,
    intensity: Float = 1.0f,
    audioLevel: Float = 0f
) {
    if (!isActive) return

    val safeIntensity = intensity.coerceIn(0.25f, 1.5f)
    val safeAudio = audioLevel.coerceIn(0f, 1f)
    val context = LocalContext.current
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme

    val readAnimatorScale = remember(context) {
        {
            runCatching {
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f
                )
            }.getOrDefault(1f)
        }
    }

    var animatorScale by remember(context) { mutableFloatStateOf(readAnimatorScale()) }
    DisposableEffect(context) {
        val resolver = context.contentResolver
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                animatorScale = readAnimatorScale()
            }
        }
        animatorScale = readAnimatorScale()
        runCatching { resolver.registerContentObserver(uri, false, observer) }
        onDispose {
            runCatching { resolver.unregisterContentObserver(observer) }
        }
    }
    val reducedMotion = animatorScale == 0f

    var cornerRadiusPx by remember(view) { mutableFloatStateOf(0f) }
    DisposableEffect(view) {
        fun updateCorners(v: View) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val insets = v.rootWindowInsets
                val tl = insets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
                val tr = insets?.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT)?.radius ?: 0
                val bl = insets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0
                val br = insets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0
                val nonZero = listOf(tl, tr, bl, br).filter { it > 0 }
                cornerRadiusPx = when {
                    nonZero.size == 4 -> nonZero.min().toFloat()
                    nonZero.isNotEmpty() -> nonZero.average().toFloat()
                    else -> 0f
                }
            } else {
                cornerRadiusPx = 0f
            }
        }
        updateCorners(view)
        val layoutListener = View.OnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            updateCorners(v)
        }
        val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = updateCorners(v)
            override fun onViewDetachedFromWindow(v: View) {}
        }
        view.addOnLayoutChangeListener(layoutListener)
        view.addOnAttachStateChangeListener(attachListener)
        onDispose {
            view.removeOnLayoutChangeListener(layoutListener)
            view.removeOnAttachStateChangeListener(attachListener)
        }
    }

    val colorA = if (isError) scheme.error else scheme.primary
    val colorB = if (isError) scheme.errorContainer else scheme.tertiary
    val colorC = if (isError) scheme.error else scheme.secondary

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !reducedMotion) {
        val infiniteTransition = rememberInfiniteTransition(label = "edgeGlow")
        val timeState = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 62.83185f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 14000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "edgeGlowTime"
        )
        val shader = remember { RuntimeShader(EDGE_GLOW_AGSL) }
        val shaderBrush = remember(shader) { ShaderBrush(shader) }
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.width > 0f && size.height > 0f) {
                shader.setFloatUniform("iResolution", size.width, size.height)
                shader.setFloatUniform("iDensity", density)
                shader.setFloatUniform("iTime", timeState.value)
                shader.setFloatUniform("iColorA", colorA.red, colorA.green, colorA.blue)
                shader.setFloatUniform("iColorB", colorB.red, colorB.green, colorB.blue)
                shader.setFloatUniform("iColorC", colorC.red, colorC.green, colorC.blue)
                shader.setFloatUniform("iCornerRadius", cornerRadiusPx)
                shader.setFloatUniform("iIntensity", safeIntensity)
                shader.setFloatUniform("iAudioLevel", safeAudio)
                drawRect(brush = shaderBrush)
            }
        }
    } else {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.width <= 0f || size.height <= 0f) return@Canvas
            val boost = 1f + safeAudio * 0.35f
            val maxAlpha = (0.34f * safeIntensity * boost).coerceIn(0f, 0.56f)
            val midAlpha = maxAlpha * 0.35f
            val depthPx = (36f + safeAudio * 18f).dp.toPx()
                .coerceAtMost(minOf(size.width, size.height) * 0.25f)

            // Top soft edge gradient feathered inward
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to colorA.copy(alpha = maxAlpha),
                        0.42f to colorB.copy(alpha = midAlpha),
                        1.0f to Color.Transparent
                    ),
                    startY = 0f,
                    endY = depthPx
                ),
                topLeft = Offset.Zero,
                size = Size(size.width, depthPx)
            )
            // Bottom soft edge gradient feathered inward
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Transparent,
                        0.58f to colorC.copy(alpha = midAlpha),
                        1.0f to colorB.copy(alpha = maxAlpha)
                    ),
                    startY = size.height - depthPx,
                    endY = size.height
                ),
                topLeft = Offset(0f, size.height - depthPx),
                size = Size(size.width, depthPx)
            )
            // Left soft edge gradient feathered inward
            drawRect(
                brush = Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0.0f to colorC.copy(alpha = maxAlpha),
                        0.42f to colorA.copy(alpha = midAlpha),
                        1.0f to Color.Transparent
                    ),
                    startX = 0f,
                    endX = depthPx
                ),
                topLeft = Offset.Zero,
                size = Size(depthPx, size.height)
            )
            // Right soft edge gradient feathered inward
            drawRect(
                brush = Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Transparent,
                        0.58f to colorB.copy(alpha = midAlpha),
                        1.0f to colorA.copy(alpha = maxAlpha)
                    ),
                    startX = size.width - depthPx,
                    endX = size.width
                ),
                topLeft = Offset(size.width - depthPx, 0f),
                size = Size(depthPx, size.height)
            )
        }
    }
}
