package dev.fredag.chart.map

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator
import kotlinx.serialization.json.JsonObject

@OptIn(ExperimentalSerializationApi::class)

@Serializable
data class FeatureCollection(
    val type: String,
    val name: String? = null,
    val crs: Crs? = null,
    val features: List<Feature>
)

@Serializable
data class Crs(
    val type: String,
    val properties: CrsProperties
)

@Serializable
data class CrsProperties(
    val name: String
)

@Serializable
data class Feature(
    val type: String,
    val properties: JsonObject = JsonObject(emptyMap()),
    val geometry: Geometry? = null
)

@Serializable
@JsonClassDiscriminator("type")
sealed class Geometry

@Serializable
@SerialName("Point")
data class Point(
    val coordinates: List<Double>
) : Geometry()

@Serializable
@SerialName("LineString")
data class LineString(
    val coordinates: List<List<Double>>
) : Geometry()

@Serializable
@SerialName("Polygon")
data class Polygon(
    val coordinates: List<List<List<Double>>>
) : Geometry()

@Serializable
@SerialName("MultiPoint")
data class MultiPoint(
    val coordinates: List<List<Double>>
) : Geometry()

@Serializable
@SerialName("MultiLineString")
data class MultiLineString(
    val coordinates: List<List<List<Double>>>
) : Geometry()

@Serializable
@SerialName("MultiPolygon")
data class MultiPolygon(
    val coordinates: List<List<List<List<Double>>>>
) : Geometry()


