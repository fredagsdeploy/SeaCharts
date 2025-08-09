package dev.fredag.chart.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

class SimpleRenderer(private val palette: Palette = S52DayPalette.value) {
    fun render(drawScope: DrawScope, viewport: Viewport, collections: List<FeatureCollection>, text: androidx.compose.ui.text.TextMeasurer) {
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
                    if (fc.name == "SOUNDG") {
                        // Render depth numbers instead of dots
                        val style = TextStyle(
                            color = Color(0xFF111111),
                            fontSize = ((12.0 + (viewport.zoom - 8.0) * 1.1).coerceAtLeast(10.0)).sp,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                        // Prefer Z from coordinates if available; fallback to VALSOU in properties
                        val values = valueList(feature.properties["VALSOU"]) // per-point or single value
                        val layoutCache = mutableMapOf<String, androidx.compose.ui.text.TextLayoutResult>()
                        points.forEachIndexed { idx, c ->
                            val zFromCoord: Double? = if (c.size >= 3) c[2] else null
                            val value = zFromCoord ?: when {
                                values == null -> null
                                values.size == 1 -> values[0]
                                idx < values.size -> values[idx]
                                else -> null
                            }
                            val textStr = value?.let { formatDepth(it) }
                            if (textStr != null) {
                                val layout = layoutCache.getOrPut(textStr) { text.measure(AnnotatedString(textStr), style) }
                                val (sx, sy) = viewport.geoToScreen(c[0], c[1])
                                val topLeft = Offset(sx - layout.size.width / 2f, sy - layout.size.height / 2f)
                                // Draw halo then main using precomputed layout
                                drawText(layout, color = Color.White, topLeft = topLeft + Offset(1f, 1f))
                                drawText(layout, color = style.color, topLeft = topLeft)
                            }
                        }
                    } else {
                        points.forEach { c ->
                            val (sx, sy) = viewport.geoToScreen(c[0], c[1])
                            drawCircle(color = color, radius = 4f, center = Offset(sx, sy))
                        }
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

    private fun formatDepth(meters: Double): String {
        val rounded = kotlin.math.round(meters * 10.0) / 10.0
        return if (kotlin.math.abs(rounded - rounded.toInt()) < 0.0001) {
            rounded.toInt().toString()
        } else {
            String.format("%.1f", rounded)
        }
    }

    private fun valueList(element: JsonElement?): List<Double>? = when (element) {
        is JsonArray -> element.mapNotNull { runCatching { it.jsonPrimitive.content.toDouble() }.getOrNull() }
            .takeIf { it.isNotEmpty() }
        null -> null
        else -> runCatching { element.jsonPrimitive.content.toDouble() }.getOrNull()?.let { listOf(it) }
    }
}


