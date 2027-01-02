package de.ericz.worldclockv2.widget

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.widget.ImageView
import androidx.core.content.res.ResourcesCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.WorldClockWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The name of the city, which the widget draws as a picture in the font Pacifico. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28, 35])
class WidgetCityNameTest : WidgetTestBase(WorldClockWidgetProvider::class.java) {
    private fun picture(name: String): Bitmap {
        write("city" to name)
        val view = draw()
        val (detailed, compact) = listOf(R.id.widget_city, R.id.widget_city_compact)
            .map { (view.find<ImageView>(it).drawable as BitmapDrawable).bitmap }
        assertSame("both layouts share it to keep the update small", detailed, compact)
        return detailed
    }

    @Test
    fun `every name is drawn at the same scale`() {
        val berlin = picture("Berlin")
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 96f
            typeface = ResourcesCompat.getFont(context, R.font.pacifico)
        }
        val highest = Rect().also { paint.getTextBounds("ÅHlgjy", 0, 6, it) }
        assertEquals("with a margin of 6 on each side", highest.height() + 12, berlin.height)
        for (name in listOf("Rom", "Ålesund", "Hô Chi Minh", "gypsy")) {
            assertEquals(name, berlin.height, picture(name).height)
        }
        assertTrue(picture("Rom").width < berlin.width)
        assertTrue("other scripts are not cut off", picture("กรุงเทพฯ").height >= berlin.height)
    }

    @Test
    fun `a very long name is drawn smaller to fit into the update`() {
        val long = picture("Llanfairpwllgwyngyllgogerychwyrndrobwllllantysiliogogogoch".repeat(2))
        assertTrue("${long.width} px", long.width in 1_100..1_230)
        assertTrue(long.height < picture("Berlin").height)
    }

    @Test
    fun `is drawn in the second color of the app`() {
        write("secondaryColor" to "#ff778899")
        assertEquals("#ff778899", hex(picture("Paris").colorOfLetters()))
        write("secondaryColor" to "blueish")
        assertEquals("#ff0aaea6", hex(picture("Paris").colorOfLetters()))
    }

    @Test
    fun `no name is drawn as Berlin`() {
        assertTrue(picture("Berlin").sameAs(picture(" ")))
    }
}
