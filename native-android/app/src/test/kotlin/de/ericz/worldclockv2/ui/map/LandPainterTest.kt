package de.ericz.worldclockv2.ui.map

import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.LatLng
import de.ericz.worldclockv2.time.subsolarPoint
import java.time.Instant
import kotlin.math.pow
import kotlin.math.sqrt
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the land takes of a frame while the map moves. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LandPainterTest {
    private val sun = subsolarPoint(Instant.parse("2026-10-03T16:40:00Z"))
    private val painter = LandPainter(landMask)

    /** A phone. */
    private val viewer = MapViewer().apply { resize(MapSize(411.0, 840.0), LatLng(20.0, 20.0)) }

    /** The dots that are handed over, as long as nothing else is drawn. */
    private class Dots : Canvas() {
        /** By their diameter, which tells the grids apart; those of the coarse one come first. */
        val places = mutableMapOf<Float, MutableList<Pair<Float, Float>>>()
        val arrays = mutableListOf<FloatArray>()
        val caps = mutableSetOf<Paint.Cap>()
        var calls = 0

        override fun drawPoints(points: FloatArray, offset: Int, count: Int, paint: Paint) {
            calls++
            arrays += points
            caps += paint.strokeCap
            val places = places.getOrPut(paint.strokeWidth) { mutableListOf() }
            for (i in offset until offset + count step 2) places += points[i] to points[i + 1]
        }
    }

    private fun draw(sun: LatLng = this.sun) =
        Dots().also { painter.draw(it, viewer, sun, strip = null, Color.Blue) }

    /** Moves the map so that [center] is in the middle. */
    private fun zoomTo(scale: Double, center: LatLng) {
        val place = viewer.projection.project(center)
        val viewport = viewer.viewport
        viewer.zoomTo(scale, viewport.width / 2 - scale * place.x, viewport.height / 2 - scale * place.y)
    }

    /** The grids drawn at the zoom level of the map with their shares. */
    private fun grids(): List<Pair<LandGrid, Double>> {
        val fine = fineLandShare(viewer.drawnScale)
        return listOf(landMask.coarse to 1 - fine, landMask.fine to fine).filter { (_, share) -> share > 0 }
    }

    @Test
    fun `draws every dot on screen and few others`() {
        for (scale in listOf(1.0, 1.7, 2.2, 3.0, 5.0, 10.0, 20.0)) {
            for (center in listOf(LatLng(15.0, 20.0), LatLng(52.0, 13.0), LatLng(84.0, 180.0))) {
                zoomTo(scale, center)
                val dots = draw()
                for ((grid, share) in grids()) {
                    val diameter = viewer.projection.dotDiameter(grid, viewer.drawnScale) * sqrt(share)
                    // In a corner of the map there may be none.
                    val places = dots.places[diameter.toFloat()].orEmpty()
                    assertOnScreen("$scale at $center", grid, places)
                }
                val count = dots.places.values.sumOf { it.size }
                // The most while the fine grid takes over, when that one is far out and the other still there.
                val (mostDots, mostCalls) = if (grids().size == 2) 15_000 to 90 else 9000 to 45
                assertTrue("$count dots", count <= mostDots)
                assertTrue("${dots.calls} calls", dots.calls <= mostCalls)
            }
        }
    }

    private fun assertOnScreen(name: String, grid: LandGrid, places: List<Pair<Float, Float>>) {
        val radius = viewer.projection.dotDiameter(grid, viewer.drawnScale) / 2
        val visible = (0 until grid.size).map { cell ->
            val x = viewer.projection.x(grid.longitudes[grid.cellColumns[cell].toInt()])
            val y = viewer.projection.y(grid.latitudes[grid.cellRows[cell].toInt()])
            x to y
        }.filter { (x, y) ->
            viewer.x + (x + radius) * viewer.scale > 0 &&
                viewer.x + (x - radius) * viewer.scale < viewer.viewport.width &&
                viewer.y + (y + radius) * viewer.scale > 0 &&
                viewer.y + (y - radius) * viewer.scale < viewer.viewport.height
        }.map { (x, y) -> x.toFloat() to y.toFloat() }

        assertTrue(name, places.containsAll(visible))
        assertEquals("each once", places.size, places.toSet().size)
        val spare = 3 * radius * viewer.scale
        val band = viewer.projection.size.height / grid.rows * grid.rowsPerBand * viewer.scale
        for ((x, y) in places) {
            val onScreenX = viewer.x + x * viewer.scale
            val onScreenY = viewer.y + y * viewer.scale
            assertTrue("not beside the screen", onScreenX in -spare..viewer.viewport.width + spare)
            assertTrue("a band around it at most", onScreenY in -band..viewer.viewport.height + band)
        }
    }

    @Test
    fun `dots are round and as big as in Dart at every zoom level`() {
        val expected = mapReference("map_geometry").getValue("projection").objects
            .first { it.getValue("size").doubles() == listOf(2000.0, 800.0) }
            .getValue("dots").jsonObject
        viewer.resize(MapSize(400.0, 800.0), LatLng(20.0, 20.0))
        for ((index, scale) in mapReference("map_cities").getValue("scales").doubles().withIndex()) {
            // From far away, as the map is only drawn anew for another step of the zoom.
            zoomTo(10.0, LatLng(15.0, 20.0))
            zoomTo(scale, LatLng(15.0, 20.0))
            val dots = draw()
            assertEquals("$scale", setOf(Paint.Cap.ROUND), dots.caps)
            assertEquals("$scale", grids().size, dots.places.size)
            for ((gridAndShare, diameter) in grids().zip(dots.places.keys)) {
                val (grid, share) = gridAndShare
                val whole = expected.getValue(if (grid === landMask.coarse) "coarse" else "fine").doubles()[index]
                assertEquals("$scale", whole * sqrt(share), diameter.toDouble(), 1e-6)
            }
        }
    }

    /** At 3x three times as much of the land was covered at once. */
    @Test
    fun `the land does not change at once when the fine grid takes over`() {
        val covered = (20..40).map { it * 0.1 }.map { scale ->
            zoomTo(scale, LatLng(15.0, 20.0))
            val area = draw().places.entries.sumOf { (diameter, places) -> places.size * diameter.toDouble().pow(2) }
            scale to area * scale.pow(2)
        }
        for ((last, next) in covered.zipWithNext()) {
            assertEquals("${next.first}", 1.0, next.second / last.second, 0.15)
        }
    }

    @Test
    fun `keeps the dots while the map moves`() {
        zoomTo(4.0, LatLng(15.0, 20.0))
        val before = draw()
        zoomTo(4.5, LatLng(16.0, 21.0))
        val after = draw()
        assertSame(before.arrays.first(), after.arrays.first())
        val kept = before.arrays.first().copyOf()
        assertTrue("moved, not calculated again", kept.contentEquals(draw().arrays.first()))

        draw(sun = LatLng(-sun.latitude, sun.longitude + 90))
        assertTrue("the sun moved on", !kept.contentEquals(after.arrays.first()))
    }
}
