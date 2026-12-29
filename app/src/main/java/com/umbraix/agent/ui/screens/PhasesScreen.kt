package com.umbraix.agent.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.umbraix.agent.data.ThemeMode
import com.umbraix.agent.overlay.HyperOsHelper
import com.umbraix.agent.ui.UmbraixUiState
import com.umbraix.agent.ui.components.JarvisCoreOrb
import com.umbraix.agent.ui.components.JarvisOrbState
import com.umbraix.agent.ui.components.UmbraixIcons

private data class RoadmapPhase(
    val number: Int,
    val title: String,
    val summary: String,
    val status: String
)

private val UMBRAIX_PHASES = listOf(
    RoadmapPhase(1, "Core Foundation & BYOK Studio", "Android 17 + M3E shell, encrypted key vault, live model fetcher", "Done"),
    RoadmapPhase(2, "AGSL Orb & R8 Compression", "GPU shader orb, Gemini-style drawer & composer, 3.4 MB release APK", "Done"),
    RoadmapPhase(3, "M3E UI Overhaul & Jarvis Overlay", "RikkaHub/Seal/PixelPlayer UI polish, Markdown, Floating Orb + Edge Glow + HyperOS FGS", "Active"),
    RoadmapPhase(4, "Accessibility Action Engine", "UI tree inspection, taps, typing & scrolling across apps", "Next"),
    RoadmapPhase(5, "Live Vision & FLAG_SECURE", "MediaProjection 1 FPS vision + banking/password privacy guard", "Planned"),
    RoadmapPhase(6, "Real-Time Gemini Live WebRTC", "Bi-directional voice + screen streaming with low latency", "Planned"),
    RoadmapPhase(7, "Autonomous Non-Blocking Loop", "Multi-step planning, self-correction & live progress pill", "Planned"),
    RoadmapPhase(8, "Safety Gates & SQLite Memory", "Confirmations for payments/sends + encrypted local memory", "Planned"),
    RoadmapPhase(9, "HyperOS Wizard & Shizuku", "Restricted Settings helper + optional Shizuku ADB fallback", "Planned"),
    RoadmapPhase(10, "Release v1.0 Hardening", "Full R8 optimization, crash guards & final signed v1.0 APK", "Planned")
)

@Composable
fun PhasesScreen(
    uiState: UmbraixUiState,
    onToggleOverlay: () -> Unit,
    onSetEdgeGlow: (Boolean) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val readiness = uiState.overlayReadiness

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Phase 3 Floating Jarvis Overlay Hero Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    1.dp,
                    if (uiState.overlayRunning) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        JarvisCoreOrb(
                            state = if (uiState.overlayRunning) JarvisOrbState.OVERLAY_ACTIVE else JarvisOrbState.IDLE,
                            size = 64.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Floating Jarvis Overlay",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = if (uiState.overlayRunning) {
                                        Color(0xFF10B981).copy(alpha = 0.16f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    }
                                ) {
                                    Text(
                                        text = if (uiState.overlayRunning) "ACTIVE" else "OFF",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (uiState.overlayRunning) {
                                            Color(0xFF059669)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Draggable orb + Stop/Takeover pill + touch-passthrough AGSL screen edge glow.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AGSL Glowing Screen Border",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "Full-screen iridescent edge (100% touch passthrough)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.edgeGlowEnabled,
                            onCheckedChange = onSetEdgeGlow
                        )
                    }

                    Button(
                        onClick = onToggleOverlay,
                        shape = RoundedCornerShape(16.dp),
                        colors = if (uiState.overlayRunning) {
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            )
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            text = if (uiState.overlayRunning) {
                                "Stop Floating Jarvis Overlay"
                            } else if (readiness.canDrawOverlays) {
                                "Launch Floating Jarvis Overlay"
                            } else {
                                "Grant Overlay Permission & Launch"
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // 2. Redmi 13 5G / Android 16 HyperOS Readiness Checklist (Seal / Downtify grouped card)
        item {
            Text(
                text = if (readiness.isXiaomiDevice) "Xiaomi HyperOS Readiness" else "Android 16 Overlay Readiness",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    ChecklistRow(
                        title = "Display over other apps",
                        subtitle = if (readiness.canDrawOverlays) "Granted — overlay can float globally" else "Required for Jarvis Orb & Edge Glow",
                        granted = readiness.canDrawOverlays,
                        actionLabel = "Allow",
                        onAction = { HyperOsHelper.openOverlayPermissionSettings(context) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    ChecklistRow(
                        title = "Foreground Notification",
                        subtitle = if (readiness.notificationsGranted) "Granted — quick Stop button active" else "Needed on Android 13–16 for FGS",
                        granted = readiness.notificationsGranted,
                        actionLabel = "Grant",
                        onAction = onRequestNotificationPermission
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    ChecklistRow(
                        title = "Battery Saver → No restrictions",
                        subtitle = if (readiness.ignoringBatteryOptimizations) "Unrestricted background execution" else "Prevents HyperOS from killing Jarvis",
                        granted = readiness.ignoringBatteryOptimizations,
                        actionLabel = "Open",
                        onAction = { HyperOsHelper.openBatterySettings(context) }
                    )
                    if (readiness.isXiaomiDevice) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        ChecklistRow(
                            title = "HyperOS Autostart & Pop-up",
                            subtitle = "Enable Autostart & 'Display pop-up windows in background'",
                            granted = false,
                            actionLabel = "Settings",
                            onAction = { HyperOsHelper.openXiaomiAutostartSettings(context) }
                        )
                    }
                }
            }
        }

        // 3. Appearance & Theme Card (RikkaHub / Seal inspired)
        item {
            Text(
                text = "Appearance & M3 Expressive Theme",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = uiState.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Wallpaper Dynamic Color (Material You)",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "Off uses crisp Umbraix sapphire neutral palette",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.useDynamicColor,
                            onCheckedChange = onSetDynamicColor
                        )
                    }
                }
            }
        }

        // 4. 10-Phase Roadmap (Segmented rounded cards)
        item {
            Text(
                text = "10-Phase Roadmap",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
            )
        }

        itemsIndexed(UMBRAIX_PHASES, key = { _, item -> item.number }) { index, phase ->
            val topRadius = if (index == 0) 22.dp else 8.dp
            val bottomRadius = if (index == UMBRAIX_PHASES.lastIndex) 22.dp else 8.dp
            val isDoneOrActive = phase.status == "Done" || phase.status == "Active"
            Surface(
                shape = RoundedCornerShape(
                    topStart = topRadius,
                    topEnd = topRadius,
                    bottomStart = bottomRadius,
                    bottomEnd = bottomRadius
                ),
                color = if (phase.status == "Active") {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(
                    1.dp,
                    if (phase.status == "Active") {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isDoneOrActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = phase.number.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isDoneOrActive) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = phase.title,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = phase.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = when (phase.status) {
                            "Done" -> Color(0xFF10B981).copy(alpha = 0.16f)
                            "Active" -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                            else -> MaterialTheme.colorScheme.surfaceContainerHighest
                        }
                    ) {
                        Text(
                            text = phase.status,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = when (phase.status) {
                                "Done" -> Color(0xFF059669)
                                "Active" -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChecklistRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = if (granted) UmbraixIcons.Bolt else UmbraixIcons.Flag,
            contentDescription = null,
            tint = if (granted) Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (granted) {
            Surface(
                shape = CircleShape,
                color = Color(0xFF10B981).copy(alpha = 0.16f)
            ) {
                Text(
                    text = "Ready",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF059669),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        } else {
            FilledTonalButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
