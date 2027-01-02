package de.ericz.worldclockv2.ui.map

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.ui.theme.AppFont
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MapLabelsTest {
    private fun layouts(fontScale: Float = 1f): LabelLayouts {
        val fonts = createFontFamilyResolver(ApplicationProvider.getApplicationContext<Context>())
        val density = Density(density = 2f, fontScale)
        return LabelLayouts(TextMeasurer(fonts, LocaleList("en"), density, LayoutDirection.Ltr), density)
    }

    @Test
    fun `labels are as big as in the Flutter app`() {
        val layouts = layouts()
        for ((name, bubbles) in mapReference("map_labels").getValue("bubbles").jsonObject) {
            for ((isSelected, bubble) in listOf(false, true).zip(bubbles.jsonArray)) {
                val (width, height) = bubble.doubles()
                val label = layouts.of(name, isSelected).size
                assertEquals(name, width, label.width / 2.0 + 10, 0.6)
                assertEquals(name, height, label.height / 2.0 + 4, 0.6)
            }
        }
    }

    @Test
    fun `labels are 11 pixels and medium, those of selected cities 13 and bold`() {
        val plain = layouts().of("Berlin", isSelected = false).layoutInput.style
        assertEquals(11.sp to FontWeight.Medium, plain.fontSize to plain.fontWeight)
        val selected = layouts().of("Berlin", isSelected = true).layoutInput.style
        assertEquals(13.sp to FontWeight.Bold, selected.fontSize to selected.fontWeight)
        assertEquals(AppFont.RedHatDisplay.family, plain.fontFamily)
        assertEquals(AppFont.RedHatDisplay.family, selected.fontFamily)
    }

    /** The label of the only city, which is selected, on a screen of 400 x 800 with the map as in [viewer]. */
    private fun labelOf(city: City, viewer: MapViewer, layouts: LabelLayouts = layouts()): LabelCanvas =
        labelsOf(listOf(city), highlighted = null, viewer, layouts)

    /** The labels of [favorites] on that screen. */
    private fun labelsOf(
        favorites: List<City>,
        highlighted: City?,
        viewer: MapViewer,
        layouts: LabelLayouts = layouts(),
    ): LabelCanvas {
        val cities = MapCities(favorites)
        val painter = MarkerPainter(
            MapMarkers(cities, selected = favorites, highlighted),
            MapLabels(cities, City::name, layouts),
        )
        val canvas = LabelCanvas()
        CanvasDrawScope().draw(Density(2f), LayoutDirection.Ltr, ComposeCanvas(canvas), Size(800f, 1600f)) {
            with(painter) { drawMarkers(viewer, MarkerColors(Color.Blue, Color.Black, Color.White)) }
        }
        return canvas
    }

    private fun viewerOn(city: City) = MapViewer().apply { resize(MapSize(400.0, 800.0), cityPosition(city)) }

    @Test
    fun `a name at the right edge is left of its marker`() {
        val funafuti = city("Funafuti", "Pacific/Funafuti")
        val viewer = viewerOn(funafuti)
        val place = viewer.projection.project(cityPosition(funafuti))
        fun marker() = (viewer.x + viewer.scale * place.x).toFloat()
        assertEquals(2 * (marker() - 8), labelOf(funafuti, viewer).bubble!!.right, 0.01f)

        // Also while the marker itself is right of the screen.
        viewer.zoomTo(1.0, 430 - place.x, 0.0)
        assertEquals(430f, marker(), 0.01f)
        val label = labelOf(funafuti, viewer).bubble!!
        assertEquals(2 * (430f - 8), label.right, 0.01f)
        assertTrue("$label reaches into the screen", label.left < 800f)

        // Zoomed in there is room for it on the right.
        viewer.zoomTo(20.0, 200 - 20 * place.x, 400 - 20 * place.y)
        assertEquals(2 * (marker() + 8), labelOf(funafuti, viewer).bubble!!.left, 0.01f)
    }

    @Test
    fun `a label is 8 pixels beside its marker with 5 and 2 pixels around the text`() {
        val layouts = layouts()
        val viewer = viewerOn(City.Berlin)
        val canvas = labelOf(City.Berlin, viewer, layouts)
        val marker = viewer.projection.project(cityPosition(City.Berlin))
        val x = 2 * (viewer.x + marker.x).toFloat()
        val y = 2 * (viewer.y + marker.y).toFloat()
        val label = layouts.of("Berlin", isSelected = true)
        val bubble = canvas.bubble!!
        assertEquals(x + 2 * 8, bubble.left, 0.01f)
        assertEquals(label.size.width + 2 * 10f, bubble.width(), 0.01f)
        assertEquals(label.size.height + 2 * 4f, bubble.height(), 0.01f)
        assertEquals("in the middle beside the marker", y, bubble.centerY(), 0.01f)
        assertEquals(listOf("Berlin"), canvas.texts)
        assertEquals(bubble.left + 2 * 5, canvas.textLeft, 0.01f)
        assertEquals(bubble.top + 2 * 2 + label.firstBaseline, canvas.baseline, 0.01f)
    }

    @Test
    fun `the highlighted city is labeled first of favorites at the same place`() {
        val alpha = city("Alpha", "Europe/Berlin")
        val beta = city("Beta", "Europe/Berlin")
        val favorites = listOf(alpha, beta)
        val viewer = viewerOn(alpha)
        val x = 2 * (viewer.x + viewer.projection.project(cityPosition(alpha)).x).toFloat()
        for ((highlighted, first, second) in listOf(
            Triple(null, "Alpha", "Beta"), Triple(alpha, "Alpha", "Beta"), Triple(beta, "Beta", "Alpha"),
        )) {
            val canvas = labelsOf(favorites, highlighted, viewer)
            assertEquals(listOf(first, second), canvas.texts)
            assertEquals("beside its marker as always", x + 2 * 8, canvas.bubbles[0].left, 0.01f)
            assertEquals("gives way to the other side", x - 2 * 8, canvas.bubbles[1].right, 0.01f)
        }
    }

    /** Notes where the bubble of a label and its text are drawn, of several those of the last one. */
    private class LabelCanvas : Canvas() {
        val bubbles = mutableListOf<RectF>()
        val bubble get() = bubbles.lastOrNull()
        val texts = mutableListOf<String>()
        var textLeft = 0f
        var baseline = 0f
        private val saved = ArrayDeque<Pair<Float, Float>>()
        private var origin = 0f to 0f

        /** Everything is in sight, or the text would be left out. */
        override fun getClipBounds(bounds: Rect): Boolean {
            bounds.set(-9999, -9999, 9999, 9999)
            return true
        }

        override fun save(): Int = saved.size.also { saved += origin }

        override fun restore() {
            origin = saved.removeLast()
        }

        override fun translate(dx: Float, dy: Float) {
            origin = origin.first + dx to origin.second + dy
        }

        override fun scale(sx: Float, sy: Float) = assertEquals("not zoomed", 1f to 1f, sx to sy)

        override fun drawCircle(cx: Float, cy: Float, radius: Float, paint: Paint) = Unit

        override fun drawRoundRect(
            left: Float, top: Float, right: Float, bottom: Float, rx: Float, ry: Float, paint: Paint,
        ) {
            bubbles += RectF(left, top, right, bottom).apply { offset(origin.first, origin.second) }
        }

        override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
            texts += text
            textLeft = origin.first + x
            baseline = origin.second + y
        }
    }

    @Test
    fun `labels do not follow the text size of the device`() {
        assertEquals(
            layouts().of("New York", isSelected = false).size,
            layouts(fontScale = 2f).of("New York", isSelected = false).size,
        )
    }

    @Test
    fun `a long name is cut at 140 pixels`() {
        val layouts = layouts()
        val short = layouts.of("Berlin", isSelected = true)
        assertFalse(short.multiParagraph.isLineEllipsized(0))
        val long = layouts.of("The house by the lake behind the mountains", isSelected = true)
        assertTrue(long.multiParagraph.isLineEllipsized(0))
        assertEquals(1, long.lineCount)
        assertEquals("the bubble keeps the full width", 280, long.size.width)
    }

    @Test
    fun `each name is asked for and laid out once`() {
        val asked = mutableListOf<City>()
        val cities = MapCities(listOf(City.Berlin, tokyo))
        val layouts = layouts()
        val labels = MapLabels(cities, { city -> city.name.also { asked += city } }, layouts)
        val label = labels.of(1, isSelected = false)
        assertSame(label, labels.of(1, isSelected = false))
        assertEquals(listOf(tokyo), asked)
        assertEquals("Tokyo", label.layoutInput.text.text)

        val inGerman = MapLabels(cities, { "Tokio" }, layouts)
        assertEquals("Tokio", inGerman.of(1, isSelected = false).layoutInput.text.text)
        val again = MapLabels(cities, City::name, layouts)
        assertSame("the same text looks the same", label, again.of(1, isSelected = false))
    }

    /** Draws [cities], none of them selected, and returns what tells which city is at a place. */
    private fun painted(cities: List<City>, viewer: MapViewer, canvas: LabelCanvas = LabelCanvas()): MarkerPainter {
        val placed = MapCities(cities)
        val markers = MapMarkers(placed, selected = emptyList(), highlighted = null)
        val painter = MarkerPainter(markers, MapLabels(placed, City::name, layouts()))
        CanvasDrawScope().draw(Density(2f), LayoutDirection.Ltr, ComposeCanvas(canvas), Size(800f, 1600f)) {
            with(painter) { drawMarkers(viewer, MarkerColors(Color.Blue, Color.Black, Color.White)) }
        }
        return painter
    }

    @Test
    fun `no label covers another one, at any zoom level`() {
        val viewer = MapViewer()
        for (center in listOf("Tokyo", "Berlin", "Kathmandu").map(::bundledCity)) {
            viewer.resize(MapSize(400.0, 800.0), cityPosition(center))
            val place = viewer.projection.project(cityPosition(center))
            for (scale in listOf(1.0, 1.6, 2.0, 3.0, 5.0, 9.0, 20.0)) {
                viewer.zoomTo(1.0, 200 - place.x, 400 - place.y)
                viewer.zoomTo(scale, 200 - scale * place.x, 400 - scale * place.y)
                val canvas = LabelCanvas()
                painted(bundledCities, viewer, canvas)
                for ((index, label) in canvas.bubbles.withIndex()) {
                    val others = canvas.bubbles.drop(index + 1)
                    assertFalse("$center at $scale", others.any { RectF.intersects(it, label) })
                }
                if (scale >= 5) assertTrue("$center at $scale", canvas.texts.size >= 3)
            }
        }
    }

    @Test
    fun `a tap on a label is for its city, also where the marker of another one is closer`() {
        val big = city("Big", "Asia/Tokyo", latitude = 35.0, longitude = 139.0, population = 9_000_000)
        val small = city("Small", "Asia/Tokyo", latitude = 35.0, longitude = 140.0, population = 600_000)
        val viewer = viewerOn(big)
        val place = viewer.projection.project(cityPosition(big))
        viewer.zoomTo(5.0, 200 - 5 * place.x, 400 - 5 * place.y)
        val canvas = LabelCanvas()
        val painter = painted(listOf(small, big), viewer, canvas)
        assertEquals("the big one chooses first", listOf("Big", "Small"), canvas.texts)
        fun cityAt(x: Float, y: Float) =
            painter.cityAt(viewer.toMap(MapPoint(x / 2.0, y / 2.0)), viewer, Density(2f))

        for ((bubble, city) in canvas.bubbles.zip(listOf(big, small))) {
            assertEquals(city, cityAt(bubble.centerX(), bubble.centerY()))
            assertEquals(city, cityAt(bubble.left + 1, bubble.top + 1))
            assertEquals(city, cityAt(bubble.right - 1, bubble.bottom - 1))
        }
        val last = canvas.bubbles.maxBy { it.right }
        val city = if (last === canvas.bubbles[0]) big else small
        assertEquals("a little beside it", city, cityAt(last.right + 2 * 9, last.centerY()))
        assertNull("too far", cityAt(last.right + 2 * 11, last.centerY()))
    }
}
