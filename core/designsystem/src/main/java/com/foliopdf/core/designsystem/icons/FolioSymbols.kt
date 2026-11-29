package com.foliopdf.core.designsystem.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Bespoke, optically balanced 1.75dp-stroke custom vector symbols for Folio by Creatrix Technologies.
 * Every bottom-bar slot and major studio feature has its own unmistakable, refined silhouette.
 */
object FolioSymbols {

    private fun icon(
        name: String,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()

    // 1. Bottom Nav: Architectural Home Desk
    val NavHome: ImageVector by lazy {
        icon("FolioNavHome") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.65f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.5f, 10.6f)
                lineTo(12f, 3.6f)
                lineTo(20.5f, 10.6f)
                moveTo(5.8f, 9.4f)
                verticalLineTo(19.4f)
                arcTo(1.4f, 1.4f, 0f, false, false, 7.2f, 20.8f)
                horizontalLineTo(16.8f)
                arcTo(1.4f, 1.4f, 0f, false, false, 18.2f, 19.4f)
                verticalLineTo(9.4f)
                moveTo(9.8f, 20.8f)
                verticalLineTo(14.8f)
                arcTo(1.2f, 1.2f, 0f, false, true, 11f, 13.6f)
                horizontalLineTo(13f)
                arcTo(1.2f, 1.2f, 0f, false, true, 14.2f, 14.8f)
                verticalLineTo(20.8f)
            }
        }
    }

    // 2. Bottom Nav: Layered Archival Folio Folder
    val NavFiles: ImageVector by lazy {
        icon("FolioNavFiles") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.65f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.2f, 6.8f)
                arcTo(1.8f, 1.8f, 0f, false, true, 5f, 5f)
                horizontalLineTo(9.4f)
                lineTo(11.3f, 7.2f)
                horizontalLineTo(19f)
                arcTo(1.8f, 1.8f, 0f, false, true, 20.8f, 9f)
                verticalLineTo(17.6f)
                arcTo(1.8f, 1.8f, 0f, false, true, 19f, 19.4f)
                horizontalLineTo(5f)
                arcTo(1.8f, 1.8f, 0f, false, true, 3.2f, 17.6f)
                close()
                moveTo(7.2f, 12.2f)
                horizontalLineTo(16.8f)
                moveTo(7.2f, 15.6f)
                horizontalLineTo(13.2f)
            }
        }
    }

    // 3. Bottom Nav: Refined Geometric Intelligence Aperture (Minimal Architectural Lens — Zero Cliché Sparkles)
    val NavFolioAi: ImageVector by lazy {
        icon("FolioNavAi") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.65f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Precision rounded architectural ring
                moveTo(12f, 3.6f)
                arcTo(8.4f, 8.4f, 0f, true, true, 11.99f, 3.6f)
                close()
                // Inner geometric aperture node (matches Home/Files/Tools visual stroke weight)
                moveTo(12f, 8.4f)
                lineTo(15.6f, 12f)
                lineTo(12f, 15.6f)
                lineTo(8.4f, 12f)
                close()
            }
        }
    }

    // 4. Bottom Nav: Precision Studio Bento Grid
    val NavTools: ImageVector by lazy {
        icon("FolioNavTools") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.65f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Top-left rounded square
                moveTo(4f, 5.4f); arcTo(1.4f, 1.4f, 0f, false, true, 5.4f, 4f); horizontalLineTo(9.2f); arcTo(1.4f, 1.4f, 0f, false, true, 10.6f, 5.4f); verticalLineTo(9.2f); arcTo(1.4f, 1.4f, 0f, false, true, 9.2f, 10.6f); horizontalLineTo(5.4f); arcTo(1.4f, 1.4f, 0f, false, true, 4f, 9.2f); close()
                // Top-right diamond tool accent
                moveTo(16.7f, 3.7f); lineTo(20.3f, 7.3f); lineTo(16.7f, 10.9f); lineTo(13.1f, 7.3f); close()
                // Bottom-left rounded square
                moveTo(4f, 14.8f); arcTo(1.4f, 1.4f, 0f, false, true, 5.4f, 13.4f); horizontalLineTo(9.2f); arcTo(1.4f, 1.4f, 0f, false, true, 10.6f, 14.8f); verticalLineTo(18.6f); arcTo(1.4f, 1.4f, 0f, false, true, 9.2f, 20f); horizontalLineTo(5.4f); arcTo(1.4f, 1.4f, 0f, false, true, 4f, 18.6f); close()
                // Bottom-right rounded square
                moveTo(13.4f, 14.8f); arcTo(1.4f, 1.4f, 0f, false, true, 14.8f, 13.4f); horizontalLineTo(18.6f); arcTo(1.4f, 1.4f, 0f, false, true, 20f, 14.8f); verticalLineTo(18.6f); arcTo(1.4f, 1.4f, 0f, false, true, 18.6f, 20f); horizontalLineTo(14.8f); arcTo(1.4f, 1.4f, 0f, false, true, 13.4f, 18.6f); close()
            }
        }
    }

    // 5. Tool: Optical Document Scanner
    val ToolScan: ImageVector by lazy {
        icon("FolioToolScan") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.65f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 8.5f); verticalLineTo(5.5f); arcTo(1.5f, 1.5f, 0f, false, true, 5.5f, 4f); horizontalLineTo(8.5f)
                moveTo(15.5f, 4f); horizontalLineTo(18.5f); arcTo(1.5f, 1.5f, 0f, false, true, 20f, 5.5f); verticalLineTo(8.5f)
                moveTo(20f, 15.5f); verticalLineTo(18.5f); arcTo(1.5f, 1.5f, 0f, false, true, 18.5f, 20f); horizontalLineTo(15.5f)
                moveTo(8.5f, 20f); horizontalLineTo(5.5f); arcTo(1.5f, 1.5f, 0f, false, true, 4f, 18.5f); verticalLineTo(15.5f)
                moveTo(3.5f, 12f); horizontalLineTo(20.5f)
            }
        }
    }

    // 6. Tool: Create Document (+)
    val ToolCreate: ImageVector by lazy {
        icon("FolioToolCreate") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.65f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6f, 3.5f); horizontalLineTo(14.2f); lineTo(18.5f, 7.8f); verticalLineTo(19f); arcTo(1.5f, 1.5f, 0f, false, true, 17f, 20.5f); horizontalLineTo(7.5f); arcTo(1.5f, 1.5f, 0f, false, true, 6f, 19f); close()
                moveTo(14f, 3.8f); verticalLineTo(8f); horizontalLineTo(18.2f)
                moveTo(12.2f, 11.2f); verticalLineTo(16.8f)
                moveTo(9.4f, 14f); horizontalLineTo(15f)
            }
        }
    }

    // 7. Tool: Merge Converging Sheets
    val ToolMerge: ImageVector by lazy {
        icon("FolioToolMerge") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.65f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6.5f, 4.5f); verticalLineTo(8.5f); quadTo(6.5f, 12f, 12f, 12.5f); verticalLineTo(19.5f)
                moveTo(17.5f, 4.5f); verticalLineTo(8.5f); quadTo(17.5f, 12f, 12f, 12.5f)
                moveTo(4.2f, 6.8f); lineTo(6.5f, 4.5f); lineTo(8.8f, 6.8f)
                moveTo(15.2f, 6.8f); lineTo(17.5f, 4.5f); lineTo(19.8f, 6.8f)
                moveTo(9.4f, 17f); lineTo(12f, 19.6f); lineTo(14.6f, 17f)
            }
        }
    }

    // 8. Tool: Vault Lock (Precision Keyhole Padlock)
    val ToolVaultLock: ImageVector by lazy {
        icon("FolioToolVaultLock") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.65f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(7.5f, 10.5f); verticalLineTo(7.5f); arcTo(4.5f, 4.5f, 0f, false, true, 16.5f, 7.5f); verticalLineTo(10.5f)
                moveTo(5.5f, 10.5f); horizontalLineTo(18.5f); arcTo(1.5f, 1.5f, 0f, false, true, 20f, 12f); verticalLineTo(19f); arcTo(1.5f, 1.5f, 0f, false, true, 18.5f, 20.5f); horizontalLineTo(5.5f); arcTo(1.5f, 1.5f, 0f, false, true, 4f, 19f); verticalLineTo(12f); arcTo(1.5f, 1.5f, 0f, false, true, 5.5f, 10.5f); close()
                moveTo(12f, 14.3f); verticalLineTo(17.2f)
            }
        }
    }

    // 9. Tool: Calligraphic Signature Ribbon
    val ToolSign: ImageVector by lazy {
        icon("FolioToolSign") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.65f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.5f, 16.2f)
                curveTo(6.2f, 8.5f, 9.2f, 19.5f, 12.2f, 13.4f)
                curveTo(14.2f, 9.6f, 16.4f, 17.5f, 20.2f, 13.8f)
                moveTo(3.5f, 20f)
                horizontalLineTo(20.5f)
            }
        }
    }

    // 10. Tool: Precision Compress Frame
    val ToolCompress: ImageVector by lazy {
        icon("FolioToolCompress") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.65f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 4f); lineTo(9.5f, 9.5f); moveTo(6.2f, 9.5f); horizontalLineTo(9.5f); verticalLineTo(6.2f)
                moveTo(20f, 4f); lineTo(14.5f, 9.5f); moveTo(17.8f, 9.5f); horizontalLineTo(14.5f); verticalLineTo(6.2f)
                moveTo(4f, 20f); lineTo(9.5f, 14.5f); moveTo(6.2f, 14.5f); horizontalLineTo(9.5f); verticalLineTo(17.8f)
                moveTo(20f, 20f); lineTo(14.5f, 14.5f); moveTo(17.8f, 14.5f); horizontalLineTo(14.5f); verticalLineTo(17.8f)
            }
        }
    }

    // 11. Late-Night Crescent Moon & Star
    val NightCrescent: ImageVector by lazy {
        icon("FolioNightCrescent") {
            path(
                fill = SolidColor(Color.Transparent),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathFillType = PathFillType.NonZero,
            ) {
                moveTo(19.2f, 14.8f)
                arcTo(7.4f, 7.4f, 0f, true, true, 10.4f, 4.6f)
                arcTo(5.8f, 5.8f, 0f, false, false, 19.2f, 14.8f)
                close()
                moveTo(18f, 5f); verticalLineTo(8f); moveTo(16.5f, 6.5f); horizontalLineTo(19.5f)
            }
        }
    }
}
