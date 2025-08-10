package dev.fredag.chart.map

data class SavedViewport(val centerLon: Double, val centerLat: Double, val zoom: Double)

expect fun loadSavedViewport(): SavedViewport?
expect fun saveViewport(centerLon: Double, centerLat: Double, zoom: Double)


