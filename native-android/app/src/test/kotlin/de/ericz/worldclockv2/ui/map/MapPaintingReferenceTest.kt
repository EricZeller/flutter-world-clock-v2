package de.ericz.worldclockv2.ui.map

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toArgb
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
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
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
            val (width, height) = entry.getValue("size").doubles()
            val scale = entry.number("scale")
            val now = Instant.parse(entry.text("now"))
            val strip = entry.text("tapped")?.let { name ->
                nearest.stripOf(bundledCity(name), timeZones, now)
            }
            val viewer = MapViewer()
            viewer.resize(MapSize(width, height), cityPosition(City.Berlin))
            val projection = viewer.projection
            val sketch = Sketch()
            LandPainter(landMask).draw(sketch, viewer, subsolarPoint(now), strip, landColor, stripColor)
            // The painter draws the fine grid only zoomed in, when a part of it is off screen.
            if (scale > 1) {
                sketch.dots.clear()
                val dots = LandDots(landMask.at(scale))
                dots.update(projection, subsolarPoint(now), strip)
                dots.draw(sketch, sketch.paints(), 0f, 0f, width.toFloat(), height.toFloat())
            }
            val name = "${entry.text("tapped")} at $scale, $now"
            val expected = entry.getValue("dots").jsonArray.map { it.jsonArray }
            assertEquals(name, expected.size, sketch.dots.size)
            for ((call, dots) in expected.zip(sketch.dots)) {
                assertEquals(name, call[0].jsonPrimitive.content, dots.color)
                assertEquals(name, call[1].jsonPrimitive.int, dots.opacity)
                assertEquals(name, call[2].jsonPrimitive.int, dots.points.size / 2)
                assertEquals(name, call[3].jsonPrimitive.long, hashInAnyOrder(dots.points))
                if (scale == 1.0) assertEquals(name, entry.number("strokeWidth"), dots.width.toDouble(), 1e-6)
            }
        }
    }

    @Test
    fun `draws the markers and labels of Dart in their order`() {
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
            val expected = entry.getValue("shapes").jsonArray.map { it.jsonArray }
            val actual = sketch.shapes.filter { it.x in 0f..400f && it.y in 0f..800f }
            val name = "${entry.number("scale")} with ${entry.text("highlighted")}"
            assertTrue(expected.isNotEmpty())
            assertEquals(name, expected.map { it[0].jsonPrimitive.content }, actual.map { it.color })
            for ((shape, drawn) in expected.zip(actual)) {
                assertEquals("$name $shape", shape[1].jsonPrimitive.int, drawn.opacity)
                assertEquals("$name $shape", shape[2].jsonPrimitive.double, drawn.x.toDouble(), 0.01)
                assertEquals("$name $shape", shape[3].jsonPrimitive.double, drawn.y.toDouble(), 0.01)
                assertEquals("$name $shape", shape[4].jsonPrimitive.double, drawn.radius.toDouble(), 0.002)
            }
        }
    }

    private fun JsonObject.number(key: String) = getValue(key).jsonPrimitive.double

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.contentOrNull

    private fun hashInAnyOrder(points: FloatArray): Long {
        var sum = 0L
        for (i in points.indices step 2) sum += hash(listOf(points[i].toRawBits(), points[i + 1].toRawBits()))
        return sum and 0xffffffffL
    }
}

private val landColor = Color(0xff112233)
private val stripColor = Color(0xff445566)
private val markerColor = Color(0xff778899)
private val labelBackground = Color(0xffaabbcc)

/** Notes what is drawn instead of drawing it. */
private class Sketch : Canvas() {
    class Dots(val color: String, val opacity: Int, val width: Float, val points: FloatArray)

    /** A circle, or the bubble of a label with its end beside the marker and the radius of its corners. */
    class Shape(val color: String, val opacity: Int, val x: Float, val y: Float, val radius: Float)

    val dots = mutableListOf<Dots>()
    val shapes = mutableListOf<Shape>()
    private val saved = ArrayDeque<Triple<Float, Float, Float>>()
    private var place = Triple(0f, 0f, 1f)

    /** The paints of the land, with a color and opacity to tell each apart. */
    fun paints(): Array<Paint> = Array(6) { shade ->
        Paint().apply {
            val color = if (shade < 3) landColor else stripColor
            setColor(color.copy(alpha = opacities[shade]).toArgb())
        }
    }

    override fun drawPoints(points: FloatArray, offset: Int, count: Int, paint: Paint) {
        val drawn = points.copyOfRange(offset, offset + count)
        dots += Dots(nameOf(paint), opacityOf(paint), paint.strokeWidth, drawn)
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
        0x112233 -> "land"
        0x445566 -> "strip"
        0x778899 -> "marker"
        0xaabbcc -> "label"
        else -> error("unknown color")
    }

    private fun opacityOf(paint: Paint) = (paint.alpha / 2.55).roundToInt()

    private companion object {
        val opacities = floatArrayOf(0.5f, 0.3f, 0.14f, 1f, 0.9f, 0.8f)
    }
}
