package com.umbraix.agent.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Unified 24dp GNOME-inspired / Material Symbols Rounded vector icons with crisp 1.8f stroke weight.
 * Zero bloated icon font bundles — keeps release APK lean.
 */
object UmbraixIcons {

    private const val STROKE_WIDTH = 1.8f

    // -------------------------------------------------------------------------
    // Core existing icons (preserved names, fixed geometry)
    // -------------------------------------------------------------------------

    val Spark: ImageVector by lazy {
        icon("Spark") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2.5f)
                curveTo(12.65f, 7.35f, 16.65f, 11.35f, 21.5f, 12f)
                curveTo(16.65f, 12.65f, 12.65f, 16.65f, 12f, 21.5f)
                curveTo(11.35f, 16.65f, 7.35f, 12.65f, 2.5f, 12f)
                curveTo(7.35f, 11.35f, 11.35f, 7.35f, 12f, 2.5f)
                close()
            }
        }
    }

    val Dashboard: ImageVector by lazy {
        icon("Dashboard") {
            strokePath {
                roundedRect(3.5f, 3.5f, 10.2f, 10.2f, 2f)
                roundedRect(13.8f, 3.5f, 20.5f, 10.2f, 2f)
                roundedRect(3.5f, 13.8f, 10.2f, 20.5f, 2f)
                roundedRect(13.8f, 13.8f, 20.5f, 20.5f, 2f)
            }
        }
    }

    val Stop: ImageVector by lazy {
        icon("Stop") {
            path(fill = SolidColor(Color.Black)) {
                roundedRect(6.5f, 6.5f, 17.5f, 17.5f, 2.5f)
            }
        }
    }

    val Mic: ImageVector by lazy {
        icon("Mic") {
            strokePath {
                roundedRect(9f, 3f, 15f, 13f, 3f)
                moveTo(5.5f, 10.5f)
                verticalLineTo(11.5f)
                arcTo(6.5f, 6.5f, 0f, false, false, 18.5f, 11.5f)
                verticalLineTo(10.5f)
                moveTo(12f, 18f)
                verticalLineTo(21f)
                moveTo(8.5f, 21f)
                horizontalLineTo(15.5f)
            }
        }
    }

    val MicOff: ImageVector by lazy {
        icon("MicOff") {
            strokePath {
                // Clean diagonal slash
                moveTo(3.5f, 3.5f)
                lineTo(20.5f, 20.5f)
                // Upper capsule fragment stopping short of slash
                moveTo(9.1f, 5.2f)
                arcTo(3f, 3f, 0f, false, true, 15f, 6f)
                verticalLineTo(10.8f)
                // Lower capsule bottom curve with gap around slash
                moveTo(9f, 9f)
                verticalLineTo(10f)
                arcTo(3f, 3f, 0f, false, false, 13.4f, 12.65f)
                // Cradle arc split cleanly across slash
                moveTo(5.5f, 10.5f)
                verticalLineTo(11.5f)
                arcTo(6.5f, 6.5f, 0f, false, false, 15.6f, 16.9f)
                moveTo(18.5f, 10.5f)
                verticalLineTo(11.5f)
                arcTo(6.5f, 6.5f, 0f, false, true, 18.1f, 13.7f)
                // Stem and base
                moveTo(12f, 18f)
                verticalLineTo(21f)
                moveTo(8.5f, 21f)
                horizontalLineTo(15.5f)
            }
        }
    }

    val Waveform: ImageVector by lazy {
        icon("Waveform") {
            strokePath {
                moveTo(4f, 10.5f); verticalLineTo(13.5f)
                moveTo(8f, 7f); verticalLineTo(17f)
                moveTo(12f, 4f); verticalLineTo(20f)
                moveTo(16f, 7f); verticalLineTo(17f)
                moveTo(20f, 10.5f); verticalLineTo(13.5f)
            }
        }
    }

    val ArrowUp: ImageVector by lazy {
        icon("ArrowUp") {
            strokePath {
                moveTo(12f, 19.5f); verticalLineTo(5f)
                moveTo(6.5f, 10.5f); lineTo(12f, 5f); lineTo(17.5f, 10.5f)
            }
        }
    }

    val NewChat: ImageVector by lazy {
        icon("NewChat") {
            strokePath {
                moveTo(11.5f, 4f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, false, 4f, 6f)
                verticalLineTo(18f)
                arcTo(2f, 2f, 0f, false, false, 6f, 20f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, false, 20f, 18f)
                verticalLineTo(12.5f)
                moveTo(18.2f, 3.3f)
                arcTo(1.5f, 1.5f, 0f, false, true, 20.3f, 5.4f)
                lineTo(12.6f, 13.1f)
                lineTo(9.4f, 14.2f)
                lineTo(10.5f, 11f)
                close()
            }
        }
    }

    val MenuLines: ImageVector by lazy {
        icon("MenuLines") {
            strokePath {
                moveTo(4f, 8.5f); horizontalLineTo(20f)
                moveTo(4f, 15.5f); horizontalLineTo(20f)
            }
        }
    }

    val Copy: ImageVector by lazy {
        icon("Copy") {
            strokePath {
                roundedRect(9f, 8.5f, 19.5f, 20f, 2f)
                moveTo(6f, 15.5f)
                horizontalLineTo(5.8f)
                arcTo(1.8f, 1.8f, 0f, false, true, 4f, 13.7f)
                verticalLineTo(5.8f)
                arcTo(1.8f, 1.8f, 0f, false, true, 5.8f, 4f)
                horizontalLineTo(13.7f)
                arcTo(1.8f, 1.8f, 0f, false, true, 15.5f, 5.8f)
                verticalLineTo(6f)
            }
        }
    }

    val Tune: ImageVector by lazy {
        icon("Tune") {
            strokePath {
                // Row 1: knob at x = 14
                moveTo(4f, 7.5f); horizontalLineTo(11.5f)
                circle(14f, 7.5f, 2.3f)
                moveTo(16.5f, 7.5f); horizontalLineTo(20f)
                // Row 2: knob at x = 9.5
                moveTo(4f, 16.5f); horizontalLineTo(7f)
                circle(9.5f, 16.5f, 2.3f)
                moveTo(12f, 16.5f); horizontalLineTo(20f)
            }
        }
    }

    val Key: ImageVector by lazy {
        icon("Key") {
            strokePath {
                // Head centered at (7.5, 12), radius 3.8
                circle(7.5f, 12f, 3.8f)
                // Centered horizontal shaft extending cleanly from right edge (11.3, 12)
                moveTo(11.3f, 12f)
                horizontalLineTo(20.5f)
                // Teeth hanging straight down
                moveTo(20.5f, 12f)
                verticalLineTo(15.2f)
                moveTo(17f, 12f)
                verticalLineTo(14.5f)
            }
        }
    }

    val Pin: ImageVector by lazy {
        icon("Pin") {
            strokePath {
                moveTo(8.5f, 4.5f)
                arcTo(1f, 1f, 0f, false, true, 9.5f, 3.5f)
                horizontalLineTo(14.5f)
                arcTo(1f, 1f, 0f, false, true, 15.5f, 4.5f)
                lineTo(14.6f, 9.8f)
                lineTo(17.2f, 12.6f)
                arcTo(0.8f, 0.8f, 0f, false, true, 16.6f, 14f)
                horizontalLineTo(7.4f)
                arcTo(0.8f, 0.8f, 0f, false, true, 6.8f, 12.6f)
                lineTo(9.4f, 9.8f)
                close()
                moveTo(12f, 14f)
                verticalLineTo(20.8f)
            }
        }
    }

    val Flag: ImageVector by lazy {
        icon("Flag") {
            strokePath {
                moveTo(5.5f, 21f)
                verticalLineTo(4.5f)
                arcTo(0.8f, 0.8f, 0f, false, true, 6.3f, 3.7f)
                horizontalLineTo(17.2f)
                arcTo(0.8f, 0.8f, 0f, false, true, 17.9f, 4.9f)
                lineTo(15.8f, 9f)
                lineTo(17.9f, 13.1f)
                arcTo(0.8f, 0.8f, 0f, false, true, 17.2f, 14.3f)
                horizontalLineTo(5.5f)
            }
        }
    }

    val Visibility: ImageVector by lazy {
        icon("Visibility") {
            strokePath {
                moveTo(2.5f, 12f)
                quadTo(12f, 4.5f, 21.5f, 12f)
                quadTo(12f, 19.5f, 2.5f, 12f)
                close()
                circle(12f, 12f, 2.8f)
            }
        }
    }

    val VisibilityOff: ImageVector by lazy {
        icon("VisibilityOff") {
            strokePath {
                // Clean diagonal slash
                moveTo(3.5f, 3.5f)
                lineTo(20.5f, 20.5f)
                // Upper eye arc broken subtly near slash
                moveTo(10.1f, 6.9f)
                curveTo(10.7f, 6.7f, 11.4f, 6.6f, 12f, 6.6f)
                quadTo(17.5f, 6.6f, 21.5f, 12f)
                quadTo(20.3f, 13.6f, 18.8f, 14.7f)
                // Lower eye arc
                moveTo(14.5f, 16.9f)
                curveTo(13.7f, 17.2f, 12.9f, 17.4f, 12f, 17.4f)
                quadTo(6.5f, 17.4f, 2.5f, 12f)
                quadTo(4.4f, 9.5f, 6.8f, 8.2f)
                // Partial pupil arc
                moveTo(10.1f, 10.1f)
                arcTo(2.7f, 2.7f, 0f, false, false, 13.9f, 13.9f)
            }
        }
    }

    val Bolt: ImageVector by lazy {
        icon("Bolt") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(13.2f, 2.5f)
                lineTo(4.8f, 13.5f)
                horizontalLineTo(11f)
                lineTo(10.2f, 21.5f)
                lineTo(19.2f, 10.5f)
                horizontalLineTo(13f)
                close()
            }
        }
    }

    // -------------------------------------------------------------------------
    // New GNOME 50 / minimal UI icons (unified 1.8f stroke weight)
    // -------------------------------------------------------------------------

    val Check: ImageVector by lazy {
        icon("Check") {
            strokePath {
                moveTo(5f, 12.5f)
                lineTo(9.8f, 17.2f)
                lineTo(19f, 7f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        icon("ChevronRight") {
            strokePath {
                moveTo(9.5f, 6f)
                lineTo(15.5f, 12f)
                lineTo(9.5f, 18f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        icon("ChevronDown") {
            strokePath {
                moveTo(6f, 9.5f)
                lineTo(12f, 15.5f)
                lineTo(18f, 9.5f)
            }
        }
    }

    val Back: ImageVector by lazy {
        icon("Back") {
            strokePath {
                moveTo(19f, 12f); horizontalLineTo(5.5f)
                moveTo(11f, 6.5f); lineTo(5.5f, 12f); lineTo(11f, 17.5f)
            }
        }
    }

    val Menu: ImageVector by lazy {
        icon("Menu") {
            strokePath {
                moveTo(4f, 6.5f); horizontalLineTo(20f)
                moveTo(4f, 12f); horizontalLineTo(20f)
                moveTo(4f, 17.5f); horizontalLineTo(20f)
            }
        }
    }

    val Search: ImageVector by lazy {
        icon("Search") {
            strokePath {
                circle(11f, 11f, 6.5f)
                moveTo(16f, 16f)
                lineTo(20f, 20f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        icon("Refresh") {
            strokePath {
                moveTo(19.5f, 12f)
                arcTo(7.5f, 7.5f, 0f, true, true, 17.2f, 6.6f)
                moveTo(19.5f, 4.5f)
                verticalLineTo(8.5f)
                horizontalLineTo(15.5f)
            }
        }
    }

    val Retry: ImageVector by lazy {
        icon("Retry") {
            strokePath {
                moveTo(4.5f, 12f)
                arcTo(7.5f, 7.5f, 0f, true, false, 6.8f, 6.6f)
                moveTo(4.5f, 4.5f)
                verticalLineTo(8.5f)
                horizontalLineTo(8.5f)
            }
        }
    }

    val Speak: ImageVector by lazy {
        icon("Speak") {
            strokePath {
                moveTo(5f, 9.5f)
                horizontalLineTo(8.5f)
                lineTo(13f, 5.5f)
                verticalLineTo(18.5f)
                lineTo(8.5f, 14.5f)
                horizontalLineTo(5f)
                arcTo(1f, 1f, 0f, false, true, 4f, 13.5f)
                verticalLineTo(10.5f)
                arcTo(1f, 1f, 0f, false, true, 5f, 9.5f)
                close()
                moveTo(16f, 9f)
                arcTo(4f, 4f, 0f, false, true, 16f, 15f)
                moveTo(18.5f, 6.5f)
                arcTo(7.5f, 7.5f, 0f, false, true, 18.5f, 17.5f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        icon("Plus") {
            strokePath {
                moveTo(12f, 5f); verticalLineTo(19f)
                moveTo(5f, 12f); horizontalLineTo(19f)
            }
        }
    }

    val Trash: ImageVector by lazy {
        icon("Trash") {
            strokePath {
                moveTo(4.5f, 6.5f); horizontalLineTo(19.5f)
                moveTo(9f, 6.5f)
                verticalLineTo(4.8f)
                arcTo(1.3f, 1.3f, 0f, false, true, 10.3f, 3.5f)
                horizontalLineTo(13.7f)
                arcTo(1.3f, 1.3f, 0f, false, true, 15f, 4.8f)
                verticalLineTo(6.5f)
                moveTo(6.5f, 6.5f)
                lineTo(7.3f, 18.8f)
                arcTo(1.8f, 1.8f, 0f, false, false, 9.1f, 20.5f)
                horizontalLineTo(14.9f)
                arcTo(1.8f, 1.8f, 0f, false, false, 16.7f, 18.8f)
                lineTo(17.5f, 6.5f)
                moveTo(10.3f, 10.5f); verticalLineTo(16.2f)
                moveTo(13.7f, 10.5f); verticalLineTo(16.2f)
            }
        }
    }

    val Edit: ImageVector by lazy {
        icon("Edit") {
            strokePath {
                moveTo(15.2f, 4.5f)
                arcTo(1.8f, 1.8f, 0f, false, true, 17.7f, 7f)
                lineTo(8.3f, 16.4f)
                lineTo(4.2f, 17.8f)
                lineTo(5.6f, 13.7f)
                close()
                moveTo(4f, 20.5f); horizontalLineTo(20f)
            }
        }
    }

    val Settings: ImageVector by lazy {
        icon("Settings") {
            strokePath {
                circle(12f, 12f, 3f)
                moveTo(12f, 3.2f)
                lineTo(13.6f, 5.4f)
                lineTo(16.3f, 4.9f)
                lineTo(17f, 7.5f)
                lineTo(19.6f, 8.6f)
                lineTo(18.7f, 11.2f)
                lineTo(20.6f, 13.2f)
                lineTo(18.5f, 14.9f)
                lineTo(18.8f, 17.6f)
                lineTo(16.1f, 18f)
                lineTo(14.8f, 20.4f)
                lineTo(12f, 19.3f)
                lineTo(9.2f, 20.4f)
                lineTo(7.9f, 18f)
                lineTo(5.2f, 17.6f)
                lineTo(5.5f, 14.9f)
                lineTo(3.4f, 13.2f)
                lineTo(5.3f, 11.2f)
                lineTo(4.4f, 8.6f)
                lineTo(7f, 7.5f)
                lineTo(7.7f, 4.9f)
                lineTo(10.4f, 5.4f)
                close()
            }
        }
    }

    val Layers: ImageVector by lazy {
        icon("Layers") {
            strokePath {
                moveTo(12f, 4f)
                lineTo(20.5f, 8.5f)
                lineTo(12f, 13f)
                lineTo(3.5f, 8.5f)
                close()
                moveTo(3.5f, 12.5f)
                lineTo(12f, 17f)
                lineTo(20.5f, 12.5f)
                moveTo(3.5f, 16.5f)
                lineTo(12f, 21f)
                lineTo(20.5f, 16.5f)
            }
        }
    }

    val Shield: ImageVector by lazy {
        icon("Shield") {
            strokePath {
                moveTo(12f, 3f)
                lineTo(19.5f, 6f)
                verticalLineTo(11.6f)
                curveTo(19.5f, 16.1f, 16.3f, 19.7f, 12f, 21f)
                curveTo(7.7f, 19.7f, 4.5f, 16.1f, 4.5f, 11.6f)
                verticalLineTo(6f)
                close()
            }
        }
    }

    val Terminal: ImageVector by lazy {
        icon("Terminal") {
            strokePath {
                roundedRect(3.5f, 4.5f, 20.5f, 19.5f, 2.5f)
                moveTo(7.5f, 9.5f)
                lineTo(10.5f, 12.2f)
                lineTo(7.5f, 14.9f)
                moveTo(12.2f, 15f)
                horizontalLineTo(16.5f)
            }
        }
    }

    val CheckCircle: ImageVector by lazy {
        icon("CheckCircle") {
            strokePath {
                circle(12f, 12f, 8.5f)
                moveTo(8.3f, 12.2f)
                lineTo(10.9f, 14.8f)
                lineTo(15.8f, 9.5f)
            }
        }
    }

    val CircleOutline: ImageVector by lazy {
        icon("CircleOutline") {
            strokePath {
                circle(12f, 12f, 8.5f)
            }
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            strokePath {
                moveTo(6.5f, 6.5f); lineTo(17.5f, 17.5f)
                moveTo(17.5f, 6.5f); lineTo(6.5f, 17.5f)
            }
        }
    }

    val MoreVert: ImageVector by lazy {
        icon("MoreVert") {
            path(fill = SolidColor(Color.Black)) {
                circle(12f, 6f, 1.55f)
                circle(12f, 12f, 1.55f)
                circle(12f, 18f, 1.55f)
            }
        }
    }

    val Lock: ImageVector by lazy {
        icon("Lock") {
            strokePath {
                roundedRect(5f, 10.5f, 19f, 20f, 2.2f)
                moveTo(8f, 10.5f)
                verticalLineTo(7.5f)
                arcTo(4f, 4f, 0f, false, true, 16f, 7.5f)
                verticalLineTo(10.5f)
            }
        }
    }

    val Battery: ImageVector by lazy {
        icon("Battery") {
            strokePath {
                roundedRect(3f, 7f, 19f, 17f, 2f)
                moveTo(21.2f, 10.5f); verticalLineTo(13.5f)
                moveTo(7f, 10.5f); verticalLineTo(13.5f)
                moveTo(10.5f, 10.5f); verticalLineTo(13.5f)
            }
        }
    }

    val Bell: ImageVector by lazy {
        icon("Bell") {
            strokePath {
                moveTo(6f, 16.5f)
                verticalLineTo(11f)
                arcTo(6f, 6f, 0f, false, true, 18f, 11f)
                verticalLineTo(16.5f)
                lineTo(19.5f, 18f)
                horizontalLineTo(4.5f)
                close()
                moveTo(10f, 20.5f)
                arcTo(2.2f, 2.2f, 0f, false, false, 14f, 20.5f)
            }
        }
    }

    val Accessibility: ImageVector by lazy {
        icon("Accessibility") {
            strokePath {
                circle(12f, 5.2f, 1.6f)
                moveTo(5.5f, 9.5f); horizontalLineTo(18.5f)
                moveTo(12f, 9.5f); verticalLineTo(14f)
                moveTo(12f, 14f); lineTo(8.5f, 20f)
                moveTo(12f, 14f); lineTo(15.5f, 20f)
            }
        }
    }

    val Sliders: ImageVector by lazy {
        icon("Sliders") {
            strokePath {
                moveTo(6f, 20f); verticalLineTo(14f)
                moveTo(6f, 10f); verticalLineTo(4f)
                moveTo(4f, 10f); horizontalLineTo(8f)
                moveTo(12f, 20f); verticalLineTo(10f)
                moveTo(12f, 6f); verticalLineTo(4f)
                moveTo(10f, 10f); horizontalLineTo(14f)
                moveTo(18f, 20f); verticalLineTo(16f)
                moveTo(18f, 12f); verticalLineTo(4f)
                moveTo(16f, 12f); horizontalLineTo(20f)
            }
        }
    }

    val Message: ImageVector by lazy {
        icon("Message") {
            strokePath {
                moveTo(4.5f, 6.5f)
                arcTo(2f, 2f, 0f, false, true, 6.5f, 4.5f)
                horizontalLineTo(17.5f)
                arcTo(2f, 2f, 0f, false, true, 19.5f, 6.5f)
                verticalLineTo(14.5f)
                arcTo(2f, 2f, 0f, false, true, 17.5f, 16.5f)
                horizontalLineTo(9.5f)
                lineTo(5.2f, 19.8f)
                arcTo(0.4f, 0.4f, 0f, false, true, 4.5f, 19.5f)
                close()
            }
        }
    }

    val Sun: ImageVector by lazy {
        icon("Sun") {
            strokePath {
                circle(12f, 12f, 4f)
                moveTo(12f, 3f); verticalLineTo(5f)
                moveTo(12f, 19f); verticalLineTo(21f)
                moveTo(3f, 12f); horizontalLineTo(5f)
                moveTo(19f, 12f); horizontalLineTo(21f)
                moveTo(5.6f, 5.6f); lineTo(7.1f, 7.1f)
                moveTo(16.9f, 16.9f); lineTo(18.4f, 18.4f)
                moveTo(18.4f, 5.6f); lineTo(16.9f, 7.1f)
                moveTo(7.1f, 16.9f); lineTo(5.6f, 18.4f)
            }
        }
    }

    val Moon: ImageVector by lazy {
        icon("Moon") {
            strokePath {
                moveTo(19.5f, 14.2f)
                arcTo(7.8f, 7.8f, 0f, true, true, 9.8f, 4.5f)
                arcTo(6.2f, 6.2f, 0f, false, false, 19.5f, 14.2f)
                close()
            }
        }
    }

    val Monitor: ImageVector by lazy {
        icon("Monitor") {
            strokePath {
                roundedRect(3.5f, 4.5f, 20.5f, 16f, 2f)
                moveTo(12f, 16f); verticalLineTo(19.5f)
                moveTo(8.5f, 19.5f); horizontalLineTo(15.5f)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private inline fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()

    private inline fun ImageVector.Builder.strokePath(block: PathBuilder.() -> Unit) {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = STROKE_WIDTH,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block
        )
    }

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx + r, cy)
        arcTo(r, r, 0f, true, true, cx - r, cy)
        arcTo(r, r, 0f, true, true, cx + r, cy)
        close()
    }

    private fun PathBuilder.roundedRect(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        r: Float
    ) {
        moveTo(left + r, top)
        horizontalLineTo(right - r)
        arcTo(r, r, 0f, false, true, right, top + r)
        verticalLineTo(bottom - r)
        arcTo(r, r, 0f, false, true, right - r, bottom)
        horizontalLineTo(left + r)
        arcTo(r, r, 0f, false, true, left, bottom - r)
        verticalLineTo(top + r)
        arcTo(r, r, 0f, false, true, left + r, top)
        close()
    }
}
