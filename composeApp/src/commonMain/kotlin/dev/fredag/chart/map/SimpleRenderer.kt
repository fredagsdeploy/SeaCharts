package dev.fredag.chart.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import kotlin.math.pow

class SimpleRenderer(
    private val palette: Palette = S52DayPalette.value,
    private val depthSettings: DepthSettings = DepthSettings()
) {
    fun render(drawScope: DrawScope, viewport: Viewport, collections: List<FeatureCollection>, text: androidx.compose.ui.text.TextMeasurer) {
        // Z-order: water background -> polygons (caution etc.) -> lines (coastline) -> points (buoys, beacons)

        with(drawScope) {
            // Background water
            drawRect(palette.waterArea)
            val scale = viewport.scaleDenominator()
            // Polygons by collection (draw land, seabed, caution areas)
            // DEPARE requires ordered painting: deepest first, shallow last
            data class DepareGeom(val meanDepth: Double, val color: Color, val rings: List<List<List<Double>>>)
            data class FillGeom(val color: Color, val rings: List<List<List<Double>>>)
            val depareToDraw = mutableListOf<DepareGeom>()
            val landToDraw = mutableListOf<FillGeom>()
            collections.forEach { fc ->
                fc.features.forEach { feature ->
                    val geometries: List<List<List<Double>>> = when (val g = feature.geometry) {
                        is Polygon -> g.coordinates
                        is MultiPolygon -> g.coordinates.flatten()
                        else -> return@forEach
                    }
                    if (!Lod.isVisible(feature.properties, scale)) return@forEach
                    if (!geometryVisibleOnScreen(feature.geometry, viewport, paddingPx = 32f)) return@forEach
                    if (fc.name == "DEPARE") {
                        val col = depthFillColor(feature)
                        val mean = depthMean(feature)
                        depareToDraw += DepareGeom(mean, col, geometries)
                    } else if (fc.name == "LNDARE") {
                        landToDraw += FillGeom(palette.landArea, geometries)
                    } else {
                        val fillColor: Color = when (fc.name) {
                            "SBDARE" -> palette.seabedArea
                            "CTNARE" -> palette.cautionArea
                            else -> Color.Transparent
                        }
                        if (fillColor.alpha == 0f) return@forEach
                        geometries.forEach { ring ->
                            val path = Path().apply { fillType = PathFillType.EvenOdd }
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
            }
            // Paint DEPARE deepest -> shallowest to ensure shallow overlays deep
            depareToDraw.sortedByDescending { it.meanDepth }.forEach { item ->
                item.rings.forEach { ring ->
                    val path = Path().apply { fillType = PathFillType.EvenOdd }
                    ring.firstOrNull()?.let { first ->
                        val (sx, sy) = viewport.geoToScreen(first[0], first[1])
                        path.moveTo(sx, sy)
                    }
                    ring.drop(1).forEach { coord ->
                        val (sx, sy) = viewport.geoToScreen(coord[0], coord[1])
                        path.lineTo(sx, sy)
                    }
                    path.close()
                    drawPath(path = path, color = item.color, style = Fill)
                }
            }

            // Finally draw land on top
            landToDraw.forEach { item ->
                item.rings.forEach { ring ->
                    val path = Path().apply { fillType = PathFillType.EvenOdd }
                    ring.firstOrNull()?.let { first ->
                        val (sx, sy) = viewport.geoToScreen(first[0], first[1])
                        path.moveTo(sx, sy)
                    }
                    ring.drop(1).forEach { coord ->
                        val (sx, sy) = viewport.geoToScreen(coord[0], coord[1])
                        path.lineTo(sx, sy)
                    }
                    path.close()
                    drawPath(path = path, color = item.color, style = Fill)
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
                    if (!geometryVisibleOnScreen(feature.geometry, viewport, paddingPx = 16f)) return@forEach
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
                    // quick reject when all points are offscreen
                    if (points.none { p ->
                            val (sx, sy) = viewport.geoToScreen(p[0], p[1])
                            sx >= -16 && sy >= -16 && sx <= viewport.widthPx + 16 && sy <= viewport.heightPx + 16
                        }) return@forEach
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
                        // Zoom-adaptive grid clustering: keep shallowest per cell
                        data class DepthLabel(val sx: Float, val sy: Float, val meters: Double, val textStr: String)
                        val cellSize = adaptiveCellSize(viewport.zoom, base = 48f, min = 12f, max = 96f)
                        val bestByCell = mutableMapOf<Long, DepthLabel>()
                        points.forEachIndexed { idx, c ->
                            val zFromCoord: Double? = if (c.size >= 3) c[2] else null
                            val value = zFromCoord ?: when {
                                values == null -> null
                                values.size == 1 -> values[0]
                                idx < values.size -> values[idx]
                                else -> null
                            }
                            if (value != null) {
                                val (sx, sy) = viewport.geoToScreen(c[0], c[1])
                                val key = gridKey(sx, sy, cellSize)
                                val existing = bestByCell[key]
                                // choose the most shallow (minimum) value
                                if (existing == null || value < existing.meters) {
                                    val lbl = formatDepth(value)
                                    bestByCell[key] = DepthLabel(sx, sy, value, lbl)
                                }
                            }
                        }
                        // Budget: cap by screen area to avoid overload
                        val screenArea = viewport.widthPx * viewport.heightPx
                        val budget = (screenArea / (150f * 150f)).toInt().coerceIn(80, 800)
                        bestByCell.values.sortedBy { it.meters }.take(budget).forEach { lbl ->
                            val layout = layoutCache.getOrPut(lbl.textStr) { text.measure(AnnotatedString(lbl.textStr), style) }
                            val topLeft = Offset(lbl.sx - layout.size.width / 2f, lbl.sy - layout.size.height / 2f)
                            drawText(layout, color = Color.White, topLeft = topLeft + Offset(1f, 1f))
                            drawText(layout, color = style.color, topLeft = topLeft)
                        }
                    } else {
                        points.forEach { c ->
                            val (sx, sy) = viewport.geoToScreen(c[0], c[1])
                            drawCircle(color = color, radius = 4f, center = Offset(sx, sy))
                        }
                    }
                }
            }

            // Names (OBJNAM)
            run {
                val labelStyle = TextStyle(
                    color = Color(0xFF0D0D0D),
                    fontSize = ((12.0 + (viewport.zoom - 8.0) * 0.9).coerceAtLeast(9.0)).sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
                val layoutCache = mutableMapOf<String, androidx.compose.ui.text.TextLayoutResult>()
                val cellSize = adaptiveCellSize(viewport.zoom, base = 140f, min = 32f, max = 260f)
                data class NameLabel(val name: String, val sx: Float, val sy: Float, val scamin: Int)
                val bestByCell = mutableMapOf<Long, NameLabel>()
                collections.forEach { fc ->
                    fc.features.forEach { feature ->
                        if (!Lod.isVisible(feature.properties, scale)) return@forEach
                        if (!geometryVisibleOnScreen(feature.geometry, viewport, paddingPx = 24f)) return@forEach
                        val name = firstString(feature.properties["OBJNAM"])?.trim()?.takeIf { it.isNotEmpty() }
                            ?: return@forEach
                        val pos = labelPosition(feature.geometry) ?: return@forEach
                        val (sx, sy) = viewport.geoToScreen(pos.first, pos.second)
                        val key = gridKey(sx, sy, cellSize)
                        val existing = bestByCell[key]
                        val scamin = intValue(feature.properties["SCAMIN"]) ?: Int.MAX_VALUE
                        // Prefer labels with smaller SCAMIN (more important), tie-break by longer name
                        if (existing == null || scamin < existing.scamin || (scamin == existing.scamin && name.length > existing.name.length)) {
                            bestByCell[key] = NameLabel(name, sx, sy, scamin)
                        }
                    }
                }
                val screenArea = viewport.widthPx * viewport.heightPx
                val budget = (screenArea / (260f * 260f)).toInt().coerceIn(40, 400)
                bestByCell.values.sortedWith(compareBy<NameLabel> { it.scamin }.thenByDescending { it.name.length })
                    .take(budget)
                    .forEach { lbl ->
                    val layout = layoutCache.getOrPut(lbl.name) { text.measure(AnnotatedString(lbl.name), labelStyle) }
                    val topLeft = Offset(lbl.sx - layout.size.width / 2f, lbl.sy - layout.size.height / 2f)
                    drawText(layout, color = Color.White, topLeft = topLeft + Offset(1f, 1f))
                    drawText(layout, color = labelStyle.color, topLeft = topLeft)
                }
            }
        }
    }

    private fun firstString(element: Any?): String? = when (element) {
        null -> null
        is String -> element
        is Number -> element.toString()
        is List<*> -> element.firstOrNull()?.let { firstString(it) }
        is Map<*, *> -> null
        else -> element.toString()
    }

    private fun formatDepth(meters: Double): String {
        val rounded = kotlin.math.round(meters * 10.0) / 10.0
        return if (kotlin.math.abs(rounded - rounded.toInt()) < 0.0001) {
            rounded.toInt().toString()
        } else {
            String.format("%.1f", rounded)
        }
    }

    private fun valueList(element: Any?): List<Double>? = when (element) {
        null -> null
        is Number -> listOf(element.toDouble())
        is String -> element.toDoubleOrNull()?.let { listOf(it) }
        is List<*> -> element.mapNotNull {
            when (it) {
                is Number -> it.toDouble()
                is String -> it.toDoubleOrNull()
                else -> null
            }
        }.takeIf { it.isNotEmpty() }
        else -> null
    }

    private fun intValue(value: Any?): Int? = when (value) {
        is Number -> value.toInt()
        is String -> value.toIntOrNull()
        else -> null
    }

    private fun depthFillColor(feature: Feature): Color {
        val shallow = depthSettings.shallowContourMeters
        val safety = depthSettings.safetyContourMeters
        val deep = depthSettings.deepContourMeters
        // DEPARE typically has DRVAL1 (lower bound) and DRVAL2 (upper bound)
        val drval1 = firstString(feature.properties["DRVAL1"])?.toDoubleOrNull()
        val drval2 = firstString(feature.properties["DRVAL2"])?.toDoubleOrNull()
        val lower = drval1 ?: 0.0
        val upper = drval2 ?: lower
        val mean = (lower + upper) / 2.0
        return when {
            mean <= shallow -> palette.depthShallow
            mean <= safety -> palette.depthSafe
            mean <= deep -> palette.depthDeeper
            else -> palette.depthDeepest
        }
    }

    private fun depthMean(feature: Feature): Double {
        val drval1 = firstString(feature.properties["DRVAL1"])?.toDoubleOrNull()
        val drval2 = firstString(feature.properties["DRVAL2"])?.toDoubleOrNull()
        val lower = drval1 ?: 0.0
        val upper = drval2 ?: lower
        return (lower + upper) / 2.0
    }

    private fun labelPosition(geometry: Geometry?): Pair<Double, Double>? = when (geometry) {
        is Point -> geometry.coordinates[0] to geometry.coordinates[1]
        is MultiPoint -> geometry.coordinates.firstOrNull()?.let { it[0] to it[1] }
        is LineString -> geometry.coordinates.midpointLonLat()
        is MultiLineString -> geometry.coordinates.flatten().midpointLonLat()
        is Polygon -> geometry.coordinates.firstOrNull()?.centroidLonLat()
        is MultiPolygon -> geometry.coordinates.firstOrNull()?.firstOrNull()?.centroidLonLat()
        else -> null
    }

    private fun List<List<Double>>.midpointLonLat(): Pair<Double, Double>? {
        if (isEmpty()) return null
        val idx = this.size / 2
        val c = this[idx]
        return c[0] to c[1]
    }

    private fun List<List<Double>>.centroidLonLat(): Pair<Double, Double>? {
        if (isEmpty()) return null
        var a = 0.0
        var cx = 0.0
        var cy = 0.0
        for (i in indices) {
            val (x0, y0) = this[i]
            val (x1, y1) = this[(i + 1) % size]
            val cross = x0 * y1 - x1 * y0
            a += cross
            cx += (x0 + x1) * cross
            cy += (y0 + y1) * cross
        }
        if (a == 0.0) return this.midpointLonLat()
        a *= 0.5
        cx /= (6.0 * a)
        cy /= (6.0 * a)
        return cx to cy
    }

    private fun gridKey(sx: Float, sy: Float, cell: Float): Long {
        val gx = kotlin.math.floor(sx / cell).toInt()
        val gy = kotlin.math.floor(sy / cell).toInt()
        return (gx.toLong() shl 32) or (gy.toLong() and 0xffffffff)
    }

    private fun adaptiveCellSize(zoom: Double, base: Float, min: Float, max: Float): Float {
        // Smaller cells when zoomed in, larger when zoomed out
        val factor = (2.0).pow(9.0 - zoom).toFloat() // at z=9 => 1x, z=13 => ~1/16, z=5 => ~16x
        return (base * factor).coerceIn(min, max)
    }

    private fun geometryVisibleOnScreen(geometry: Geometry?, viewport: Viewport, paddingPx: Float): Boolean {
        fun pointVisible(lon: Double, lat: Double): Boolean {
            val (sx, sy) = viewport.geoToScreen(lon, lat)
            return sx >= -paddingPx && sy >= -paddingPx && sx <= viewport.widthPx + paddingPx && sy <= viewport.heightPx + paddingPx
        }
        return when (geometry) {
            is Point -> pointVisible(geometry.coordinates[0], geometry.coordinates[1])
            is MultiPoint -> geometry.coordinates.any { pointVisible(it[0], it[1]) }
            is LineString -> geometry.coordinates.any { pointVisible(it[0], it[1]) }
            is MultiLineString -> geometry.coordinates.flatten().any { pointVisible(it[0], it[1]) }
            is Polygon -> geometry.coordinates.firstOrNull()?.any { pointVisible(it[0], it[1]) } ?: false
            is MultiPolygon -> geometry.coordinates.firstOrNull()?.firstOrNull()?.any { pointVisible(it[0], it[1]) } ?: false
            else -> true
        }
    }
}


