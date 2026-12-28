package de.ericz.worldclockv2.ui.theme

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.ThemeMode
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.uiTest
import java.time.Duration
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class InkWellTest {
    private var surface = Color.Unspecified

    private fun AndroidComposeUiTest<ComponentActivity>.show(mode: ThemeMode) = setContent {
        WorldClockTheme(Settings(themeMode = mode, useCustomColor = true)) {
            surface = MaterialTheme.colorScheme.surfaceContainerLow
            Box(Modifier.testTag("tile").size(100.dp).background(surface).clickable {})
        }
    }

    private fun AndroidComposeUiTest<ComponentActivity>.pixel() =
        screenshot("ink", onNodeWithTag("tile")).getPixel(130, 130)

    private fun difference(color: Int, other: Color) = listOf(16, 8, 0).maxOf { shift ->
        abs((color shr shift and 255) - (other.toArgb() shr shift and 255))
    }

    /** With [ink] as Flutter draws it. */
    private fun assertInk(ink: Color, actual: Int) {
        val expected = ink.compositeOver(surface)
        assertTrue("%08x, not %08x".format(actual, expected.toArgb()), difference(actual, expected) <= 3)
    }

    @Test
    fun `the wave of a press is as strong as in the Flutter app`() {
        val splashes = mapOf(ThemeMode.Light to Color(0x66C8C8C8), ThemeMode.Dark to Color(0x40CCCCCC))
        for ((mode, splash) in splashes) uiTest {
            show(mode)
            assertInk(Color.Transparent, pixel())
            onNodeWithTag("tile").performTouchInput { down(center) }
            // It gets a little weaker while the finger stays.
            val frames = List(30) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
                pixel()
            }
            assertInk(splash, frames.maxBy { difference(it, surface) })
        }
    }

    @Test
    fun `below a mouse it is as in the Flutter app`() {
        val hovers = mapOf(ThemeMode.Light to Color.Black, ThemeMode.Dark to Color.White)
        for ((mode, hover) in hovers) uiTest {
            show(mode)
            onNodeWithTag("tile").performMouseInput { moveTo(center) }
            assertInk(hover.copy(alpha = 0.04f), pixel())
        }
    }
}
