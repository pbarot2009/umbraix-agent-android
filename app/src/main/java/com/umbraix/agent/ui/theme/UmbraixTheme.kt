package com.umbraix.agent.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.PowerManager
import android.view.WindowManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.umbraix.agent.R
import com.umbraix.agent.data.ThemeMode

/**
 * GNOME 50 / Libadwaita chrome & surface tokens for clean grouped layouts and
 * restrained frosted floating bars across Light, Adwaita Dark, and OLED AMOLED.
 */
@Immutable
data class UmbraixChromeTokens(
    val isDark: Boolean,
    val isAmoled: Boolean,
    val canvas: Color,
    val chatCanvas: Color,
    val card: Color,
    val cardElevated: Color,
    val divider: Color,
    val chromeFill: Color,
    val chromeBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val success: Color,
    val warning: Color,
    val errorSoftBg: Color,
    val errorBorder: Color,
    val errorText: Color,
    val blurSupported: Boolean
)

private val DarkChromeTokens = UmbraixChromeTokens(
    isDark = true,
    isAmoled = false,
    canvas = Color(0xFF1C1C1F),
    chatCanvas = Color(0xFF1C1C1F),
    card = Color(0xFF26262A),
    cardElevated = Color(0xFF2F2F34),
    divider = Color(0xFF38383E),
    chromeFill = Color(0xD92F2F34),
    chromeBorder = Color(0xFF42424A),
    textPrimary = Color(0xFFF4F4F6),
    textSecondary = Color(0xFF9A9AA3),
    accent = Color(0xFF3584E4),
    onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF57C48B),
    warning = Color(0xFFE5A50A),
    errorSoftBg = Color(0xFF3A1F21),
    errorBorder = Color(0xFF6E2C30),
    errorText = Color(0xFFFF8F95),
    blurSupported = false
)

private val AmoledChromeTokens = DarkChromeTokens.copy(
    isAmoled = true,
    canvas = Color(0xFF000000),
    chatCanvas = Color(0xFF000000),
    card = Color(0xFF111114),
    cardElevated = Color(0xFF18181C),
    divider = Color(0xFF232329),
    chromeFill = Color(0xE018181C),
    chromeBorder = Color(0xFF2C2C34)
)

private val LightChromeTokens = UmbraixChromeTokens(
    isDark = false,
    isAmoled = false,
    canvas = Color(0xFFF6F7F9),
    chatCanvas = Color(0xFFFFFFFF),
    card = Color(0xFFFFFFFF),
    cardElevated = Color(0xFFF1F2F5),
    divider = Color(0xFFE4E6EB),
    chromeFill = Color(0xE6FFFFFF),
    chromeBorder = Color(0xFFDDE0E6),
    textPrimary = Color(0xFF141518),
    textSecondary = Color(0xFF646973),
    accent = Color(0xFF2D6EC4),
    onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF1F7A4C),
    warning = Color(0xFFB45309),
    errorSoftBg = Color(0xFFFDECEC),
    errorBorder = Color(0xFFF5C2C2),
    errorText = Color(0xFFC62828),
    blurSupported = false
)

val LocalUmbraixChrome = staticCompositionLocalOf { DarkChromeTokens }

@Immutable
data class SemanticColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color
)

private val LightSemanticColors = SemanticColors(
    success = Color(0xFF1F7A4C),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFDDF3E7),
    onSuccessContainer = Color(0xFF134E30),
    warning = Color(0xFFB45309),
    onWarning = Color(0xFFFFFFFF),
    warningContainer = Color(0xFFFEF0D6),
    onWarningContainer = Color(0xFF6E3204),
    // Teal-slate INFO intentionally decoupled from Adwaita Blue PRIMARY
    info = Color(0xFF0E7490),
    onInfo = Color(0xFFFFFFFF),
    infoContainer = Color(0xFFD8EFF5),
    onInfoContainer = Color(0xFF0A4758)
)

private val DarkSemanticColors = SemanticColors(
    success = Color(0xFF57C48B),
    onSuccess = Color(0xFF092D1A),
    successContainer = Color(0xFF183628),
    onSuccessContainer = Color(0xFF93E0B6),
    warning = Color(0xFFE5A50A),
    onWarning = Color(0xFF362400),
    warningContainer = Color(0xFF382C12),
    onWarningContainer = Color(0xFFF6CB62),
    // Teal-slate INFO intentionally decoupled from Adwaita Blue PRIMARY
    info = Color(0xFF56B6C2),
    onInfo = Color(0xFF082C31),
    infoContainer = Color(0xFF16353B),
    onInfoContainer = Color(0xFFA2DFE7)
)

val LocalSemanticColors = staticCompositionLocalOf { DarkSemanticColors }

/**
 * Deduplicated multi-weight variable FontFamily descriptors using restrained rounding
 * (ROND 35–45) for a sharper, architectural GNOME 50 / Libadwaita typographic voice.
 */
