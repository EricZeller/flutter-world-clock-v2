package de.ericz.worldclockv2.ui.theme

import androidx.activity.ComponentActivity
import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.ThemeMode
import de.ericz.worldclockv2.data.seedColors
import de.ericz.worldclockv2.ui.designReference
import de.ericz.worldclockv2.ui.text
import de.ericz.worldclockv2.ui.theme.color.onAndroid
import de.ericz.worldclockv2.ui.theme.color.roles
import de.ericz.worldclockv2.ui.theme.color.seedColorScheme
import de.ericz.worldclockv2.widget.WidgetColors
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThemeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var settings by mutableStateOf(Settings())
    private lateinit var colors: ColorScheme
    private lateinit var widgetColors: WidgetColors
    private lateinit var style: TextStyle
    private var contentColor = Color.Unspecified
    private var isDark = false
    private lateinit var indication: Indication

    private fun show(settings: Settings) {
        this.settings = settings
        compose.setContent {
            WorldClockTheme(this.settings) {
                colors = MaterialTheme.colorScheme
                widgetColors = LocalWidgetColors.current
                style = LocalTextStyle.current
                contentColor = LocalContentColor.current
                isDark = ThemeExtras.isDark
                ProvideTextScale(maxScale = 1.3f) { indication = LocalIndication.current }
            }
        }
        compose.waitForIdle()
    }

    private fun change(settings: Settings) {
        compose.runOnIdle { this.settings = settings }
        compose.waitForIdle()
    }

    /**
     * The colors of the Flutter app on Android 15 without a wallpaper, which is what Robolectric
     * runs.
     */
    private fun flutterColors(isDark: Boolean): Map<String, String> {
        val reference = designReference("colors")
        val palettes = reference.getValue("palettes").jsonObject
        val (_, light, dark) = palettes.getValue("default").jsonArray.map { it.text }
        val roles = reference.getValue("roles").jsonArray.map { it.text }
        return roles.zip((if (isDark) dark else light).split(' ')).toMap()
    }

    @Test
    fun `the colors are those of the device unless a custom color is chosen`() {
        show(Settings(colorIndex = 9, customColor = seedColors[9]))
        assertEquals(flutterColors(isDark = false), colors.roles())

        change(settings.copy(themeMode = ThemeMode.Dark))
        assertEquals(flutterColors(isDark = true), colors.roles())

        change(settings.copy(themeMode = ThemeMode.Light, useCustomColor = true))
        assertEquals(seedColorScheme(seedColors[9], isDark = false).roles(), colors.roles())
    }

    @Test
    fun `a device without Material You has the custom color`() {
        onAndroid(30) { show(Settings()) }
        assertEquals(seedColorScheme(seedColors[4], isDark = false).roles(), colors.roles())
    }

    @Test
    @Config(qualifiers = "night")
    fun `the mode of the system counts only without one of the app`() {
        show(Settings(useCustomColor = true))
        assertTrue(isDark)
        assertEquals(seedColorScheme(settings.customColor, isDark = true).roles(), colors.roles())
        assertFalse(bars().isAppearanceLightStatusBars)
        assertFalse(bars().isAppearanceLightNavigationBars)

        change(settings.copy(themeMode = ThemeMode.Light))
        assertFalse(isDark)
        assertEquals(seedColorScheme(settings.customColor, isDark = false).roles(), colors.roles())
        assertTrue(bars().isAppearanceLightStatusBars)
        assertTrue(bars().isAppearanceLightNavigationBars)
    }

    private fun bars() = compose.activity.window.let { WindowCompat.getInsetsController(it, it.decorView) }

    @Test
    fun `a text without a style looks like on a page of the Flutter app`() {
        show(Settings())
        assertEquals(Density(compose.activity).textStyle(TextRole.BodyMedium), style)
        assertEquals(colors.onSurface, contentColor)
    }

    @Test
    fun `what is pressed turns grey as in the Flutter app, also below a limit for texts`() {
        show(Settings(themeMode = ThemeMode.Light))
        assertEquals(InkWellIndication(isDark = false), indication)
        change(settings.copy(themeMode = ThemeMode.Dark))
        assertEquals(InkWellIndication(isDark = true), indication)
    }

    @Test
    fun `the colors fade, but not those of the home screen widgets`() {
        compose.mainClock.autoAdvance = false
        show(Settings(useCustomColor = true))
        assertTrue(colors.surface.red > 0.9f)
        change(settings.copy(themeMode = ThemeMode.Dark))
        compose.mainClock.advanceTimeBy(100)
        assertTrue("${colors.surface}", colors.surface.red in 0.3f..0.7f)
        val dark = seedColorScheme(settings.customColor, isDark = true)
        assertEquals(dark.primary.toArgb(), widgetColors.secondary)

        compose.mainClock.advanceTimeBy(200)
        assertEquals(dark.roles(), colors.roles())
    }
}
