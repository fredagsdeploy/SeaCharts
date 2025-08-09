package dev.fredag.chart.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import kotlin.math.ln
import kotlin.math.pow
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing

data class ChartState(
    val renderer: SimpleRenderer = SimpleRenderer(S52DayPalette.value),
    val collections: MutableState<List<FeatureCollection>> = mutableStateOf(emptyList()),
    val indices: MutableState<Map<String, LayerIndex>> = mutableStateOf(emptyMap()),
    val viewport: MutableState<Viewport> = mutableStateOf(
        Viewport(centerLon = 12.9, centerLat = 58.6, zoom = 9.5, widthPx = 0f, heightPx = 0f)
    )
)

@OptIn(ExperimentalResourceApi::class)
@Composable
fun ChartView(modifier: Modifier = Modifier) {
    val state = remember { ChartState() }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var fitted by remember { mutableStateOf(false) }
    val textMeasurer = rememberTextMeasurer()

    // Load all layers from resources (bundled charts)
    LaunchedEffect(Unit) {
        suspend fun readFirstExisting(vararg paths: String): String? {
            for (p in paths) {
                val res = runCatching { readResourceText(p) }
                if (res.isSuccess) return res.getOrNull()
            }
            return null
        }

        val indexText = readFirstExisting("charts/charts-index.txt", "charts-index.txt")
        val names: List<String> = indexText?.lines()?.filter { it.isNotBlank() } ?: emptyList()
        val collections = names.mapNotNull { name ->
            val text = readFirstExisting("charts/$name", name)
            if (text == null) {
                println("Chart resource missing: $name")
                null
            } else {
                runCatching { ChartProvider.parseFeatureCollection(text) }
                    .onFailure { println("Failed to parse $name: ${it.message}") }
                    .getOrNull()
            }
        }
        println("Loaded collections: ${collections.size}")
        state.collections.value = collections
        // Build simple grid indices per layer
        val idx = collections.associate { fc -> fc.name.orEmpty() to LayerIndex(fc.name.orEmpty(), fc.features) }
        state.indices.value = idx
        fitted = false
    }

    // Fit to bounds when data and size available (first time)
    LaunchedEffect(state.collections.value, canvasSize.width, canvasSize.height) {
        val cols = state.collections.value
        if (!fitted && cols.isNotEmpty() && canvasSize.width > 0 && canvasSize.height > 0) {
            val bbox = computeBounds(cols)
            if (bbox != null) {
                val (minLon, minLat, maxLon, maxLat) = bbox
                val target = computeFitViewport(
                    minLon, minLat, maxLon, maxLat,
                    canvasSize.width.toFloat(), canvasSize.height.toFloat(),
                    paddingPx = 24f
                )
                state.viewport.value = state.viewport.value.copy(
                    centerLon = target.first,
                    centerLat = target.second,
                    zoom = target.third,
                    widthPx = canvasSize.width.toFloat(),
                    heightPx = canvasSize.height.toFloat()
                )
                fitted = true
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
    Canvas(modifier = Modifier
        .fillMaxSize()
        .onSizeChanged { canvasSize = it }
        .pointerInput("transform") {
        detectTransformGestures { centroid, pan, zoomChange, _ ->
            val current = state.viewport.value
            val vp = current.copy()
            // Convert centroid to world before zoom
            val (worldXBefore, worldYBefore) = vp.screenToWorld(centroid.x, centroid.y)
            // Zoom as additive in zoom levels (scale = 2^delta)
            val deltaZoom = (ln(zoomChange.toDouble()) / ln(2.0)).toFloat()
            val newZoom = (current.zoom + deltaZoom).coerceIn(2.0, 18.0)
            val ratio = 2.0.pow(newZoom - current.zoom)
            val worldXAfter = worldXBefore * ratio
            val worldYAfter = worldYBefore * ratio
            // Center such that centroid stays anchored, then apply pan
            var centerWorldX = worldXAfter - (centroid.x - vp.widthPx / 2.0f)
            var centerWorldY = worldYAfter - (centroid.y - vp.heightPx / 2.0f)
            centerWorldX -= pan.x
            centerWorldY -= pan.y

            val newCenterLon = WebMercatorProjection.worldXToLongitude(centerWorldX, newZoom)
            val newCenterLat = WebMercatorProjection.worldYToLatitude(centerWorldY, newZoom)

            state.viewport.value = current.copy(
                centerLon = newCenterLon,
                centerLat = newCenterLat,
                zoom = newZoom
            )
        }
    }
        .pointerInput("scroll") {
            // Mouse wheel zoom (desktop) and general scroll-based zoom
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    val scroll = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                    if (scroll != 0f) {
                        val current = state.viewport.value
                        val deltaZoom = (-scroll / 300.0)
                        val newZoom = (current.zoom + deltaZoom).coerceIn(2.0, 18.0)
                        val mousePos = event.changes.first().position
                        val vp = current.copy()
                        val (worldXBefore, worldYBefore) = vp.screenToWorld(mousePos.x, mousePos.y)
                        val ratio = 2.0.pow(newZoom - current.zoom)
                        val worldXAfter = worldXBefore * ratio
                        val worldYAfter = worldYBefore * ratio
                        val centerWorldX = worldXAfter - (mousePos.x - vp.widthPx / 2.0f)
                        val centerWorldY = worldYAfter - (mousePos.y - vp.heightPx / 2.0f)
                        state.viewport.value = current.copy(
                            centerLon = WebMercatorProjection.worldXToLongitude(centerWorldX, newZoom),
                            centerLat = WebMercatorProjection.worldYToLatitude(centerWorldY, newZoom),
                            zoom = newZoom
                        )
                    }
                }
            }
        }
        .pointerInput("doubleTap") {
            // Double-tap/click to zoom in at cursor
            detectTapGestures(onDoubleTap = { offset ->
                val current = state.viewport.value
                val vp = current.copy()
                val (worldXBefore, worldYBefore) = vp.screenToWorld(offset.x, offset.y)
                val newZoom = (current.zoom + 0.3).coerceIn(2.0, 18.0)
                val ratio = 2.0.pow(newZoom - current.zoom)
                val worldXAfter = worldXBefore * ratio
                val worldYAfter = worldYBefore * ratio
                val centerWorldX = worldXAfter - (offset.x - vp.widthPx / 2.0f)
                val centerWorldY = worldYAfter - (offset.y - vp.heightPx / 2.0f)
                state.viewport.value = current.copy(
                    centerLon = WebMercatorProjection.worldXToLongitude(centerWorldX, newZoom),
                    centerLat = WebMercatorProjection.worldYToLatitude(centerWorldY, newZoom),
                    zoom = newZoom
                )
            })
        }
    ) {
        val size: IntSize = IntSize(size.width.toInt(), size.height.toInt())
        val vp = state.viewport.value.copy(widthPx = size.width.toFloat(), heightPx = size.height.toFloat())
        // Query indices to get only visible features
        val idx = state.indices.value
        val (minLon, minLat) = vp.screenToGeo(0f, vp.heightPx)
        val (maxLon, maxLat) = vp.screenToGeo(vp.widthPx, 0f)
        val intersecting = state.collections.value.map { fc ->
            val layer = idx[fc.name.orEmpty()]
            if (layer != null) {
                val feats = layer.query(minLon.coerceAtMost(maxLon), minLat.coerceAtMost(maxLat), maxLon.coerceAtLeast(minLon), maxLat.coerceAtLeast(minLat))
                FeatureCollection(type = fc.type, name = fc.name, crs = fc.crs, features = feats)
            } else fc
        }
        state.renderer.render(this, vp, intersecting, textMeasurer)

    }

    // UI overlay respecting platform safe drawing insets
    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(12.dp)
    ) {
        ScaleBar(viewport = state.viewport.value, modifier = Modifier.align(Alignment.BottomStart))
    }
}
}

