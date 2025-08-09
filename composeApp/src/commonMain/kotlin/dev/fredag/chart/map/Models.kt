package dev.fredag.chart.map

// Core feature/geometry models used internally for rendering

data class FeatureCollection(
    val type: String,
    val name: String? = null,
    val crs: Crs? = null,
    val features: List<Feature>
)

data class Crs(
    val type: String,
    val properties: CrsProperties
)

data class CrsProperties(
    val name: String
)

data class Feature(
    val type: String,
    val properties: Map<String, Any?> = emptyMap(),
    val geometry: Geometry? = null
)

sealed class Geometry

data class Point(
    val coordinates: List<Double>
) : Geometry()

data class LineString(
    val coordinates: List<List<Double>>
) : Geometry()

data class Polygon(
    val coordinates: List<List<List<Double>>>
) : Geometry()

data class MultiPoint(
    val coordinates: List<List<Double>>
) : Geometry()

data class MultiLineString(
    val coordinates: List<List<List<Double>>>
) : Geometry()

data class MultiPolygon(
    val coordinates: List<List<List<List<Double>>>>
) : Geometry()


