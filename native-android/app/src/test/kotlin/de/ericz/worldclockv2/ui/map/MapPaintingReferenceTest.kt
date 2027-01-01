package de.ericz.worldclockv2.ui.map

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.time.subsolarPoint
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the map draws against what the painters of the Flutter app draw. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MapPaintingReferenceTest {
    @Test
    fun `draws the dots of Dart by day and night, in and outside of the strip`() {
        val nearest = NearestCities(bundledCities)
        for (entry in mapReference("map_land").getValue("land").objects) {
            val (mapWidth, height) = entry.getValue("size").doubles()
            val scale = entry.number("scale")
            val now = Instant.parse(entry.text("now"))
            val strip = entry.text("tapped")?.let { name ->
                nearest.stripOf(bundledCity(name), timeZones, now)
            }
            val viewer = MapViewer()
            viewer.resize(MapSize(mapWidth, height), cityPosition(City.Berlin))
            val painter = LandPainter(landMask)
            val expected = entry.getValue("dots").landDots()
            // Where Dart draws two grids, one over the other, here the dots of one split into those of the other.
            for ((level, width) in expected.keys.map { it.second }.distinct().sortedDescending().withIndex()) {
                val drawn = mutableMapOf<Int, MutableSet<Pair<Float, Float>>>()
                val widths = mutableSetOf<Int>()
                // Zoomed in, only a part of the land is on screen and drawn.
                for (left in listOf(0.0, 0.5, 1.0)) {
                    for (top in listOf(0.0, 0.5, 1.0)) {
                        viewer.zoomTo(scale, left * (1 - scale) * mapWidth, top * (1 - scale) * height)
                        val sketch = Sketch()
                        painter.draw(sketch, viewer, subsolarPoint(now), strip, landColor, Color.White, level.toFloat())
                        for (dots in sketch.dots) {
                            widths += thousandths(dots.width)
                            val points = drawn.getOrPut(dots.opacity) { mutableSetOf() }
                            for (i in dots.points.indices step 2) points += dots.points[i] to dots.points[i + 1]
                        }
                    }
                }
                val name = "${entry.text("tapped")} at $scale, $now, grid $level"
                val ofDart = expected.filterKeys { it.second == width }.mapKeys { it.key.first }
                assertEquals(name, ofDart, drawn.mapValues { (_, points) -> points.size to hashInAnyOrder(points) })
                if (scale == 1.0) assertEquals(name, setOf(width), widths)
            }
        }
    }

    /** The number and the hash of the dots of each opacity and size. */
    private fun JsonElement.landDots(): Map<Pair<Int, Int>, Pair<Int, Long>> =
        jsonArray.map { it.jsonArray.map(JsonElement::jsonPrimitive) }
            .groupBy { it[0].int to thousandths(it[1].float) }
            .mapValues { (_, calls) ->
                calls.sumOf { it[2].int } to (calls.sumOf { it[3].long } and 0xffffffffL)
            }

    @Test
    fun `draws the markers of Dart, and its labels where they do not cover each other`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val density = Density(1f)
        val fonts = createFontFamilyResolver(context)
        val measurer = TextMeasurer(fonts, LocaleList("en"), density, LayoutDirection.Ltr)
        val cabin = city("Cabin", "Europe/Oslo", latitude = 47.0, longitude = 17.0, isCustom = true)
        val cities = MapCities(bundledCities + cabin)
        val labels = MapLabels(cities, City::name, LabelLayouts(measurer, density))
        for (entry in mapReference("map_markers").getValue("markers").objects) {
            val viewer = MapViewer()
            viewer.resize(MapSize(400.0, 800.0), cityPosition(City.Berlin))
            viewer.zoomTo(entry.number("drawnScale"), entry.number("x"), entry.number("y"))
            viewer.zoomTo(entry.number("scale"), entry.number("x"), entry.number("y"))
            assertEquals(entry.number("drawnScale"), viewer.drawnScale, 0.0)
            val favorites = entry.getValue("favorites").jsonArray.map { bundledCity(it.jsonPrimitive.content) }
            val highlighted = entry.text("highlighted")?.let(::bundledCity)
            val painter = MarkerPainter(MapMarkers(cities, favorites, highlighted), labels)
            val sketch = Sketch()
            CanvasDrawScope().draw(density, LayoutDirection.Ltr, ComposeCanvas(sketch), Size(400f, 800f)) {
                val colors = MarkerColors(markerColor, labelBackground, Color.White)
                with(painter) { drawMarkers(viewer, colors) }
            }
            val name = "${entry.number("scale")} with ${entry.text("highlighted")}"
            val shapes = entry.getValue("shapes").jsonArray.map { it.jsonArray.map(JsonElement::jsonPrimitive) }
                .map { (color, opacity, x, y, radius) ->
                    Shape(color.content, opacity.int, x.float, y.float, radius.float)
                }
            val drawn = sketch.shapes.filter { it.x in 0f..400f && it.y in 0f..800f }
            // The rings have the color of the labels, whose corners are rounder than they are big.
            val corners = (6 * viewer.scale / viewer.drawnScale).toFloat()
            fun isLabel(shape: Shape) = shape.color == "label" && abs(shape.radius - corners) < 0.01f

            val markers = shapes.filterNot(::isLabel).sortedWith(anyOrder)
            val drawnMarkers = drawn.filterNot(::isLabel).sortedWith(anyOrder)
            assertTrue(markers.isNotEmpty())
            assertEquals(name, markers.size, drawnMarkers.size)
            for ((marker, actual) in markers.zip(drawnMarkers)) assertTrue("$name $marker $actual", marker.isLike(actual))

            val labels = shapes.filter(::isLabel)
            val drawnLabels = drawn.filter(::isLabel)
            assertTrue(name, labels.isEmpty() || drawnLabels.isNotEmpty())
            val selected = labels.count { it.opacity == 90 }
            assertEquals("$name, those of selected cities", selected, drawnLabels.count { it.opacity == 90 })
            assertTrue("$name, none that Dart has not", drawnLabels.size <= labels.size + 2)
        }
    }

    private fun JsonObject.number(key: String) = getValue(key).jsonPrimitive.double

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.contentOrNull

    private fun thousandths(width: Float) = (width * 1000).roundToInt()

    private fun hashInAnyOrder(points: Collection<Pair<Float, Float>>): Long =
        points.sumOf { (x, y) -> hash(listOf(x.toRawBits(), y.toRawBits())) } and 0xffffffffL
}

