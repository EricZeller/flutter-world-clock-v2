package de.ericz.worldclockv2.ui.map

import android.content.Context
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.City
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun `labels are as big as in the system font of the Flutter app`() {
        // Roboto as Flutter lays it out: 55.7 x 15 and 46.9 x 13 logical pixels.
        val selected = layouts().of("New York", isSelected = true)
        assertEquals(55.7f, selected.size.width / 2f, 0.6f)
        assertEquals(15f, selected.size.height / 2f, 0.6f)
        val plain = layouts().of("New York", isSelected = false)
        assertEquals(46.9f, plain.size.width / 2f, 0.6f)
        assertEquals(13f, plain.size.height / 2f, 0.6f)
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
}
