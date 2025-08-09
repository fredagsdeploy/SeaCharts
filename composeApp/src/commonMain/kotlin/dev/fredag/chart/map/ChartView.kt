package dev.fredag.chart.map

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import kotlin.math.ln
import kotlin.math.pow
import androidx.compose.ui.text.rememberTextMeasurer

data class ChartState(
    val renderer: SimpleRenderer = SimpleRenderer(S52DayPalette.value),
    val collections: MutableState<List<FeatureCollection>> = mutableStateOf(emptyList()),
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

    Canvas(modifier = modifier
        .onSizeChanged { canvasSize = it }
        .pointerInput(Unit) {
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
        .pointerInput(Unit) {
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
        .pointerInput(Unit) {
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
        state.renderer.render(this, vp, state.collections.value, textMeasurer)
    }
}