@OptIn(ExperimentalTextApi::class)
private fun googleSansFlexFamily(
    opsz: TextUnit,
    round: Float
): FontFamily {
    val weights = listOf(
        FontWeight.Normal,
        FontWeight.Medium,
        FontWeight.SemiBold,
        FontWeight.Bold
    )
    return FontFamily(
        weights.map { w ->
            Font(
                resId = R.font.google_sans_flex,
                weight = w,
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(w.weight),
                    FontVariation.opticalSizing(opsz),
                    FontVariation.Setting("ROND", round)
                )
            )
        }
    )
}

@OptIn(ExperimentalTextApi::class)
val GoogleSansCodeFamily: FontFamily = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { w ->
        Font(
            resId = R.font.google_sans_code,
            weight = w,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(w.weight)
            )
        )
    }
)

private val FlexDisplay = googleSansFlexFamily(opsz = 36.sp, round = 45f)
private val FlexTitle = googleSansFlexFamily(opsz = 20.sp, round = 40f)
private val FlexBody = googleSansFlexFamily(opsz = 15.sp, round = 35f)
private val FlexLabel = googleSansFlexFamily(opsz = 12.sp, round = 38f)

val CodeBlockStyle: TextStyle = TextStyle(
    fontFamily = GoogleSansCodeFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 13.sp,
    lineHeight = 19.5.sp,
    letterSpacing = 0.sp
)

val CodeInlineStyle: TextStyle = TextStyle(
    fontFamily = GoogleSansCodeFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 13.5.sp,
    lineHeight = 18.sp,
    letterSpacing = 0.sp
)

val MonoNumericStyle: TextStyle = TextStyle(
    fontFamily = GoogleSansCodeFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 12.5.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.sp,
    fontFeatureSettings = "tnum"
)

private val UmbraixLightColors = lightColorScheme(
    primary = Color(0xFF2D6EC4),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE8FA),
    onPrimaryContainer = Color(0xFF143C75),
    secondary = Color(0xFF4F5663),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEBEDF2),
    onSecondaryContainer = Color(0xFF1C1F24),
    tertiary = Color(0xFF0E7490),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD8EFF5),
    onTertiaryContainer = Color(0xFF0A4758),
    error = Color(0xFFC62828),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDECEC),
    onErrorContainer = Color(0xFF8C1D1D),
    background = Color(0xFFF6F7F9),
    onBackground = Color(0xFF141518),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF141518),
    surfaceVariant = Color(0xFFECEDF1),
    onSurfaceVariant = Color(0xFF646973),
    outline = Color(0xFFBEC3CD),
    outlineVariant = Color(0xFFE4E6EB),
    inverseSurface = Color(0xFF26262A),
    inverseOnSurface = Color(0xFFF4F4F6),
    inversePrimary = Color(0xFF78AEF2),
    surfaceDim = Color(0xFFECEDF1),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF1F2F5),
    surfaceContainerHigh = Color(0xFFEBEDF1),
    surfaceContainerHighest = Color(0xFFE2E5EB)
)

private val UmbraixDarkColors = darkColorScheme(
    primary = Color(0xFF3584E4),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF1E3A5F),
    onPrimaryContainer = Color(0xFFC9E0FC),
    secondary = Color(0xFFB5B5BF),
    onSecondary = Color(0xFF1C1C1F),
    secondaryContainer = Color(0xFF2F2F34),
    onSecondaryContainer = Color(0xFFE5E5EB),
    tertiary = Color(0xFF56B6C2),
    onTertiary = Color(0xFF082C31),
    tertiaryContainer = Color(0xFF16353B),
    onTertiaryContainer = Color(0xFFA2DFE7),
    error = Color(0xFFE01B24),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFF3A1F21),
    onErrorContainer = Color(0xFFFF8F95),
    background = Color(0xFF1C1C1F),
    onBackground = Color(0xFFF4F4F6),
    surface = Color(0xFF1C1C1F),
    onSurface = Color(0xFFF4F4F6),
    surfaceVariant = Color(0xFF2F2F34),
    onSurfaceVariant = Color(0xFF9A9AA3),
    outline = Color(0xFF52525C),
    outlineVariant = Color(0xFF38383E),
    inverseSurface = Color(0xFFF4F4F6),
    inverseOnSurface = Color(0xFF1C1C1F),
    inversePrimary = Color(0xFF2D6EC4),
    surfaceDim = Color(0xFF161618),
    surfaceBright = Color(0xFF38383E),
    surfaceContainerLowest = Color(0xFF161618),
    surfaceContainerLow = Color(0xFF26262A),
    surfaceContainer = Color(0xFF2A2A2F),
    surfaceContainerHigh = Color(0xFF2F2F34),
    surfaceContainerHighest = Color(0xFF38383E)
)