private val landColor = Color(0xff112233)
private val markerColor = Color(0xff778899)
private val labelBackground = Color(0xffaabbcc)

/** A circle, or the bubble of a label with its end beside the marker and the radius of its corners. */
private data class Shape(val color: String, val opacity: Int, val x: Float, val y: Float, val radius: Float) {
    fun isLike(other: Shape) = color == other.color && opacity == other.opacity &&
        abs(x - other.x) < 0.02f && abs(y - other.y) < 0.02f && abs(radius - other.radius) < 0.002f
}

private val anyOrder = compareBy<Shape>(
    { it.color }, { it.opacity }, { (it.radius * 20).roundToInt() }, { (it.x * 5).roundToInt() }, { it.y },
)

/** Notes what is drawn instead of drawing it. */
private class Sketch : Canvas() {
    class Dots(val opacity: Int, val width: Float, val points: FloatArray)

    val dots = mutableListOf<Dots>()
    val shapes = mutableListOf<Shape>()
    private val saved = ArrayDeque<Triple<Float, Float, Float>>()
    private var place = Triple(0f, 0f, 1f)

    override fun drawPoints(points: FloatArray, offset: Int, count: Int, paint: Paint) {
        val drawn = points.copyOfRange(offset, offset + count)
        check(paint.color and 0xffffff == 0x112233) { "the strip has the color of the other land" }
        dots += Dots(opacityOf(paint), paint.strokeWidth, drawn)
    }

    override fun drawCircle(cx: Float, cy: Float, radius: Float, paint: Paint) = note(cx, cy, radius, paint)

    override fun drawRoundRect(
        left: Float, top: Float, right: Float, bottom: Float, rx: Float, ry: Float, paint: Paint,
    ) = note(if (left > 0) left else right, (top + bottom) / 2, rx, paint)

    private fun note(x: Float, y: Float, radius: Float, paint: Paint) {
        val (dx, dy, scale) = place
        shapes += Shape(nameOf(paint), opacityOf(paint), dx + x * scale, dy + y * scale, radius * scale)
    }

    override fun save(): Int = saved.size.also { saved += place }

    override fun restore() {
        place = saved.removeLast()
    }

    override fun translate(dx: Float, dy: Float) {
        val (x, y, scale) = place
        place = Triple(x + dx * scale, y + dy * scale, scale)
    }

    override fun scale(sx: Float, sy: Float) {
        val (x, y, scale) = place
        place = Triple(x, y, scale * sx)
    }

    private fun nameOf(paint: Paint) = when (paint.color and 0xffffff) {
        0x778899 -> "marker"
        0xaabbcc -> "label"
        else -> error("unknown color")
    }

    private fun opacityOf(paint: Paint) = (paint.alpha / 2.55).roundToInt()
}
