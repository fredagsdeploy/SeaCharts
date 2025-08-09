package dev.fredag.chart.map

object Lod {
    // SCAMIN is minimum scale (denominator) at which the feature is shown
    // Show feature if current scale denominator <= SCAMIN (i.e., you are zoomed in enough)
    fun isVisible(properties: Map<String, Any?>, currentScaleDenominator: Double): Boolean {
        val raw = properties["SCAMIN"]
        val scamin = when (raw) {
            is Number -> raw.toInt()
            is String -> raw.toIntOrNull()
            else -> null
        } ?: return true
        return currentScaleDenominator <= scamin
    }
}


