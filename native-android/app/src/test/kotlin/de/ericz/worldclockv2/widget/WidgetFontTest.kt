package de.ericz.worldclockv2.widget

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.widget.ImageView
import androidx.core.content.res.ResourcesCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.WorldClockWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WidgetFontTest : WidgetTestBase(WorldClockWidgetProvider::class.java) {
    private fun widthOfParis(font: Typeface?): Int {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 96f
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
}
