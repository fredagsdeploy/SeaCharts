package dev.fredag.chart.map

import android.content.Context
import android.content.SharedPreferences

private fun prefs(): SharedPreferences = appContext.getSharedPreferences("seacharts_prefs", Context.MODE_PRIVATE)

actual fun loadSavedViewport(): SavedViewport? {
    val p = prefs()
    if (!p.contains("centerLon") || !p.contains("centerLat") || !p.contains("zoom")) return null
    val lon = Double.fromBits(p.getLong("centerLon", 0L))
    val lat = Double.fromBits(p.getLong("centerLat", 0L))
    val zoom = Double.fromBits(p.getLong("zoom", 0L))
    return SavedViewport(lon, lat, zoom)
}

actual fun saveViewport(centerLon: Double, centerLat: Double, zoom: Double) {
    prefs().edit()
        .putLong("centerLon", centerLon.toBits())
        .putLong("centerLat", centerLat.toBits())
        .putLong("zoom", zoom.toBits())
        .apply()
}


