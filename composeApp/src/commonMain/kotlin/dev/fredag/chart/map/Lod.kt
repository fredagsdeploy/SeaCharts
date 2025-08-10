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


    // SCAMIN: minimum scale denominator at which the feature is shown
    // Visible when currentScaleDenominator <= SCAMIN (zoomed in enough)
    // SCAMAX: maximum scale denominator at which the feature is shown
    // Visible when currentScaleDenominator >= SCAMAX (not too zoomed in)
    fun isVisible(properties: ContentValues, currentScaleDenominator: Double): Boolean {
        val scamin = parseInt(properties["SCAMIN"])
        val scamax = parseInt(properties["SCAMAX"])

        // Hide when zoomed out beyond SCAMIN
        if (scamin != null && currentScaleDenominator >= scamin) return false
        // Hide when zoomed in closer than SCAMAX
        if (scamax != null && currentScaleDenominator <= scamax) return false

        return true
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


