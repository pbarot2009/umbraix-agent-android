package com.umbraix.agent.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.umbraix.agent.ui.theme.LocalUmbraixChrome
import com.umbraix.agent.ui.theme.MonoNumericStyle

/**
 * Quiet uppercase section label used above [GroupedCard] blocks.
 */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    val chrome = LocalUmbraixChrome.current
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.7.sp
        ),
        color = chrome.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(horizontal = 4.dp, vertical = 4.dp)
    )
}

/**
 * Libadwaita-style grouped list container with 16dp rounding and 1dp hairline border.
 */
@Composable
fun GroupedCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val chrome = LocalUmbraixChrome.current
    val shape = RoundedCornerShape(16.dp)
    Surface(
        shape = shape,
        color = chrome.card,
        border = BorderStroke(1.dp, chrome.divider),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(content = content)
    }
}

/**
 * Hairline divider separating rows inside a [GroupedCard].
 */
@Composable
fun GroupedDivider(startInset: Dp = 16.dp) {
    val chrome = LocalUmbraixChrome.current
    HorizontalDivider(
        thickness = 0.8.dp,
        color = chrome.divider,
        modifier = Modifier.padding(start = startInset)
    )
}

/**
 * Clean single- or two-line row inside a [GroupedCard].
 */
@Composable
fun GroupedRow(
    title: String,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    leadingTint: Color? = null,
    trailing: (@Composable () -> Unit)? = null,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val chrome = LocalUmbraixChrome.current
    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            role = Role.Button,
            onClick = onClick
        )
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(clickModifier)
            .defaultMinSize(minHeight = 52.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = leadingTint ?: chrome.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(14.dp))
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = chrome.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = chrome.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
        if (showChevron) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = UmbraixIcons.ChevronRight,
                contentDescription = null,
                tint = chrome.textSecondary.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Full-row accessible switch item with [Role.Switch] semantics.
 */
@Composable
fun GroupedSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true
) {
    val chrome = LocalUmbraixChrome.current
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = ripple(),
                onValueChange = onCheckedChange
            )
            .alpha(if (enabled) 1f else 0.5f)
            .defaultMinSize(minHeight = 52.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = chrome.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(14.dp))
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = chrome.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = chrome.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = chrome.onAccent,
                checkedTrackColor = chrome.accent,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = if (chrome.isDark) Color(0xFFDADAE0) else Color(0xFFFFFFFF),
                uncheckedTrackColor = if (chrome.isDark) Color(0xFF3E3E46) else Color(0xFFD4D7DF),
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

/**
 * Slim 4dp minimal slider row with crisp 16dp thumb and tabular-numeral readout.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupedSliderRow(
    title: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    enabled: Boolean = true,
    contentDesc: String? = null
) {
    val chrome = LocalUmbraixChrome.current
    val interactionSource = remember { MutableInteractionSource() }
    val clampedValue = value.coerceIn(valueRange.start, valueRange.endInclusive)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = chrome.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = valueText,
                style = MonoNumericStyle,
                color = chrome.textSecondary,
                maxLines = 1
            )
        }
        Slider(
            value = clampedValue,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            enabled = enabled,
            interactionSource = interactionSource,
            colors = SliderDefaults.colors(
                thumbColor = if (chrome.isDark) Color(0xFFF4F4F6) else Color.White,
                activeTrackColor = chrome.accent,
                inactiveTrackColor = chrome.divider
            ),
            thumb = {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(if (chrome.isDark) Color(0xFFF4F4F6) else Color.White)
                        .border(
                            width = 1.5.dp,
                            color = if (enabled) chrome.accent else chrome.divider,
                            shape = CircleShape
                        )
                )
            },
            track = { sliderState ->
                val span = (sliderState.valueRange.endInclusive - sliderState.valueRange.start)
                val fraction = if (span > 0f) {
                    ((sliderState.value - sliderState.valueRange.start) / span).coerceIn(0f, 1f)
                } else {
                    0f
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                ) {
                    val trackHeight = size.height
                    val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                    drawRoundRect(
                        color = chrome.divider,
                        topLeft = Offset.Zero,
                        size = Size(size.width, trackHeight),
                        cornerRadius = corner
                    )
                    val activeWidth = (size.width * fraction).coerceAtLeast(0f)
                    if (activeWidth > 0f) {
                        drawRoundRect(
                            color = if (enabled) chrome.accent else chrome.textSecondary,
                            topLeft = Offset.Zero,
                            size = Size(activeWidth, trackHeight),
                            cornerRadius = corner
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 28.dp)
                .semantics {
                    if (!contentDesc.isNullOrBlank()) {
                        contentDescription = contentDesc
                    }
                }
        )
    }
}

/**
 * GNOME 50 / Libadwaita centered pill segmented view switcher.
 */
