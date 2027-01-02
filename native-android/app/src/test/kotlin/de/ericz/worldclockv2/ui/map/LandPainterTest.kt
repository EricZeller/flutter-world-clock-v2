package de.ericz.worldclockv2.ui.map

import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.LatLng
import de.ericz.worldclockv2.time.subsolarPoint
import java.time.Instant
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
        val places = mutableListOf<Pair<Float, Float>>()
        val arrays = mutableListOf<FloatArray>()
        val widths = mutableSetOf<Float>()
        val caps = mutableSetOf<Paint.Cap>()
        var calls = 0

        override fun drawPoints(points: FloatArray, offset: Int, count: Int, paint: Paint) {
            calls++
            arrays += points
            widths += paint.strokeWidth
            caps += paint.strokeCap
            for (i in offset until offset + count step 2) places += points[i] to points[i + 1]
        }
    }

    private fun draw(sun: LatLng = this.sun) =
        Dots().also { painter.draw(it, viewer, sun, strip = null, Color.Blue, Color.Red) }

    /** Moves the map so that [center] is in the middle. */
    private fun zoomTo(scale: Double, center: LatLng) {
        val place = viewer.projection.project(center)
        val viewport = viewer.viewport
        viewer.zoomTo(scale, viewport.width / 2 - scale * place.x, viewport.height / 2 - scale * place.y)
    }

    @Test
    fun `draws every dot on screen and few others`() {
        for (scale in listOf(1.0, 1.7, 3.0, 5.0, 10.0, 20.0)) {
            for (center in listOf(LatLng(15.0, 20.0), LatLng(52.0, 13.0), LatLng(84.0, 180.0))) {
                zoomTo(scale, center)
                val grid = landMask.at(viewer.drawnScale)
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

                val dots = draw()
                assertTrue("$scale at $center", dots.places.containsAll(visible))
                assertEquals("each once", dots.places.size, dots.places.toSet().size)
                val spare = 3 * radius * viewer.scale
                val band = viewer.projection.size.height / grid.rows * grid.rowsPerBand * viewer.scale
                for ((x, y) in dots.places) {
                    val onScreenX = viewer.x + x * viewer.scale
                    val onScreenY = viewer.y + y * viewer.scale
                    assertTrue("not beside the screen", onScreenX in -spare..viewer.viewport.width + spare)
                    assertTrue("a band around it at most", onScreenY in -band..viewer.viewport.height + band)
                }
                assertTrue("${dots.places.size} dots", dots.places.size <= 9000)
                assertTrue("${dots.calls} calls", dots.calls <= 45)
            }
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
            val grid = if (scale < 3) "coarse" else "fine"
            assertEquals("$scale", setOf(Paint.Cap.ROUND), dots.caps)
            assertEquals(
                "$scale",
                expected.getValue(grid).doubles()[index],
                dots.widths.single().toDouble(),
                1e-6,
            )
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
