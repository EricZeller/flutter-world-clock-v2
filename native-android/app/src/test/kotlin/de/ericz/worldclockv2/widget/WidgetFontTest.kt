package de.ericz.worldclockv2.widget

import android.content.ComponentName
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.widget.ImageView
import androidx.core.content.res.ResourcesCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.WorldClockListWidgetProvider
import de.ericz.worldclockv2.WorldClockWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "xhdpi")
class WidgetFontTest : WidgetTestBase(WorldClockWidgetProvider::class.java) {
    private fun widthOfParis(font: Typeface?, size: Float = 96f): Int {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = font
        }
        return Rect().also { paint.getTextBounds("Paris", 0, 5, it) }.width()
    }

    @Test
    fun `the name of the city is in Pacifico`() {
        write("city" to "Paris")
        val picture = (draw().find<ImageView>(R.id.widget_city).drawable as BitmapDrawable).bitmap
        val (pacifico, redHat) = listOf(R.font.pacifico, R.font.red_hat_display_regular)
            .map { widthOfParis(ResourcesCompat.getFont(context, it)) }
        // With a margin of 6 on each side.
        assertEquals(pacifico, picture.width - 12)
        assertTrue(pacifico != redHat && pacifico != widthOfParis(Typeface.DEFAULT))
    }

    @Test
    fun `the names of the list are in Pacifico`() {
        write("favorites" to HomeWidgetService.encodeFavorites(listOf(ListedCity("Paris", "Paris", "Europe/Paris"))))
        shadowOf(manager).bindAppWidgetId(8, ComponentName(context, WorldClockListWidgetProvider::class.java))
        WorldClockListWidgetProvider().onUpdate(context, manager, intArrayOf(8))
        val image = shadowOf(manager).getViewFor(8).find<ImageView>(R.id.widget_row_city)
        val picture = (image.drawable as BitmapDrawable).bitmap
        val size = 17 * context.resources.displayMetrics.density
        val (pacifico, redHat) = listOf(R.font.pacifico, R.font.red_hat_display_regular)
            .map { widthOfParis(ResourcesCompat.getFont(context, it), size) }
        // With a margin of 1 on each side.
        assertEquals(pacifico, picture.width - 2)
        assertTrue(pacifico != redHat && pacifico != widthOfParis(Typeface.DEFAULT, size))
    }
}
