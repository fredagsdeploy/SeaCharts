package dev.fredag.chart.map

import android.content.ContentValues
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import mil.nga.geopackage.GeoPackage
import mil.nga.sf.Geometry
import java.text.DecimalFormat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow

data class DepareGeom(val meanDepth: Double, val color: Color, val geom: Geometry)

actual class SimpleRenderer actual constructor(
    private val palette: Palette,
    private val depthSettings: DepthSettings
) {

    val allDetailScaleMax = 9000.0
    private val TAG = "SeaCharts"

    private fun formatScaleDenominator(scaleDenominator: Double): String {
        val df = DecimalFormat("#,###")
        val rounded = kotlin.math.round(scaleDenominator).toLong()
        return "1:" + df.format(rounded)
    }

    private fun debugScaleStrings(viewport: Viewport): Pair<String, String> {
        val zoom = viewport.zoom
        val mppEq = 156543.03392804097 / (2.0).pow(zoom)
        val denomEq = mppEq / 0.00028
        val mppLat = mppEq * cos(viewport.centerLat * PI / 180.0)
        val denomLat = mppLat / 0.00028
        return formatScaleDenominator(denomEq) to formatScaleDenominator(denomLat)
    }

    private fun parseScales(props: ContentValues): Pair<Int?, Int?> {
        val smin = props.getAsString("SCAMIN")?.toIntOrNull()
        val smax = props.getAsString("SCAMAX")?.toIntOrNull()
        return smin to smax
    }

    actual fun render(
        drawScope: DrawScope,
        viewport: Viewport,
        dataSource: GeoPackage,
        text: androidx.compose.ui.text.TextMeasurer
    ) {

            val bbox = viewport.boundingBox()
            // Index managers are cached; first query builds them lazily
        val epsilon = Lod.epsilonForViewport(viewport, pixelTolerance = 1.0)
        // Z-order: water background -> polygons (caution etc.) -> lines (coastline) -> points (buoys, beacons)


        with(drawScope) {
            // Background water
            drawRect(palette.waterArea)
            val scale = viewport.scaleDenominator()

            val depareToDraw = mutableListOf<DepareGeom>()
            val depareRows = queryByBoundingBox(dataSource, "DEPARE", bbox, scale)
            Log.d(TAG, "DEPARE rows=${depareRows.size} bbox=[${bbox.minLongitude},${bbox.minLatitude},${bbox.maxLongitude},${bbox.maxLatitude}]")
            depareRows.forEach { deparea ->
                val map = deparea.toContentValues()
                val col = depthFillColor(map)
                val mean = depthMean(map)
                depareToDraw += DepareGeom(mean, col, deparea.geometryValue)
            }

            // Paint DEPARE deepest -> shallowest to ensure shallow overlays deep
            depareToDraw.sortedByDescending { it.meanDepth }.forEach { item ->
                when (item.geom) {
                    is mil.nga.sf.Polygon -> {
                        item.geom.rings.forEach { ring ->
                            val path = Path()
                            ring.points.firstOrNull()?.let { coord ->
                                val (sx, sy) = viewport.geoToScreen(coord.x, coord.y)
                                path.moveTo(sx, sy)
                            }
                            ring.points.drop(1).forEach { coord ->
                                val (sx, sy) = viewport.geoToScreen(coord.x, coord.y)
                                path.lineTo(sx, sy)
                            }
                            path.close()
                            drawPath(path = path, color = item.color, style = Fill)
                        }
                    }
                    else -> {
                        print(item.geom.geometryType)
                        assert(false)
                    }
                }
            }

            val landRows = queryByBoundingBox(dataSource, "LNDARE", bbox, scale)
            Log.d(TAG, "LNDARE rows=${landRows.size}")
            landRows.forEach { landArea ->
                val geom = landArea.geometryValue

                when (geom) {
                    is mil.nga.sf.Point -> {
                        if (scale > allDetailScaleMax) {
                            return@forEach
                        }
                        val (sx, sy) = viewport.geoToScreen(geom.x, geom.y)
                        drawCircle(radius = 4f, center = Offset(sx, sy), color = palette.black, style = Fill)
                    }
                    is mil.nga.sf.Polygon -> {
                        geom.rings.forEach { ring ->
                            val len = ring.numPoints()
                            if (len < 20 && scale > allDetailScaleMax) {
                                    return@forEach
                            }
                            val points = if (len > 200) {
                                // Derive epsilon from current viewport so at ~1:500 we preserve more detail
                                douglasPeucker(ring.points, epsilon)
                            } else {
                                ring.points
                            }
                            val path = Path()
                            points.firstOrNull()?.let { coord ->
                                val (sx, sy) = viewport.geoToScreen(coord.x, coord.y)
                                path.moveTo(sx, sy)
                            }
                            points.drop(1).forEach { coord ->
                                val (sx, sy) = viewport.geoToScreen(coord.x, coord.y)
                                path.lineTo(sx, sy)
                            }
                            path.close()
                            drawPath(path = path, color = palette.landArea, style = Fill)
                        }
                    }
                    else -> {
                        println(geom.geometryType)
                        assert(false)
                    }
                }
            }

            val (eqScaleStr, latScaleStr) = debugScaleStrings(viewport)
            Log.d(TAG, "scale=${formatScaleDenominator(scale)} (eq=$eqScaleStr, lat=$latScaleStr) epsilon=$epsilon zoom=${viewport.zoom}")


            if (scale <= allDetailScaleMax) {
                val coastRows = queryByBoundingBox(dataSource, "COALNE", bbox, scale)
                Log.d(TAG, "COALNE rows=${coastRows.size}")
                coastRows.forEach { coastLine ->
                    val line = coastLine.geometryValue
                    val map = coastLine.toContentValues()
                    val color = palette.coastline

                    when (line) {
                        is mil.nga.sf.LineString -> {
                            val lines = line.points

                            val path = Path()
                            lines.firstOrNull()?.let { coord ->
                                val (sx, sy) = viewport.geoToScreen(coord.x, coord.y)
                                path.moveTo(sx, sy)
                            }
                            lines.drop(1).forEach { coord ->
                                val (sx, sy) = viewport.geoToScreen(coord.x, coord.y)
                                path.lineTo(sx, sy)
                            }

                            drawPath(path = path, color = color, style = Stroke(width = 2f))
                        }
                        else -> {
                            println(line.geometryType)
                            assert(false)
                        }
                    }
                }
            }

            // Lines


            val recommendedTracks = queryByBoundingBox(dataSource, "RECTRC", bbox, scale)

            recommendedTracks.forEach { track ->
                val line = track.geometryValue
                when (line) {
                    is mil.nga.sf.LineString -> {
                        val lines = line.points
                        val path = Path()
                        lines.firstOrNull()?.let { coord ->
                            val (sx, sy) = viewport.geoToScreen(coord.x, coord.y)
                            path.moveTo(sx, sy)
                        }
                        lines.drop(1).forEach { coord ->
                            val (sx, sy) = viewport.geoToScreen(coord.x, coord.y)
                            path.lineTo(sx, sy)
                        }
                        drawPath(path = path, color = palette.trackBlack, style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))))
                    }
                    else -> {
                        println(line.geometryType)
                        assert(false)
                    }
                }
            }

            /*
                        collections.forEach { fc ->
                            fc.features.forEach { feature ->
                                val lines: List<List<Double>> = when (val g = feature.geometry) {
                                    is SFLineString -> sfLinePoints(g).map { listOf(sfPointX(it), sfPointY(it)) }
                                    is SFMultiLineString -> sfMultiLineStrings(g).flatMap { ls -> sfLinePoints(ls).map { listOf(sfPointX(it), sfPointY(it)) } }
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
            */

            val buoyRows = queryByBoundingBox(dataSource, "BOYLAT", bbox, scale)
            Log.d(TAG, "BOYLAT rows=${buoyRows.size}")
            buoyRows.forEach { buoy ->
                val geom = buoy.getGeometryValue()
                val map = buoy.toContentValues()

                val color =  when (map.getAsString("CATLAM")) {
                    // IALA A: 1=Port (red), 2=Starboard (green)
                    "1" -> palette.buoyRed
                    "2" -> palette.buoyGreen
                    else -> palette.navAidMagenta
                }
                if (geom is mil.nga.sf.Point) {
                    val (sx, sy) = viewport.geoToScreen(geom.x, geom.y)
                    drawCircle(color = color, radius = 4f, center = Offset(sx, sy))
                }
            }

            // Points
            /*
                        collections.forEach { fc ->
                            fc.features.forEach { feature ->
                                val points: List<List<Double>> = when (val g = feature.geometry) {
                                    is SFPoint -> listOf(listOf(sfPointX(g), sfPointY(g)))
                                    is SFMultiPoint -> sfMultiPointPoints(g).map { listOf(sfPointX(it), sfPointY(it)) }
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
            */

            // Names (OBJNAM)
            /*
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
            */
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

    private fun depthFillColor(feature: ContentValues): Color {
        val shallow = depthSettings.shallowContourMeters
        val safety = depthSettings.safetyContourMeters
        val deep = depthSettings.deepContourMeters
        // DEPARE typically has DRVAL1 (lower bound) and DRVAL2 (upper bound)
        val drval1 = firstString(feature["DRVAL1"])?.toDoubleOrNull()
        val drval2 = firstString(feature["DRVAL2"])?.toDoubleOrNull()
        val lower = drval1 ?: 0.0
        
        return when {
            lower <= shallow -> palette.depthShallow
            lower <= safety -> palette.depthSafe
            lower <= deep -> palette.depthDeeper
            else -> palette.depthDeepest
        }
    }

    private fun depthMean(feature: ContentValues): Double {
        val drval1 = firstString(feature["DRVAL1"])?.toDoubleOrNull()
        val drval2 = firstString(feature["DRVAL2"])?.toDoubleOrNull()
        val lower = drval1 ?: 0.0
        val upper = drval2 ?: lower
        return (lower + upper) / 2.0
    }

    /*

    private fun labelPosition(geometry: SFGeometry?): Pair<Double, Double>? = when (geometry) {
        is SFPoint -> sfPointX(geometry) to sfPointY(geometry)
        is SFMultiPoint -> sfMultiPointPoints(geometry).firstOrNull()?.let { sfPointX(it) to sfPointY(it) }
        is SFLineString -> sfLinePoints(geometry).map { listOf(sfPointX(it), sfPointY(it)) }.midpointLonLat()
        is SFMultiLineString -> sfMultiLineStrings(geometry).flatMap { ls -> sfLinePoints(ls).map { p -> listOf(sfPointX(p), sfPointY(p)) } }.midpointLonLat()
        is SFPolygon -> sfPolygonRings(geometry).firstOrNull()?.let { ring -> sfLinePoints(ring).map { listOf(sfPointX(it), sfPointY(it)) } }?.centroidLonLat()
        is SFMultiPolygon -> sfMultiPolygonPolygons(geometry).firstOrNull()?.let { poly -> sfPolygonRings(poly).firstOrNull()?.let { ring -> sfLinePoints(ring).map { listOf(sfPointX(it), sfPointY(it)) } } }?.centroidLonLat()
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
    }*/
}
