package dev.fredag.chart.map

import androidx.compose.ui.graphics.drawscope.DrawScope

actual class SimpleRenderer actual constructor(
    actual val palette: Palette,
    actual val depthSettings: DepthSettings
) {
    actual fun render(
        drawScope: DrawScope,
        viewport: Viewport,
        dataSource: GeoPackage,
        text: androidx.compose.ui.text.TextMeasurer
    ) {
}