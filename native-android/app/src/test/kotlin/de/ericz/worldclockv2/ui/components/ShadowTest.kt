package de.ericz.worldclockv2.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.seedColors
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ShadowTest {
    /**
     * Pixels around the first card of the settings on a phone, in a screenshot of the Flutter app up to
     * version 1.14, where the cards had a shadow in the primary color.
     */
    private val flutter = mapOf(
        (10 to 290) to 0xe8eeec,
        (10 to 380) to 0xe0e8e6,
        (10 to 470) to 0xd0dbd9,
        (10 to 560) to 0xcad6d3,
        (10 to 650) to 0xcad6d3,
        (36 to 390) to 0xdae3e1,
        (36 to 480) to 0xc1cfcc,
        (36 to 660) to 0xb9c9c6,
        (540 to 801) to 0x88a19e,
        (540 to 821) to 0x8ca4a1,
        (540 to 841) to 0x92a9a6,
        (540 to 400) to 0xeff5f2,
    )

    @Test
    fun `the shadow of a card has the colors it has in the Flutter app`() = uiTest {
        val teal = Settings(useCustomColor = true, colorIndex = 8, customColor = seedColors[8])
        setContent {
            WorldClockTheme(teal) {
                val colors = MaterialTheme.colorScheme
                val shape = RoundedCornerShape(12.dp)
                Box(Modifier.fillMaxSize().background(colors.surfaceContainer)) {
                    Spacer(
                        Modifier
                            .padding(start = 16.dp, top = 120.76.dp, end = 16.dp)
                            .fillMaxWidth()
                            .height(182.dp)
                            .flutterShadow(40.dp, shape, colors.primary)
                            .background(colors.surfaceContainerLow, shape),
                    )
                }
            }
        }
        val picture = screenshot("shadow")
        val wrong = flutter.filter { (point, expected) ->
            val actual = picture.getPixel(point.first, point.second)
            listOf(0, 8, 16).any { abs((actual shr it and 255) - (expected shr it and 255)) > 3 }
        }
        val differences = wrong.map { (point, expected) ->
            val actual = picture.getPixel(point.first, point.second) and 0xffffff
            "%06x instead of %06x at %s".format(actual, expected, point)
        }
        assertEquals(emptyList<String>(), differences)
    }
}
