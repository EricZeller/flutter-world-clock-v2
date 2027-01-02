package de.ericz.worldclockv2.ui.components

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoundEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.SoundEffect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import de.ericz.worldclockv2.ui.theme.color.seedColorScheme
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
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
class SettingsSwitchTest {
    private var isOn by mutableStateOf(false)
    private val changes = mutableListOf<Boolean>()
    private var sounds = 0
    private val sound = object : SoundEffect {
        override fun playClickSound() {
            sounds++
        }
    }
    private lateinit var view: View

    private fun change(value: Boolean) {
        changes += value
        isOn = value
    }

    @Test
    fun `tapping anywhere on the tile toggles the switch`() = uiTest {
        setContent {
            WorldClockTheme(Settings()) {
                view = LocalView.current
                CompositionLocalProvider(LocalSoundEffect provides sound) {
                    SwitchSettingTile(R.drawable.ic_travel_explore, "Use 24hr format", isOn, ::change)
                }
            }
        }
        val tile = onNodeWithText("Use 24hr format")
        tile.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)).assertIsOff()
        tile.performClick().assertIsOn()
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, shadowOf(view).lastHapticFeedbackPerformed())
        assertEquals(1, sounds)

        // The switch is no element of its own for screen readers, but reacts to a finger.
        onAllNodes(isToggleable()).assertCountEquals(1)
        tile.performTouchInput { click(Offset(right - 50.dp.toPx(), centerY)) }
        tile.assertIsOff()
        assertEquals(listOf(true, false), changes)
        // As in Flutter, where only the tile makes a sound.
        assertEquals(1, sounds)
    }

    @Test
    fun `the thumb can be dragged`() = uiTest {
        setContent { WorldClockTheme(Settings()) { SettingsSwitch(isOn, ::change) } }
        val switch = onNode(isToggleable())
        val off = Offset(20f, 24f)
        val on = Offset(60f, 24f)
        fun drag(from: Offset, to: Offset) =
            switch.performTouchInput { swipe(from * density, to * density, durationMillis = 300) }

        drag(from = on, to = off)
        assertEquals(emptyList<Boolean>(), changes)
        drag(from = off, to = on)
        switch.assertIsOn()
        drag(from = off, to = on)
        assertEquals(listOf(true), changes)
        drag(from = on, to = off)
        switch.assertIsOff()
        assertEquals(listOf(true, false), changes)
    }

    @Test
    fun `a flick counts up to where the finger leaves the thumb`() = uiTest {
        setContent { WorldClockTheme(Settings()) { SettingsSwitch(isOn, ::change) } }
        val switch = onNode(isToggleable())
        switch.performTouchInput {
            down(Offset(20.dp.toPx(), centerY))
            moveBy(Offset(viewConfiguration.touchSlop + 6.dp.toPx(), 0f))
            // Android hands over the last movement together with the lifting.
            moveBy(Offset(8.dp.toPx(), 0f), delayMillis = 0)
            up()
        }
        switch.assertIsOn()
        assertEquals(listOf(true), changes)
    }

    @Test
    fun `looks in every moment as in the Flutter app`() = uiTest {
        val looks = componentReference("switches")
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f)) {
                // Those of the light and the dark theme beside each other.
                Row(Modifier.background(Color.Black)) {
                    for (half in looks.chunked(looks.size / 2)) Column { half.forEach { Look(it) } }
                }
            }
        }
        val picture = screenshot("switch_looks")
        looks.forEachIndexed { index, look ->
            val column = index / (looks.size / 2)
            val row = index % (looks.size / 2)
            val actual = List(120) { x -> picture.getPixel(column * 120 + x, row * 96 + 28) and 0xffffff }
            val expected = look.text("colors").split(" ").flatMap { run ->
                val (color, count) = run.split("x")
                List(count.toInt()) { color.toInt(16) }
            }
            for (x in 1..118) {
                val message = "$x of ${look - "colors"}: %06x, not %06x".format(actual[x], expected[x])
                assertTrue(message, isBetween(actual[x], expected.subList(x - 1, x + 2)))
            }
        }
    }

    @Composable
    private fun Look(look: JsonObject) {
        fun flag(key: String) = look.text(key).toBoolean()
        val switch = SwitchLook(
            colors = seedColorScheme(0xFF3F51B5.toInt(), flag("isDark")),
            onIcon = painterResource(R.drawable.ic_check),
            offIcon = painterResource(R.drawable.ic_close),
        )
        val moment = SwitchMoment(
            progress = look.number("progress"),
            press = look.number("press"),
            isOn = flag("isOn"),
            isMoving = flag("isMoving"),
            followsFinger = flag("followsFinger"),
            isFocused = false,
        )
        Spacer(Modifier.size(60.dp, 48.dp).drawBehind { with(switch) { draw(moment) } })
    }

    /** The edges of a shape can be one pixel further to a side. */
    private fun isBetween(color: Int, neighbors: List<Int>) = listOf(16, 8, 0).all { shift ->
        val values = neighbors.map { it shr shift and 255 }
        (color shr shift and 255) in values.min() - 3..values.max() + 3
    }
}