@Composable
private fun ScaleBar(viewport: Viewport, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    // Max width: min(25% of parent, 220px). We approximate using parent width passed down by constraints.
    Box(modifier = modifier) {
        // Use a reasonable fixed height for bar + label
        val barHeightDp = 20.dp
        val totalHeightDp = 32.dp
        // Width will be computed inside Canvas from its actual pixel size
        Canvas(modifier = Modifier.size(width = 220.dp, height = totalHeightDp)) {
            val metersPerPixel = (viewport.scaleDenominator() * 0.00028).toFloat()
            if (metersPerPixel.isNaN() || metersPerPixel <= 0f) return@Canvas
            val maxBarPx = (size.width * 0.95f).coerceAtMost(220f)
            val maxMeters = maxBarPx * metersPerPixel
            val niceMeters = niceLength(maxMeters)
            val barPx = (niceMeters / metersPerPixel)
            val barHeight = with(density) { barHeightDp.toPx() }
            val x0 = 0f
            val y0 = 0f
            drawRect(color = Color.White, topLeft = androidx.compose.ui.geometry.Offset(x0, y0), size = androidx.compose.ui.geometry.Size(barPx, barHeight))
            drawRect(color = Color.Black, topLeft = androidx.compose.ui.geometry.Offset(x0, y0), size = androidx.compose.ui.geometry.Size(barPx / 2f, barHeight))
            drawRect(color = Color.Black, topLeft = androidx.compose.ui.geometry.Offset(x0, y0), size = androidx.compose.ui.geometry.Size(barPx, 1f))
            drawRect(color = Color.Black, topLeft = androidx.compose.ui.geometry.Offset(x0, y0 + barHeight - 1f), size = androidx.compose.ui.geometry.Size(barPx, 1f))
            val label = if (niceMeters >= 1000f) {
                val km = niceMeters / 1000f
                if (km % 1f == 0f) "${km.toInt()} km" else String.format("%.1f km", km)
            } else {
                "${niceMeters.toInt()} m"
            }
            val style = TextStyle(color = Color.Black, fontSize = 12.sp, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium)
            val layout = measurer.measure(AnnotatedString(label), style)
            val tx = x0 + barPx / 2f - layout.size.width / 2f
            val ty = y0 + barHeight + 4f
            drawText(measurer, AnnotatedString(label), topLeft = androidx.compose.ui.geometry.Offset(tx, ty), style = style)
        }
    }
}

private fun niceLength(maxMeters: Float): Float {
        if (maxMeters <= 0f) return 0f
    val p = kotlin.math.floor(kotlin.math.log10(maxMeters.toDouble())).toInt()
    val pow10 = 10f.pow(p)
    val candidates = floatArrayOf(1f, 2f, 5f, 10f).map { it * pow10 }
    return candidates.filter { it <= maxMeters }.maxOrNull() ?: pow10
}
 