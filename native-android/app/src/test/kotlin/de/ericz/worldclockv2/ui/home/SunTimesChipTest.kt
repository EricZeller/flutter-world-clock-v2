package de.ericz.worldclockv2.ui.home

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.time.SunTimes
import de.ericz.worldclockv2.ui.components.InfoChip
import java.time.Instant
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SunTimesChipTest {
    // 07:11 and 18:39 in Berlin.
    private val sunrise = Instant.parse("2026-10-03T05:10:40Z")
    private val sunset = Instant.parse("2026-10-03T16:39:20Z")

    /** Shows the chip of [times] above one with what is expected. An icon can only be compared by its looks. */
    private fun AndroidComposeUiTest<ComponentActivity>.assertChip(
        times: SunTimes,
        label: String,
        @DrawableRes icon: Int,
        tooltip: String,
        preferences: Map<String, Any> = emptyMap(),
    ) {
        setAppContent(TestApp(this, preferences = preferences)) {
            Column {
                Box(Modifier.testTag("chip")) { SunTimesChip(times, "Europe/Berlin") }
                Box(Modifier.testTag("expected")) { InfoChip(label, icon = icon, tooltip = tooltip) }
            }
        }
        onAllNodes(hasText(label) and hasStateDescription(tooltip)).assertCountEquals(2)
        val (chip, expected) = listOf("chip", "expected").map { onNodeWithTag(it).captureToImage().asAndroidBitmap() }
        assertTrue("the icon is another one", chip.looksLike(expected))
    }

    /** The edges of what is drawn can be a shade lighter or darker elsewhere on the screen. */
    private fun Bitmap.looksLike(other: Bitmap): Boolean {
        fun differ(one: Int, two: Int, channel: Int) = abs((one shr channel and 0xff) - (two shr channel and 0xff)) > 8
        return width == other.width && height == other.height && (0 until width).all { x ->
            (0 until height).all { y ->
                val (here, there) = getPixel(x, y) to other.getPixel(x, y)
                listOf(0, 8, 16).none { differ(here, there, it) }
            }
        }
    }

    @Test
    fun `shows both times as one span`() = uiTest {
        assertChip(
            SunTimes(sunrise, sunset, isPolarDay = false),
            "07:11 – 18:39",
            R.drawable.ic_wb_twilight_rounded,
            "Sunrise & sunset",
        )
    }

    @Test
    fun `follows the clock format`() = uiTest {
        assertChip(
            SunTimes(sunrise, sunset, isPolarDay = false),
            "07:11 AM – 06:39 PM",
            R.drawable.ic_wb_twilight_rounded,
            "Sunrise & sunset",
            preferences = mapOf("use24hr" to false),
        )
    }

    @Test
    fun `says that only the sunrise is known`() = uiTest {
        val times = SunTimes(sunrise, sunset = null, isPolarDay = false)
        assertChip(times, "07:11", R.drawable.ic_wb_twilight_rounded, "Sunrise")
    }

    @Test
    fun `says that only the sunset is known`() {
        for (isPolarDay in listOf(false, true)) {
            val times = SunTimes(sunrise = null, sunset, isPolarDay)
            uiTest { assertChip(times, "18:39", R.drawable.ic_wb_twilight_rounded, "Sunset") }
        }
    }

    @Test
    fun `says that it is polar day`() = uiTest {
        val times = SunTimes(sunrise = null, sunset = null, isPolarDay = true)
        assertChip(times, "Polar day", R.drawable.ic_wb_sunny_rounded, "Sunrise & sunset")
    }

    @Test
    fun `says that it is polar night`() = uiTest {
        val times = SunTimes(sunrise = null, sunset = null, isPolarDay = false)
        assertChip(times, "Polar night", R.drawable.ic_nights_stay_rounded, "Sunrise & sunset")
    }
}
