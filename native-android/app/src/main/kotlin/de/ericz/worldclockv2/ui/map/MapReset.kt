package de.ericz.worldclockv2.ui.map

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import de.ericz.worldclockv2.model.LatLng
import de.ericz.worldclockv2.ui.theme.easeOutCubic
import kotlin.math.min

/** How long the map takes back to its first view, in milliseconds. */
private const val RESET_MILLIS = 260

/**
 * Zooms out and brings [center] back to the middle, as far as the edges of the map allow and also when its
 * size changes later. It ends at once when a finger or anything else moves the map meanwhile.
 */
suspend fun WorldMapState.resetView(center: LatLng) {
    if (viewer.isHeld || viewer.viewport.width == 0.0) return
    // As if a finger stopped it, should it still be moving.
    viewer.startGesture(MapPoint(0.0, 0.0))
    viewer.endGesture(0.0, 0.0, 0.0)

    val place = viewer.projection.project(center)
    val end = View(
        scale = 1.0,
        x = offset(place.x, viewer.viewport.width, viewer.projection.size.width),
        y = offset(place.y, viewer.viewport.height, viewer.projection.size.height),
    )
    val start = viewer.view()
    var shown = start
    var isUndisturbed = true
    animate(0f, 1f, animationSpec = tween(RESET_MILLIS, easing = easeOutCubic)) { done, _ ->
        isUndisturbed = isUndisturbed && !viewer.isHeld && viewer.view() == shown
        if (!isUndisturbed) return@animate
        fun between(from: Double, to: Double) = from * (1 - done) + to * done
        viewer.zoomTo(between(start.scale, end.scale), between(start.x, end.x), between(start.y, end.y))
        shown = viewer.view()
    }
    if (isUndisturbed) viewer.aimAt(center)
}

private data class View(val scale: Double, val x: Double, val y: Double)

private fun MapViewer.view() = View(scale, x, y)

/** Where the map begins with this [place] in the middle of the screen, or as close as its edges allow. */
private fun offset(place: Double, screen: Double, map: Double) =
    (screen / 2 - place).coerceIn(min(0.0, screen - map), 0.0)