/**
 * Full 30-style Material 3 Expressive type scale (15 baseline + 15 emphasized)
 * tuned with tighter tracking for crisp GNOME 50 / Libadwaita readability.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val UmbraixTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FlexDisplay,
        fontWeight = FontWeight.Normal,
        fontSize = 52.sp,
        lineHeight = 58.sp,
        letterSpacing = (-0.5).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FlexDisplay,
        fontWeight = FontWeight.Normal,
        fontSize = 42.sp,
        lineHeight = 48.sp,
        letterSpacing = (-0.25).sp
    ),
    displaySmall = TextStyle(
        fontFamily = FlexDisplay,
        fontWeight = FontWeight.Normal,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.2).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FlexDisplay,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.2).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FlexDisplay,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.15).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FlexTitle,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.1).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FlexTitle,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.1).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FlexTitle,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FlexTitle,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FlexBody,
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        lineHeight = 23.sp,
        letterSpacing = 0.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FlexBody,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FlexBody,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FlexLabel,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.05.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FlexLabel,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FlexLabel,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.1.sp
    ),
    // Explicit 15 Emphasized slots
    displayLargeEmphasized = TextStyle(
        fontFamily = FlexDisplay,
        fontWeight = FontWeight.Medium,
        fontSize = 52.sp,
        lineHeight = 58.sp,
        letterSpacing = (-0.5).sp
    ),
    displayMediumEmphasized = TextStyle(
        fontFamily = FlexDisplay,
        fontWeight = FontWeight.Medium,
        fontSize = 42.sp,
        lineHeight = 48.sp,
        letterSpacing = (-0.25).sp
    ),
    displaySmallEmphasized = TextStyle(
        fontFamily = FlexDisplay,
        fontWeight = FontWeight.Medium,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.2).sp
    ),
    headlineLargeEmphasized = TextStyle(
        fontFamily = FlexDisplay,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.2).sp
    ),
    headlineMediumEmphasized = TextStyle(
        fontFamily = FlexDisplay,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.15).sp
    ),
    headlineSmallEmphasized = TextStyle(
        fontFamily = FlexTitle,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.1).sp
    ),
    titleLargeEmphasized = TextStyle(
        fontFamily = FlexTitle,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.1).sp
    ),
    titleMediumEmphasized = TextStyle(
        fontFamily = FlexTitle,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    titleSmallEmphasized = TextStyle(
        fontFamily = FlexTitle,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    bodyLargeEmphasized = TextStyle(
        fontFamily = FlexBody,
        fontWeight = FontWeight.Medium,
        fontSize = 15.5.sp,
        lineHeight = 23.sp,
        letterSpacing = 0.sp
    ),
    bodyMediumEmphasized = TextStyle(
        fontFamily = FlexBody,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    bodySmallEmphasized = TextStyle(
        fontFamily = FlexBody,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp
    ),
    labelLargeEmphasized = TextStyle(
        fontFamily = FlexLabel,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.05.sp
    ),
    labelMediumEmphasized = TextStyle(
        fontFamily = FlexLabel,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp
    ),
    labelSmallEmphasized = TextStyle(
        fontFamily = FlexLabel,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.1.sp
    )
)

/**
 * Explicit 8-token Material 3 Expressive Shapes scale (avoids Shapes.copy() bug in 1.5.0).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val UmbraixShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    largeIncreased = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
    extraLargeIncreased = RoundedCornerShape(28.dp),
    extraExtraLarge = RoundedCornerShape(48.dp)
)

fun ColorScheme.toAmoled(): ColorScheme = copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceDim = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF111114),
    surfaceContainer = Color(0xFF151519),
    surfaceContainerHigh = Color(0xFF18181C),
    surfaceContainerHighest = Color(0xFF232329),
    outlineVariant = Color(0xFF232329)
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun isFrostedBlurSupported(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    return runCatching {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (powerManager?.isPowerSaveMode == true) return false
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        windowManager?.isCrossWindowBlurEnabled ?: false
    }.getOrDefault(false)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UmbraixTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    useDynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val isAmoled = themeMode == ThemeMode.AMOLED

    val context = LocalContext.current
    val baseScheme = remember(isDark, useDynamicColor, context) {
        when {
            useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            isDark -> UmbraixDarkColors
            else -> UmbraixLightColors
        }
    }

    val colorScheme = remember(baseScheme, isAmoled) {
        if (isAmoled) baseScheme.toAmoled() else baseScheme
    }

    // INFO remains teal-slate and decoupled from PRIMARY even when dynamic color is enabled
    val semanticColors = if (isDark) DarkSemanticColors else LightSemanticColors

    val blurSupported = remember(context) { isFrostedBlurSupported(context) }
    val chromeTokens = remember(isDark, isAmoled, useDynamicColor, colorScheme, blurSupported) {
        val base = when {
            isAmoled -> AmoledChromeTokens
            isDark -> DarkChromeTokens
            else -> LightChromeTokens
        }
        val dynamicActive = useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        base.copy(
            accent = if (dynamicActive) colorScheme.primary else base.accent,
            onAccent = if (dynamicActive) colorScheme.onPrimary else base.onAccent,
            blurSupported = blurSupported
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(isDark, view) {
            val activity = view.context.findActivity()
            if (activity != null) {
                val window = activity.window
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
            }
            onDispose { }
        }
    }

    CompositionLocalProvider(
        LocalSemanticColors provides semanticColors,
        LocalUmbraixChrome provides chromeTokens
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            shapes = UmbraixShapes,
            typography = UmbraixTypography,
            content = content
        )
    }
}
