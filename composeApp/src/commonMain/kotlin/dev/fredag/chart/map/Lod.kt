package dev.fredag.chart.map

import android.content.ContentValues
import kotlin.math.*

object Lod {

    private fun parseInt(raw: Any?): Int? {
        return when (raw) {
            is Number -> raw.toInt()
            is String -> raw.toIntOrNull()
            else -> null
        }
    }

    /**
     * Compute an angular epsilon (degrees) for Douglas–Peucker based on viewport scale and a pixel tolerance.
     * Smaller scale denominators (more zoomed-in, e.g., ~1:500) yield smaller epsilon for higher detail.
     */
    fun epsilonForViewport(viewport: Viewport, pixelTolerance: Double = 1.0): Double {
        val metersPerPixel = viewport.scaleDenominator() * 0.00028
        val metersTolerance = metersPerPixel * pixelTolerance
        val latRad = viewport.centerLat * PI / 180.0
        val degPerMeterLat = 1.0 / 111_132.0
        val cosLat = cos(latRad).coerceAtLeast(1e-6)
        val degPerMeterLon = 1.0 / (111_320.0 * cosLat)
        val dLat = metersTolerance * degPerMeterLat
        val dLon = metersTolerance * degPerMeterLon
        return max(dLat, dLon)
    }
}


