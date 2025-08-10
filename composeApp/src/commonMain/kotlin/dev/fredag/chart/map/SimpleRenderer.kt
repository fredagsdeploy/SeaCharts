package dev.fredag.chart.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import mil.nga.geopackage.GeoPackage
import android.content.ContentValues
import androidx.compose.ui.graphics.drawscope.*
import mil.nga.geopackage.db.FeatureIndexer
import mil.nga.geopackage.features.index.FeatureIndexManager
import mil.nga.sf.Geometry


expect class SimpleRenderer(palette: Palette = S52DayPalette.value, depthSettings: DepthSettings = DepthSettings()) {
    fun render(
        drawScope: DrawScope,
        viewport: Viewport,
        dataSource: GeoPackage,
        text: androidx.compose.ui.text.TextMeasurer
    )
}



