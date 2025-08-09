package dev.fredag.chart.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

class SimpleRenderer(private val palette: Palette = S52DayPalette.value) {
    fun render(drawScope: DrawScope, viewport: Viewport, collections: List<FeatureCollection>) {
        // Z-order: water background -> polygons (caution etc.) -> lines (coastline) -> points (buoys, beacons)

        with(drawScope) {
            // Background water
            drawRect(palette.waterArea)
            val scale = viewport.scaleDenominator()
            // Polygons by collection (draw land, seabed, caution areas)
            collections.forEach { fc ->
                fc.features.forEach { feature ->
                    val geometries: List<List<List<Double>>> = when (val g = feature.geometry) {
                        is Polygon -> g.coordinates
                        is MultiPolygon -> g.coordinates.flatten()
                        else -> return@forEach
                    }
                    if (!Lod.isVisible(feature.properties, scale)) return@forEach
                    val fillColor: Color = when (fc.name) {
                        "LNDARE" -> palette.landArea
                        "SBDARE" -> palette.seabedArea
                        "CTNARE" -> palette.cautionArea
                        else -> Color.Transparent
                    }
                    if (fillColor.alpha == 0f) return@forEach
                    geometries.forEach { ring ->
                        val path = Path()
                        ring.firstOrNull()?.let { first ->
                            val (sx, sy) = viewport.geoToScreen(first[0], first[1])
                            path.moveTo(sx, sy)
                        }
                        ring.drop(1).forEach { coord ->
                            val (sx, sy) = viewport.geoToScreen(coord[0], coord[1])
                            path.lineTo(sx, sy)
                        }
                        path.close()
                        drawPath(path = path, color = fillColor, style = Fill)
                    }
                }
            }

            // Lines
            collections.forEach { fc ->
                fc.features.forEach { feature ->
                    val lines: List<List<Double>> = when (val g = feature.geometry) {
                        is LineString -> g.coordinates
                        is MultiLineString -> g.coordinates.flatten()
                        else -> return@forEach
                    }
                    if (!Lod.isVisible(feature.properties, scale)) return@forEach
                    val isRectrc = fc.name == "RECTRC"
                    val color = when (fc.name) {
                        "COALNE" -> palette.coastline
                        "SLCONS" -> palette.slconsLine
                        "RECTRC" -> palette.trackBlack
                        "PIPSOL" -> palette.pipelineBrown
                        "RTPBCN" -> palette.navAidMagenta
                        else -> palette.lineDefault
                    }
                    val path = Path()
                    lines.firstOrNull()?.let { first ->
                        val (sx, sy) = viewport.geoToScreen(first[0], first[1])
                        path.moveTo(sx, sy)
                    }
                    lines.drop(1).forEach { coord ->
                        val (sx, sy) = viewport.geoToScreen(coord[0], coord[1])
                        path.lineTo(sx, sy)
                    }
                    val stroke = if (isRectrc) Stroke(width = 2f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
                    else Stroke(width = 2f)
                    drawPath(path = path, color = color, style = stroke)
                }
            }

            // Points
            collections.forEach { fc ->
                fc.features.forEach { feature ->
                    val points: List<List<Double>> = when (val g = feature.geometry) {
                        is Point -> listOf(g.coordinates)
                        is MultiPoint -> g.coordinates
                        else -> return@forEach
                    }
                    if (!Lod.isVisible(feature.properties, scale)) return@forEach
                    val color = when (fc.name) {
                        "BOYLAT" -> when (firstString(feature.properties["CATLAM"])) {
                            // IALA A: 1=Port (red), 2=Starboard (green)
                            "1" -> palette.buoyRed
                            "2" -> palette.buoyGreen
                            else -> palette.navAidMagenta
                        }
                        "BCNSPP" -> palette.navAidMagenta
                        "TOPMAR" -> palette.topmark
                        else -> palette.navAidMagenta
                    }
                    points.forEach { c ->
                        val (sx, sy) = viewport.geoToScreen(c[0], c[1])
                        drawCircle(color = color, radius = 4f, center = Offset(sx, sy))
                    }
                }
            }
        }
    }

    private fun firstString(element: JsonElement?): String? = when (element) {
        is JsonArray -> element.firstOrNull()?.jsonPrimitive?.content
        is JsonObject -> null
        null -> null
        else -> element.jsonPrimitive.content
    }
}


