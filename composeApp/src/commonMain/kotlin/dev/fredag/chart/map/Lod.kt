package dev.fredag.chart.map

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonPrimitive

object Lod {
    // SCAMIN is minimum scale (denominator) at which the feature is shown
    // Show feature if current scale denominator <= SCAMIN (i.e., you are zoomed in enough)
    fun isVisible(properties: Map<String, JsonElement>, currentScaleDenominator: Double): Boolean {
        val scaminText = try { properties["SCAMIN"]?.jsonPrimitive?.content } catch (_: Throwable) { null }
        val scamin = scaminText?.toIntOrNull() ?: return true
        return currentScaleDenominator <= scamin
    }
}


