package de.ericz.worldclockv2.ui.map

import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.LatLng
import de.ericz.worldclockv2.time.subsolarPoint
import java.time.Instant
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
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
        /** By their diameter. */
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

    private fun level() = landMask.levelAt(viewer.drawnScale, level = 0).toFloat()

    private fun draw(sun: LatLng = this.sun, level: Float = level()) =
        Dots().also { painter.draw(it, viewer, sun, strip = null, Color.Blue, Color.White, level) }

    /** Moves the map so that [center] is in the middle, zoomed there by a mouse wheel. */
    private fun zoomTo(scale: Double, center: LatLng) {
        val place = viewer.projection.project(center)
        val viewport = viewer.viewport
        viewer.zoomByWheel(0.0, MapPoint(viewport.width / 2, viewport.height / 2))
        viewer.zoomTo(scale, viewport.width / 2 - scale * place.x, viewport.height / 2 - scale * place.y)
    }

    @Test
    fun `draws every dot on screen and few others`() {
        for (scale in listOf(1.0, 1.7, 2.9, 3.0, 5.0, 9.0, 12.0, 20.0)) {
            for (center in listOf(LatLng(15.0, 20.0), LatLng(52.0, 13.0), LatLng(84.0, 180.0))) {
                zoomTo(scale, center)
                val dots = draw()
                // In a corner of the map there may be none.
                val places = dots.places.values.singleOrNull().orEmpty()
                assertOnScreen("$scale at $center", landMask.levels[level().toInt()], places)
                assertTrue("${places.size} dots", places.size <= 9000)
                assertTrue("${dots.calls} calls", dots.calls <= 3)
            }
        }
    }

    private fun assertOnScreen(name: String, grid: LandGrid, places: List<Pair<Float, Float>>) {
        val radius = viewer.projection.dotDiameter(grid, viewer.drawnScale) / 2
        val visible = (0 until grid.rows).flatMap { row ->
            val y = viewer.projection.y(grid.latitudes[row])
            (0 until grid.columns).filter { grid.isLand(row, it) }.map { viewer.projection.x(grid.longitudes[it]) to y }
        }.filter { (x, y) ->
            viewer.x + (x + radius) * viewer.scale > 0 &&
                viewer.x + (x - radius) * viewer.scale < viewer.viewport.width &&
                viewer.y + (y + radius) * viewer.scale > 0 &&
                viewer.y + (y - radius) * viewer.scale < viewer.viewport.height
        }
        val drawn = places.map { (x, y) -> rounded(x) to rounded(y) }.toSet()
        for ((x, y) in visible) assertTrue("$name: $x, $y", rounded(x.toFloat()) to rounded(y.toFloat()) in drawn)
        assertEquals("each once", places.size, places.toSet().size)
        val spare = 2 * viewer.projection.size.width / grid.columns * viewer.scale
        for ((x, y) in places) {
            assertTrue("not beside the screen", viewer.x + x * viewer.scale in -spare..viewer.viewport.width + spare)
            assertTrue("nor above it", viewer.y + y * viewer.scale in -spare..viewer.viewport.height + spare)
        }
    }

    /** Cells are at least three quarters of a pixel apart. */
    private fun rounded(place: Float) = (place * 4).roundToInt()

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
            for ((level, name) in listOf("coarse", "fine").withIndex()) {
                // The finer grid would have all its dots on screen, which is never drawn.
                if (level > landMask.finestAt(scale)) continue
                val dots = draw(level = level.toFloat())
                assertEquals("$scale", setOf(Paint.Cap.ROUND), dots.caps)
                val whole = expected.getValue(name).doubles()[index]
                assertEquals("$name at $scale", whole, dots.places.keys.single().toDouble(), 1e-6)
            }
        }
    }

    @Test
    fun `each dot splits into those of the next grid in its cell`() {
        for ((level, scale) in listOf(0 to 3.0, 1 to 9.0)) {
            zoomTo(scale, LatLng(50.0, 10.0))
            val before = draw(level = level.toFloat()).places
            val after = draw(level = level + 1f).places

            // The dots on the coast that no coarser dot stands for are not there yet.
            val start = draw(level = level + 0.001f).places
            assertEquals("as big as before", before.keys.single(), start.keys.single(), 0.001f)
            assertSamePlaces(before, start)

            // In the middle of the screen, where the wave starts from, it is over sooner.
            val end = draw(level = level + 0.95f).places
            assertEquals("as big as after it", after.keys.single(), end.keys.single(), 0.001f)
            assertSamePlaces(after, end)
            val count = after.values.single().count(::isOnScreen)
            assertEquals("no dot is missing and none too much", count, end.values.single().count(::isOnScreen))
        }
    }

    private fun assertSamePlaces(
        expected: Map<Float, List<Pair<Float, Float>>>,
        actual: Map<Float, List<Pair<Float, Float>>>,
    ) {
        fun places(dots: Map<Float, List<Pair<Float, Float>>>) =
            dots.values.flatten().filter(::isOnScreen).map { (x, y) -> rounded(x) to rounded(y) }.toSet()
        // At the edge of two steps the same place can be rounded both ways.
        fun Set<Pair<Int, Int>>.hasNear(place: Pair<Int, Int>) = (-1..1).any { dx ->
            (-1..1).any { dy -> place.first + dx to place.second + dy in this }
        }
        val (one, other) = places(expected) to places(actual)
        assertTrue(one.isNotEmpty())
        assertEquals(emptyList<Pair<Int, Int>>(), one.filterNot(other::hasNear))
        assertEquals(emptyList<Pair<Int, Int>>(), other.filterNot(one::hasNear))
    }

    private fun isOnScreen(place: Pair<Float, Float>): Boolean {
        val x = viewer.x + place.first * viewer.scale
        val y = viewer.y + place.second * viewer.scale
        return x in 0.0..viewer.viewport.width && y in 0.0..viewer.viewport.height
    }

    @Test
    fun `the dots split in a wave from where the map was zoomed`() {
        zoomTo(3.0, LatLng(22.0, 10.0))
        val diameters = listOf(0f, 1f).map { draw(level = it).places.keys.single() }
        val halfway = draw(level = 0.4f).places
        assertTrue("dots on their way: ${halfway.size}", halfway.size > 5)
        val middle = viewer.toMap(viewer.focus)
        fun distances(diameter: Float) =
            halfway.getValue(diameter).filter(::isOnScreen).map { (x, y) -> hypot(x - middle.x, y - middle.y) }
        // Those that come out of the sea are smaller still.
        val small = halfway.keys.first { abs(it - diameters[1]) < 0.001f }
        val arrived = distances(small)
        val waiting = distances(halfway.keys.filter { distances(it).isNotEmpty() }.max())
        assertTrue("those far away wait", arrived.average() * 2 < waiting.average())
        assertTrue("the closest one is on its way", arrived.min() < 2 * viewer.projection.size.width / COARSE_COLUMNS)
    }

    @Test
    fun `dots on top of each other are not darker while they split`() {
        zoomTo(3.0, LatLng(15.0, 20.0))
        val colors = mutableSetOf<Int>()
        val canvas = object : Canvas() {
            override fun drawPoints(points: FloatArray, offset: Int, count: Int, paint: Paint) {
                colors += paint.color
            }
        }
        painter.draw(canvas, viewer, sun, strip = null, Color.Blue, Color.White, level = 0.5f)
        val shades = listOf(0.5f, 0.3f, 0.14f).map { Color.Blue.copy(alpha = it).compositeOver(Color.White).toArgb() }
        assertTrue("$colors", colors.isNotEmpty() && shades.containsAll(colors))
    }

    @Test
    fun `uses the same arrays for every frame`() {
        zoomTo(4.0, LatLng(15.0, 20.0))
        val before = draw()
        val kept = before.arrays.first().copyOf()
        zoomTo(4.1, LatLng(15.5, 20.5))
        val after = draw()
        assertSame(before.arrays.first(), after.arrays.first())

        zoomTo(4.0, LatLng(15.0, 20.0))
        assertTrue("the same again", kept.contentEquals(draw().arrays.first()))
        draw(sun = LatLng(-sun.latitude, sun.longitude + 90))
        assertTrue("the sun moved on", !kept.contentEquals(after.arrays.first()))
    }
}
