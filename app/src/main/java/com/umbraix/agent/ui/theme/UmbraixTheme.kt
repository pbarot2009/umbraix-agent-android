package com.umbraix.agent.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.umbraix.agent.data.ThemeMode

/**
 * Crisp high-craft M3 Expressive palettes inspired by RikkaHub MinimalTheme + Seal AMOLED.
 * Neutral surface hierarchy with subtle hairline borders and vibrant sapphire-indigo accent.
 */
private val UmbraixLightColors = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE7F0FE),
    onPrimaryContainer = Color(0xFF1B4ACB),
    secondary = Color(0xFF4F5665),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEEF1F6),
    onSecondaryContainer = Color(0xFF2B313E),
    tertiary = Color(0xFF7C3AED),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF3EBFF),
    onTertiaryContainer = Color(0xFF5B21B6),
    error = Color(0xFFD93A32),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDE7E5),
    onErrorContainer = Color(0xFFA31710),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF14161B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14161B),
    surfaceVariant = Color(0xFFF1F3F6),
    onSurfaceVariant = Color(0xFF5D636F),
    outline = Color(0xFFC5C9D1),
    outlineVariant = Color(0xFFE6E8EE),
    inverseSurface = Color(0xFF23262D),
    inverseOnSurface = Color(0xFFF3F4F6),
    inversePrimary = Color(0xFF9DBBFF),
    surfaceDim = Color(0xFFECEEF2),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF9FAFC),
    surfaceContainer = Color(0xFFF4F6F9),
    surfaceContainerHigh = Color(0xFFECEFF4),
    surfaceContainerHighest = Color(0xFFE4E8EF)
)

private val UmbraixDarkColors = darkColorScheme(
    primary = Color(0xFF8CB0FF),
    onPrimary = Color(0xFF072863),
    primaryContainer = Color(0xFF1A3A7A),
    onPrimaryContainer = Color(0xFFDCE7FF),
    secondary = Color(0xFFC0C6D4),
    onSecondary = Color(0xFF252A34),
    secondaryContainer = Color(0xFF2C313C),
    onSecondaryContainer = Color(0xFFE2E6F0),
    tertiary = Color(0xFFC4B5FD),
    onTertiary = Color(0xFF33146E),
    tertiaryContainer = Color(0xFF45248A),
    onTertiaryContainer = Color(0xFFEDE9FE),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0E1014),
    onBackground = Color(0xFFE9ECF2),
    surface = Color(0xFF0E1014),
    onSurface = Color(0xFFE9ECF2),
    surfaceVariant = Color(0xFF252830),
    onSurfaceVariant = Color(0xFF9BA1AE),
    outline = Color(0xFF4A4F5B),
    outlineVariant = Color(0xFF282C35),
    inverseSurface = Color(0xFFE9ECF2),
    inverseOnSurface = Color(0xFF1C1F26),
    inversePrimary = Color(0xFF2563EB),
    surfaceDim = Color(0xFF0E1014),
    surfaceBright = Color(0xFF2B2E36),
    surfaceContainerLowest = Color(0xFF090A0D),
    surfaceContainerLow = Color(0xFF14171D),
    surfaceContainer = Color(0xFF1A1D24),
    surfaceContainerHigh = Color(0xFF222630),
    surfaceContainerHighest = Color(0xFF2B303C)
)

private val UmbraixTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UmbraixTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    useDynamicColor: Boolean = false,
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
    val baseScheme = when {
        useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> UmbraixDarkColors
        else -> UmbraixLightColors
    }

    // Seal-inspired Pure AMOLED surface override
    val colorScheme = if (isAmoled) {
        baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceDim = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0C0D10),
            surfaceContainer = Color(0xFF121419),
            surfaceContainerHigh = Color(0xFF1A1D24),
            surfaceContainerHighest = Color(0xFF232731),
            outlineVariant = Color(0xFF23262E)
        )
    } else {
        baseScheme
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        typography = UmbraixTypography,
        content = content
    )
}
