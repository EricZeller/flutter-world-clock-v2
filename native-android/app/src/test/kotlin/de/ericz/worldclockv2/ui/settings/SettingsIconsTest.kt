package de.ericz.worldclockv2.ui.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.core.graphics.get
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.PrefKeys
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.widgetcity.WidgetCityPickerPage
import kotlin.math.abs
import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The icons are those of the Flutter app. What is drawn in a place is compared with all icons of the app,
 * of which the expected one has to look most like it.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SettingsIconsTest {
    private val icons = R.drawable::class.java.fields
        .filter { it.name.startsWith("ic_") }
        .associate { it.name to it.getInt(null) }

    private fun AndroidComposeUiTest<ComponentActivity>.show(app: TestApp, page: @Composable () -> Unit) =
        setAppContent(app, page)

    /** The [icon] is around [x] and [y]. */
    private fun AndroidComposeUiTest<ComponentActivity>.assertIcon(
        icon: String,
        x: Dp,
        y: Dp,
        size: Dp = 24.dp,
    ) {
        val pixels = with(density) { size.roundToPx() }
        val page = onRoot().captureToImage().toPixelMap()
        val left = with(density) { (x - size / 2).roundToPx() }
        val top = with(density) { (y - size / 2).roundToPx() }
        val drawn = ink(pixels) { column, row -> page[left + column, top + row] }
        val differences = icons.mapValues { (_, drawable) -> difference(drawn, ink(drawable, pixels)) }
        val (nearest, least) = differences.entries.minBy { it.value }
        // Some are the same picture under two names.
        assertTrue("$nearest, not $icon: $differences", differences.getValue(icon) <= least + 0.001f)
        assertTrue("$icon only is the nearest: $least", least < 0.1f)
    }

    private fun difference(a: FloatArray, b: FloatArray) =
        a.indices.sumOf { abs(a[it] - b[it]).toDouble() }.toFloat() / a.size

    /** How much of an icon is in each pixel; the background is what is in the corner. */
    private fun ink(size: Int, colorAt: (column: Int, row: Int) -> Color): FloatArray {
        val background = colorAt(0, 0)
        val distances = FloatArray(size * size) {
            val color = colorAt(it % size, it / size)
            abs(color.red - background.red) + abs(color.green - background.green) +
                abs(color.blue - background.blue)
        }
        val most = distances.max()
        return FloatArray(distances.size) { distances[it] / most }
    }

    private fun ink(drawable: Int, size: Int): FloatArray {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.WHITE)
        checkNotNull(ApplicationProvider.getApplicationContext<Context>().getDrawable(drawable)).apply {
            setTint(android.graphics.Color.BLACK)
            setBounds(0, 0, size, size)
            draw(Canvas(bitmap))
        }
        return ink(size) { column, row -> Color(bitmap[column, row]) }
    }

    private val DpRect.middle get() = (top + bottom) / 2

    private fun SemanticsNodeInteraction.inView() = performScrollTo().getBoundsInRoot()

    private fun AndroidComposeUiTest<ComponentActivity>.assertLeading(
        icon: String,
        tile: SemanticsNodeInteraction,
    ) {
        val bounds = tile.inView()
        assertIcon(icon, bounds.left + 28.dp, bounds.middle)
    }

    @Test
    fun `of the settings`() = uiTest {
        show(TestApp(this, preferences = mapOf(PrefKeys.USE_CUSTOM_COLOR to true))) {
            SettingsPage(rememberSettingsPageState(), onShowWidgetSettings = {}, onRestored = {})
        }
        val leading = mapOf(
            "Default theme" to "ic_light_mode_outlined",
            "Custom Material color" to "ic_color_lens_outlined",
            "Widget Settings" to "ic_widgets_outlined",
            "Show seconds" to "ic_schedule",
            "Use 24hr format" to "ic_travel_explore",
            "Use °F" to "ic_thermostat",
            "Display more info on homescreen" to "ic_info_outline",
            "Export backup" to "ic_upload_file_outlined",
            "Import backup" to "ic_download_outlined",
        )
        for ((title, icon) in leading) assertLeading(icon, onNodeWithText(title))
        // This row is higher than what is in it, which is at its top.
        val color = onNodeWithText("Select color").inView()
        assertIcon("ic_format_color_fill_rounded", color.left + 28.dp, color.top + 28.dp)
        assertLeading("ic_link", onNodeWithContentDescription("Set own wttr.in server"))

        val more = onNodeWithText("Widget Settings").inView()
        assertIcon("ic_arrow_forward_ios", more.right - 32.dp, more.middle, size = 16.dp)
        val field = onNode(hasSetTextAction()).inView()
        assertIcon("ic_restart_alt_rounded", field.right - 24.dp, field.middle)
        val save = onNodeWithContentDescription("URL saved").inView()
        assertIcon("ic_save_outlined", (save.left + save.right) / 2, save.middle)
    }

    @Test
    fun `of the switches in the settings`() = uiTest {
        show(TestApp(this)) {
            SettingsPage(rememberSettingsPageState(), onShowWidgetSettings = {}, onRestored = {})
        }
        val on = onNodeWithText("Use 24hr format").inView()
        assertIcon("ic_check", on.right - 44.dp, on.middle, size = 16.dp)
        val off = onNodeWithText("Use °F").inView()
        assertIcon("ic_close", off.right - 64.dp, off.middle, size = 16.dp)

        val seconds = onAllNodes(isToggleable() and !hasText("", substring = true))
        fun assertThumb(index: Int, isOn: Boolean, icon: String) {
            val bounds = seconds[index].inView()
            val thumb = if (isOn) bounds.right - 20.dp else bounds.left + 20.dp
            assertIcon(icon, thumb, bounds.middle, size = 16.dp)
        }
        assertThumb(0, isOn = true, "ic_public")
        assertThumb(1, isOn = false, "ic_location_off")
        for (index in 0..1) seconds[index].performClick()
        assertThumb(0, isOn = false, "ic_public_off")
        assertThumb(1, isOn = true, "ic_location_on")
    }

    @Test
    fun `of the widget settings`() = uiTest {
        show(TestApp(this)) { WidgetSettingsPage(onBack = {}) }
        fun assertButton(label: String, icon: String) {
            val text = onNodeWithText(label, useUnmergedTree = true).getBoundsInRoot()
            assertIcon(icon, text.left - 17.dp, text.middle, size = 18.dp)
        }
        assertButton("Detailed", "ic_check")
        assertButton("Compact", "ic_view_stream")
        onNodeWithText("Compact").performClick()
        assertButton("Detailed", "ic_view_quilt")
        assertButton("Compact", "ic_check")
        val back = onNodeWithContentDescription("Back").getBoundsInRoot()
        assertIcon("ic_arrow_back", (back.left + back.right) / 2, back.middle)
    }

    @Test
    fun `of the choice of a widget's city`() = uiTest {
        val village = City(
            name = "Zell", country = "", timeZone = "Europe/Berlin", flag = "", utc = "+02:00",
            weatherZone = "Zell", isCustom = true,
        )
        val custom = JsonArray(listOf(village.toJson())).toString()
        val stored = mapOf(CityRepository.CUSTOM_CITIES to custom)
        lateinit var colors: ColorScheme
        show(TestApp(this, cities = emptyList(), preferences = stored)) {
            colors = MaterialTheme.colorScheme
            WidgetCityPickerPage(widgetId = 5, onDone = {})
        }
        // The first favorite, which is only in one of the lists here.
        val current = onNodeWithText("Berlin").getBoundsInRoot()
        assertIcon("ic_check_circle", current.right - 36.dp, current.middle)
        val page = onRoot().captureToImage().toPixelMap()
        assertEquals(
            colors.primary,
            with(density) { page[(current.right - 44.dp).roundToPx(), current.middle.roundToPx()] },
        )
        // Its flag, 26 dp high.
        val column = with(density) { (current.left + 18.dp).roundToPx() }
        val stripes = listOf(-9.dp, 0.dp, 9.dp)
            .map { distance -> page[column, with(density) { (current.middle + distance).roundToPx() }] }
        assertTrue("black, red and gold: $stripes", stripes[0].red < 0.1f && stripes[0].green < 0.1f)
        assertTrue("black, red and gold: $stripes", stripes[1].red > 0.8f && stripes[1].green < 0.1f)
        assertTrue("black, red and gold: $stripes", stripes[2].red > 0.9f && stripes[2].green > 0.7f)
        // A city without a flag.
        val withoutFlag = onNodeWithText("Zell").getBoundsInRoot()
        assertIcon("ic_star_rounded", withoutFlag.left + 36.dp, withoutFlag.middle)
        val search = onNodeWithContentDescription("Search for city").getBoundsInRoot()
        assertIcon("ic_search", (search.left + search.right) / 2, search.middle)
    }
}
