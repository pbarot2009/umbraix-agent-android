package com.umbraix.agent.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.umbraix.agent.ui.theme.LocalSemanticColors
import com.umbraix.agent.ui.theme.LocalUmbraixChrome

enum class StatusTone {
    NEUTRAL,
    PRIMARY,
    INFO,
    SUCCESS,
    WARNING,
    ERROR
}

@Composable
fun StatusBadge(
    label: String,
    tone: StatusTone = StatusTone.NEUTRAL,
    modifier: Modifier = Modifier,
    highContrast: Boolean = false
) {
    val chrome = LocalUmbraixChrome.current
    val semantic = LocalSemanticColors.current

    val baseTone = when (tone) {
        StatusTone.NEUTRAL -> chrome.textSecondary
        StatusTone.PRIMARY -> chrome.accent
        StatusTone.INFO -> semantic.info
        StatusTone.SUCCESS -> semantic.success
        StatusTone.WARNING -> semantic.warning
        StatusTone.ERROR -> chrome.errorText
    }

    val fillAlpha = when {
        tone == StatusTone.NEUTRAL && highContrast -> if (chrome.isDark) 0.22f else 0.14f
        tone == StatusTone.NEUTRAL -> if (chrome.isDark) 0.14f else 0.08f
        highContrast -> if (chrome.isDark) 0.22f else 0.18f
        else -> 0.14f
    }

    val borderAlpha = when {
        tone == StatusTone.NEUTRAL -> if (highContrast) 0.34f else 0.22f
        highContrast -> 0.48f
        else -> 0.30f
    }

    val textColor = when {
        tone == StatusTone.NEUTRAL -> if (highContrast) chrome.textPrimary else chrome.textSecondary
        tone == StatusTone.PRIMARY && chrome.isDark -> androidx.compose.ui.graphics.lerp(baseTone, androidx.compose.ui.graphics.Color.White, 0.32f)
        else -> baseTone
    }

    Surface(
        shape = CircleShape,
        color = baseTone.copy(alpha = fillAlpha),
        border = BorderStroke(0.75.dp, baseTone.copy(alpha = borderAlpha)),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (highContrast) FontWeight.SemiBold else FontWeight.Medium,
                letterSpacing = 0.1.sp
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}
