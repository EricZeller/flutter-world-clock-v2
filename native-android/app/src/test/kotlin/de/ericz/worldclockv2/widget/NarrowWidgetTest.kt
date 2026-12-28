package de.ericz.worldclockv2.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.WorldClockListWidgetProvider
import de.ericz.worldclockv2.WorldClockWidgetProvider
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the widgets leave out where a launcher makes them narrow. The Flutter app cuts off the time instead. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class NarrowWidgetTest : WidgetTestBase(WorldClockWidgetProvider::class.java) {
    private val density = context.resources.displayMetrics.density

    /** Two of five columns on a small phone, up to three of them on a common one. */
    private val widths = 116..230

    @Before
    fun store() = write(
        "city" to "Berlin",
        "timeZone" to "Asia/Tokyo",
        "weather" to HomeWidgetService.encodeWeather(listOf(WidgetWeather(Instant.now(), "☀️", "20°", "☀️ Sunny +20°C"))),
        "favorites" to HomeWidgetService.encodeFavorites(
            listOf("Berlin", "New York").map { ListedCity(it, it, "Asia/Tokyo") },
        ),
    )

    private fun setWidth(id: Int, portrait: Int, landscape: Int = portrait, height: Int = 80) = manager.updateAppWidgetOptions(
        id,
        Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, portrait)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, landscape)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height)
        },
    )

    /** The widget as a launcher shows it that is [width] dp wide, and says so. */
    private fun drawn(
        width: Int,
        provider: Class<out AppWidgetProvider> = WorldClockWidgetProvider::class.java,
        height: Int = 80,
    ): View {
        val id = 7
        shadowOf(manager).bindAppWidgetId(id, ComponentName(context, provider))
        setWidth(id, width, height = height)
        provider.getDeclaredConstructor().newInstance().onUpdate(context, manager, intArrayOf(id))
        val view = shadowOf(manager).getViewFor(id)
        view.useFontOfPhone()
        // The size of the time is only known once it was laid out.
        repeat(2) {
            view.measure(exactly(width), exactly(height))
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        }
        return view
    }

    /** Since Android 11 launchers cannot load the font that the layout names, unlike this test. */
    private fun View.useFontOfPhone() {
        if (this is TextView) typeface = Typeface.defaultFromStyle(typeface?.style ?: Typeface.NORMAL)
        if (this is ViewGroup) for (index in 0 until childCount) getChildAt(index).useFontOfPhone()
    }

    private fun exactly(size: Int) =
        View.MeasureSpec.makeMeasureSpec((size * density).toInt(), View.MeasureSpec.EXACTLY)

    private fun View.shows(id: Int) = find<View>(id).isShownIn(this)

    /** [View.isShown] wants a window as well. */
    private fun View.isShownIn(root: View): Boolean =
        visibility == View.VISIBLE && (this === root || (parent as View).isShownIn(root))

    private val View.widthInDp get() = width / density

    private fun assertWhole(message: String, text: TextView) {
        val line = text.layout
        assertEquals("$message: \"${text.text}\" in one line", text.length(), line.getLineEnd(0))
        assertTrue("$message: ${line.getLineWidth(0)} in ${text.width}", line.getLineWidth(0) <= text.width)
    }

    /** All fonts, clocks and widths. */
    private fun forEachLook(check: (look: String, width: Int) -> Unit) {
        for (fontScale in listOf(0.85f, 1f, 2f)) for (use24Hour in listOf(true, false)) {
            RuntimeEnvironment.setFontScale(fontScale)
            write("use24hr" to use24Hour)
            for (width in widths step 6) check("$width dp, font $fontScale, 24 hours $use24Hour", width)
        }
    }

    @Test
    fun `the time is never cut off nor smaller than the weather`() = forEachLook { look, width ->
        val time = drawn(width).find<TextView>(R.id.widget_time)
        assertWhole(look, time)
        // Where even the time alone has no room for it, it has at least all there is.
        val weather = 16 * context.widgetFontScale
        val isAlone = time.widthInDp > width - 36 - 1
        assertTrue("$look: ${time.textSize / density}", time.textSize / density > weather - 0.6f || isAlone)
    }

    @Test
    fun `the date is there from the width on that leaves the time enough room`() {
        fun firstWithDate(use24Hour: Boolean): Int {
            write("use24hr" to use24Hour)
            val (with, without) = widths.partition { drawn(it).shows(R.id.widget_date) }
            assertTrue("$without, then $with", without.last() < with.first())
            return with.first()
        }
        val usual = firstWithDate(use24Hour = true)
        val longer = firstWithDate(use24Hour = false)
        RuntimeEnvironment.setFontScale(1.3f)
        val larger = firstWithDate(use24Hour = true)
        assertEquals(listOf(154, 183, 187), listOf(usual, longer, larger))
    }

    @Test
    fun `the weather leaves the name some room`() = forEachLook { look, width ->
        val view = drawn(width)
        val name = view.find<View>(R.id.widget_city).widthInDp
        assertTrue("$look: $name", name >= 34 || !view.shows(R.id.widget_weather_icon))
        if (width >= 150) assertTrue(look, view.shows(R.id.widget_weather_icon))
    }

    @Test
    fun `the compact widget has the time below the name where both have no room beside each other`() {
        write("widgetLayout" to "compact")
        forEachLook { look, width ->
            val view = drawn(width)
            if (view.shows(R.id.widget_compact_layout)) {
                assertWhole(look, view.find(R.id.widget_time_compact))
                val name = view.find<View>(R.id.widget_city_compact).widthInDp
                assertTrue("$look: $name", name >= 47)
            } else {
                assertWhole(look, view.find(R.id.widget_time))
                assertEquals(look, width - 36f, view.find<View>(R.id.widget_city).widthInDp, 1f)
                assertFalse(look, view.shows(R.id.widget_weather_icon))
                assertFalse(look, view.shows(R.id.widget_date))
            }
        }
        RuntimeEnvironment.setFontScale(1f)
        write("use24hr" to true)
        assertTrue(drawn(183).shows(R.id.widget_compact_layout))
        assertFalse(drawn(137).shows(R.id.widget_compact_layout))
    }

    /** As on Android 14 with the largest display size. */
    @Test
    fun `in a low widget the compact layout stays on one line, where the time is larger`() {
        write("widgetLayout" to "compact")
        for ((height, isOneLine) in listOf(45 to true, 63 to true, 64 to false)) {
            assertEquals("$height dp", isOneLine, drawn(140, height = height).shows(R.id.widget_compact_layout))
        }
        write("widgetLayout" to "detailed")
        assertFalse(drawn(140, height = 45).shows(R.id.widget_date))
    }

    /** Where the compact widget draws the name, in dp from the top of the widget. */
    private fun View.compactName(): ClosedFloatingPointRange<Float> {
        val image = find<ImageView>(R.id.widget_city_compact)
        val drawn = RectF(image.drawable.bounds).also(image.imageMatrix::mapRect)
        drawn.offset(0f, (image.top + image.paddingTop).toFloat())
        return drawn.top / density..drawn.bottom / density
    }

    @Test
    fun `a compact name that has to shrink stays beside the time`() {
        write("widgetLayout" to "compact")
        for (city in listOf("Rom", "Adelaide", "San Pedro de Atacama")) {
            write("city" to city)
            for ((width, height) in listOf(116 to 45, 140 to 45, 137 to 63, 183 to 67, 183 to 80, 230 to 104, 400 to 80)) {
                val view = drawn(width, height = height)
                assertTrue(view.shows(R.id.widget_compact_layout))
                val name = view.compactName()
                val look = "$city in $width x $height dp: $name"
                assertEquals(look, height / 2f, (name.start + name.endInclusive) / 2, 1.5f)
                // The letters are lower than the picture of the name, which is as high as its place at most.
                val isAsHighAsItsPlace = name.endInclusive - name.start > 45
                assertTrue(look, isAsHighAsItsPlace || name.start >= 10 && name.endInclusive <= height - 10)
            }
        }
    }

    private fun row(width: Int): View =
        drawn(width, WorldClockListWidgetProvider::class.java).find<ViewGroup>(R.id.widget_rows).getChildAt(1)

    @Test
    fun `the names of the list keep room beside the time`() = forEachLook { look, width ->
        if (width < 137) return@forEachLook
        val row = row(width)
        assertWhole(look, row.find(R.id.widget_row_time))
        val name = row.find<TextView>(R.id.widget_row_city)
        // Three letters of the usual width.
        assertTrue("$look: ${name.width} for ${name.textSize}", name.width > name.textSize * 2.8f)
        assertTrue("$look: ${name.textSize / density}", name.textSize / density >= 12)
        if (row.shows(R.id.widget_row_day)) assertWhole(look, row.find(R.id.widget_row_day))
    }

    @Test
    fun `the list has the weekday where the names have room beside it, and letters as large as they fit`() {
        fun look(width: Int) = row(width).let { it.shows(R.id.widget_row_day) to it.find<TextView>(R.id.widget_row_city).textSize / density }
        assertEquals(true to 16f, look(214))
        assertEquals(false to 16f, look(160))
        write("use24hr" to false)
        assertEquals(false to 16f, look(184))
        RuntimeEnvironment.setFontScale(2f)
        assertEquals(true to 16f * 1.3f, look(300))
        val (hasDay, size) = look(184)
        assertFalse(hasDay)
        assertTrue("$size", size > 16f && size < 16f * 1.3f)
    }

    @Test
    fun `a launcher that does not tell the width gets everything`() {
        val view = drawn(0)
        assertTrue(view.shows(R.id.widget_date))
        assertTrue(view.shows(R.id.widget_weather_icon))
        assertTrue(row(0).shows(R.id.widget_row_day))
        write("widgetLayout" to "compact")
        assertTrue(drawn(0).shows(R.id.widget_compact_layout))
    }

    /** The launcher then shows what the last update drew for it. */
    @Test
    fun `turned on its side the widget has what fits there, without an update`() {
        place(7)
        setWidth(7, portrait = 137, landscape = 260)
        assertFalse(draw(7).shows(R.id.widget_date))
        RuntimeEnvironment.setQualifiers("+land")
        shadowOf(manager).reconstructWidgetViewAsIfPhoneWasRotated(7)
        assertTrue(shadowOf(manager).getViewFor(7).shows(R.id.widget_date))
    }

    @Test
    fun `a resized widget is drawn again`() {
        place(7)
        setWidth(7, portrait = 230)
        assertTrue(draw(7).shows(R.id.widget_date))
        for ((width, hasDate) in listOf(137 to false, 230 to true)) {
            setWidth(7, portrait = width)
            send(AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED) {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 7)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, manager.getAppWidgetOptions(7))
            }
            assertEquals(hasDate, shadowOf(manager).getViewFor(7).shows(R.id.widget_date))
        }
    }
}
