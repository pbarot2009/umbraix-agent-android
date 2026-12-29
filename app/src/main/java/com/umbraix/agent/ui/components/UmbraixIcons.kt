package com.umbraix.agent.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Ultra-lightweight Material Symbols vector icons (replaces the 45 MB material-icons-extended artifact).
 */
object UmbraixIcons {

    val Spark: ImageVector by lazy {
        icon("Spark") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2f)
                curveTo(12.6f, 7.2f, 16.8f, 11.4f, 22f, 12f)
                curveTo(16.8f, 12.6f, 12.6f, 16.8f, 12f, 22f)
                curveTo(11.4f, 16.8f, 7.2f, 12.6f, 2f, 12f)
                curveTo(7.2f, 11.4f, 11.4f, 7.2f, 12f, 2f)
                close()
            }
        }
    }

    val Mic: ImageVector by lazy {
        icon("Mic") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f)
                arcTo(3f, 3f, 0f, false, false, 9f, 6f)
                verticalLineTo(12f)
                arcTo(3f, 3f, 0f, false, false, 15f, 12f)
                verticalLineTo(6f)
                arcTo(3f, 3f, 0f, false, false, 12f, 3f)
                close()
                moveTo(5.5f, 11.5f)
                arcTo(6.5f, 6.5f, 0f, false, false, 18.5f, 11.5f)
                moveTo(12f, 18f)
                verticalLineTo(21.5f)
                moveTo(8.5f, 21.5f)
                horizontalLineTo(15.5f)
            }
        }
    }

    val Waveform: ImageVector by lazy {
        icon("Waveform") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 10f); verticalLineTo(14f)
                moveTo(8f, 6f); verticalLineTo(18f)
                moveTo(12f, 3f); verticalLineTo(21f)
                moveTo(16f, 7f); verticalLineTo(17f)
                moveTo(20f, 10f); verticalLineTo(14f)
            }
        }
    }

    val ArrowUp: ImageVector by lazy {
        icon("ArrowUp") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 19f); verticalLineTo(5f)
                moveTo(6f, 11f); lineTo(12f, 5f); lineTo(18f, 11f)
            }
        }
    }

    val NewChat: ImageVector by lazy {
        icon("NewChat") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 4f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, false, 4f, 6f)
                verticalLineTo(18f)
                arcTo(2f, 2f, 0f, false, false, 6f, 20f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, false, 20f, 18f)
                verticalLineTo(12f)
                moveTo(18.5f, 3.5f)
                lineTo(20.5f, 5.5f)
                lineTo(12.5f, 13.5f)
                lineTo(9.5f, 14.5f)
                lineTo(10.5f, 11.5f)
                close()
            }
        }
    }

    val MenuLines: ImageVector by lazy {
        icon("MenuLines") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 9f); horizontalLineTo(20f)
                moveTo(4f, 15f); horizontalLineTo(20f)
            }
        }
    }

    val Copy: ImageVector by lazy {
        icon("Copy") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 9f); horizontalLineTo(19f); verticalLineTo(20f); horizontalLineTo(9f); close()
                moveTo(5f, 15f); verticalLineTo(5f); horizontalLineTo(15f)
            }
        }
    }

    val Tune: ImageVector by lazy {
        icon("Tune") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 7f); horizontalLineTo(11f)
                moveTo(15f, 7f); horizontalLineTo(20f)
                moveTo(13f, 5f); verticalLineTo(9f)
                moveTo(4f, 17f); horizontalLineTo(7f)
                moveTo(11f, 17f); horizontalLineTo(20f)
                moveTo(9f, 15f); verticalLineTo(19f)
            }
        }
    }

    val Key: ImageVector by lazy {
        icon("Key") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7.5f, 15.5f)
                arcTo(4f, 4f, 0f, true, true, 11.5f, 11.5f)
                lineTo(20.5f, 11.5f)
                verticalLineTo(15f)
                moveTo(17f, 11.5f)
                verticalLineTo(14.5f)
            }
        }
    }

    val Pin: ImageVector by lazy {
        icon("Pin") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 4f); horizontalLineTo(15f)
                lineTo(14f, 10f); lineTo(17f, 13f); horizontalLineTo(7f)
                lineTo(10f, 10f); close()
                moveTo(12f, 13f); verticalLineTo(21f)
            }
        }
    }

    val Flag: ImageVector by lazy {
        icon("Flag") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 21f); verticalLineTo(4f)
                horizontalLineTo(18f); lineTo(15.5f, 9f); lineTo(18f, 14f); horizontalLineTo(5f)
            }
        }
    }

    val ReturnArrow: ImageVector by lazy {
        icon("ReturnArrow") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 6f); verticalLineTo(14f); horizontalLineTo(18f)
                moveTo(14f, 10f); lineTo(18f, 14f); lineTo(14f, 18f)
            }
        }
    }

    val Visibility: ImageVector by lazy {
        icon("Visibility") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(2f, 12f)
                quadTo(12f, 4f, 22f, 12f)
                quadTo(12f, 20f, 2f, 12f)
                close()
                moveTo(12f, 10f)
                arcTo(2f, 2f, 0f, true, false, 12.01f, 10f)
            }
        }
    }

    val Bolt: ImageVector by lazy {
        icon("Bolt") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(13f, 2f); lineTo(4f, 14f); horizontalLineTo(11f)
                lineTo(10f, 22f); lineTo(20f, 10f); horizontalLineTo(13f); close()
            }
        }
    }

    private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()
}
