package de.ericz.worldclockv2.widget

import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.content.res.ResourcesCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.WorldClockListWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The names in the widget with a list, which are pictures in the font Pacifico. See [NarrowWidgetTest] as well. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28, 35], qualifiers = "w411dp-h891dp-xxhdpi")
class WidgetListNameTest : WidgetTestBase(WorldClockListWidgetProvider::class.java) {
    private val density = context.resources.displayMetrics.density
    private val long = "Llanfairpwllgwyngyllgogerychwyrndrobwllllantysiliogogogoch"

    private fun writeNames(vararg names: String) =
        write("favorites" to HomeWidgetService.encodeFavorites(names.map { ListedCity(it, it, "Asia/Tokyo") }))

    private fun View.images(): List<ImageView> = find<ViewGroup>(R.id.widget_rows).let { rows ->
        List(rows.childCount) { rows.getChildAt(it).find(R.id.widget_row_city) }
    }

    private fun View.pictures(): List<Bitmap> = images().map { (it.drawable as BitmapDrawable).bitmap }

    private fun picture(name: String): Bitmap {
        writeNames(name)
        return draw().pictures().single()
    }

    /** From the highest to the deepest letter, with a margin of 1 on each side. */
    private fun heightAt(size: Float): Int {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size * density
            typeface = ResourcesCompat.getFont(context, R.font.pacifico)
        }
        return Rect().also { paint.getTextBounds("ÅHlgjy", 0, 6, it) }.height() + 2
    }

    @Test
    fun `every name is drawn at the same scale`() {
        val height = heightAt(17f)
        for (name in listOf("Berlin", "Rom", "Ålesund", "Hô Chi Minh", "gypsy", long)) {
            assertEquals(name, height, picture(name).height)
        }
        assertTrue(picture("Rom").width < picture("Berlin").width)
        assertTrue("other scripts are not cut off", picture("กรุงเทพฯ").height >= height)
    }

    @Test
    fun `has its size on the screen, as large as the phone wants it`() {
        for ((fontScale, factor) in listOf(0.85f to 0.85f, 1f to 1f, 1.15f to 1.15f, 2f to 1.3f)) {
            RuntimeEnvironment.setFontScale(fontScale)
            val picture = picture("Paris")
            assertEquals("at $fontScale", heightAt(17 * factor), picture.height)
            assertEquals(context.resources.displayMetrics.densityDpi, picture.density)
        }
    }

    @Test
    fun `a very long name is cut off`() {
        for (fontScale in listOf(1f, 2f)) {
            RuntimeEnvironment.setFontScale(fontScale)
            val width = picture(long).width / density / context.widgetFontScale
            assertTrue("$width dp", width in 180f..202f)
        }
    }

    @Test
    fun `is drawn in the second color of the app`() {
        write("secondaryColor" to "#ff778899")
        assertEquals("#ff778899", hex(picture("Paris").colorOfLetters()))
        for (unreadable in listOf<Any?>("blueish", "", 5L, null)) {
            write("secondaryColor" to unreadable)
            assertEquals("$unreadable", "#ff0aaea6", hex(picture("Paris").colorOfLetters()))
        }
    }

    @Test
    fun `screen readers read the whole name`() {
        val names = listOf("Berlin", "São Paulo", long)
        writeNames(*names.toTypedArray())
        assertEquals(names, draw().images().map { it.contentDescription })
    }

    /** Android refuses an update whose pictures take more than one and a half screens. */
    @Test
    fun `all widgets and orientations share the pictures, which keeps the update small`() {
        writeNames("Berlin", "Rom", "Paris", "Lima", long)
        place(7, 8)
        for (id in listOf(7, 8)) manager.updateAppWidgetOptions(
            id,
            Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 360)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 700)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 200)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 300)
            },
        )
        update(7, 8)
        val portrait = shadowOf(manager).getViewFor(7).pictures()
        assertEquals(5, portrait.size)
        val others = shadowOf(manager).getViewFor(8).pictures().toMutableList()
        RuntimeEnvironment.setQualifiers("+land")
        shadowOf(manager).reconstructWidgetViewAsIfPhoneWasRotated(7)
        others += shadowOf(manager).getViewFor(7).pictures()
        for ((index, other) in others.withIndex()) assertSame("$index", portrait[index % 5], other)

        val screen = context.resources.displayMetrics.run { widthPixels * heightPixels * 4 }
        // Even if no orientation could share them.
        assertTrue(2 * portrait.sumOf { it.allocationByteCount } < screen / 4)
    }
}