@Composable
fun SegmentedPillBar(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val chrome = LocalUmbraixChrome.current
    val trackColor = if (chrome.isDark) {
        if (chrome.isAmoled) Color(0xFF141418) else Color(0xFF161619)
    } else {
        Color(0xFFECEEF2)
    }
    val activePillColor = if (chrome.isDark) chrome.cardElevated else Color(0xFFFFFFFF)
    val activePillBorder = if (chrome.isDark) chrome.chromeBorder else chrome.divider

    Surface(
        shape = CircleShape,
        color = trackColor,
        border = BorderStroke(1.dp, chrome.divider),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .padding(3.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, label ->
                val isSelected = index == selectedIndex
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) activePillColor else Color.Transparent,
                    animationSpec = tween(durationMillis = 160),
                    label = "segmentBg"
                )
                val fgColor by animateColorAsState(
                    targetValue = if (isSelected) chrome.textPrimary else chrome.textSecondary,
                    animationSpec = tween(durationMillis = 160),
                    label = "segmentFg"
                )
                val borderStroke = if (isSelected) {
                    BorderStroke(0.75.dp, activePillBorder)
                } else {
                    null
                }
                Surface(
                    shape = CircleShape,
                    color = bgColor,
                    border = borderStroke,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Tab,
                            onClick = { onSelect(index) }
                        )
                        .semantics { selected = isSelected }
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = fgColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

/**
 * Quiet minimal checkmark indicator for selected rows and completed items.
 */
@Composable
fun QuietCheck(
    checked: Boolean,
    tint: Color = LocalUmbraixChrome.current.success,
    modifier: Modifier = Modifier
) {
    if (checked) {
        Icon(
            imageVector = UmbraixIcons.Check,
            contentDescription = "Selected",
            tint = tint,
            modifier = modifier.size(18.dp)
        )
    } else {
        Spacer(modifier = modifier.size(18.dp))
    }
}

/**
 * Subtle solid status indicator dot with zero glow or pulse burn.
 */
@Composable
fun QuietStatusDot(
    color: Color,
    size: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
    )
}

/**
 * Restrained translucent frosted chrome container with hairline border.
 * Safe across API 29–37 without relying on fragile view blur hacks.
 */
@Composable
fun FrostedChromeSurface(
    shape: Shape = CircleShape,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val chrome = LocalUmbraixChrome.current
    val fillColor = if (chrome.blurSupported) {
        chrome.chromeFill.copy(alpha = if (chrome.isDark) 0.78f else 0.84f)
    } else {
        chrome.chromeFill.copy(alpha = if (chrome.isDark) 0.94f else 0.96f)
    }
    Surface(
        shape = shape,
        color = fillColor,
        border = BorderStroke(1.dp, chrome.chromeBorder),
        modifier = modifier,
        content = content
    )
}

/**
 * Subtle 1dp frosted hairline border modifier harmonized with [LocalUmbraixChrome].
 */
fun Modifier.subtleFrostedBorder(
    shape: Shape = RoundedCornerShape(16.dp)
): Modifier = composed {
    val chrome = LocalUmbraixChrome.current
    this.border(width = 1.dp, color = chrome.chromeBorder, shape = shape)
}
