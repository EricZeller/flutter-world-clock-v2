package de.ericz.worldclockv2.ui.theme

import android.app.Application
import android.app.UiModeManager
import android.content.res.Resources
import android.content.res.TypedArray
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.core.content.res.use
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.ThemeMode
import de.ericz.worldclockv2.data.seedColors
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.theme.color.seedColorScheme
import de.ericz.worldclockv2.ui.theme.color.systemColorScheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.fakes.RoboSplashScreen
import org.robolectric.shadows.ShadowBuild

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31, 35])
class SplashTest {
    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    /** One whose Material You colors the app uses on Android 12 as well. */
    @Before
    fun `the device is a Pixel`() = ShadowBuild.setManufacturer("Google")

    private fun Settings.splash(): Resources.Theme =
        resources.newTheme().also { it.applyStyle(splashTheme(resources, this), true) }

    private fun <T> Resources.Theme.read(attribute: Int, value: TypedArray.() -> T): T =
        obtainStyledAttributes(intArrayOf(attribute)).use(value)

    /** The one that most opaque pixels of this [drawable] have. */
    private fun Resources.Theme.colorOf(drawable: Int): Int {
        val image = checkNotNull(resources.getDrawable(drawable, this))
        val bitmap = Bitmap.createBitmap(image.intrinsicWidth, image.intrinsicHeight, Bitmap.Config.ARGB_8888)
        image.setBounds(0, 0, bitmap.width, bitmap.height)
        image.draw(Canvas(bitmap))
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return pixels.filter { it ushr 24 == 0xFF }.groupingBy { it }.eachCount().maxBy { it.value }.key
    }

    @Test
    fun `has the colors of the clocks page for each color, in the mode of the settings`() {
        for (isDeviceDark in listOf(false, true)) for (mode in ThemeMode.entries) {
            RuntimeEnvironment.setQualifiers(if (isDeviceDark) "+night" else "+notnight")
            val isDark = when (mode) {
                ThemeMode.System -> isDeviceDark
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            for (seed in listOf(null) + seedColors) {
                val settings =
                    if (seed == null) Settings(themeMode = mode)
                    else Settings(themeMode = mode, useCustomColor = true, customColor = seed)
                val colors =
                    if (seed != null) seedColorScheme(seed, isDark)
                    else systemColorScheme(isDark) { resources.getColor(it, null) }
                val splash = settings.splash()
                val case = "$settings, dark device: $isDeviceDark"
                val background = splash.read(android.R.attr.windowSplashScreenBackground) { getColor(0, 0) }
                val content = colors.onPrimaryContainer.toArgb()
                assertEquals(case, colors.primaryContainer.toArgb(), background)
                assertEquals(case, !isDark, splash.read(android.R.attr.windowLightStatusBar) { getBoolean(0, isDark) })
                assertEquals(case, content, splash.colorOf(R.drawable.splash_icon))
                assertEquals(case, content, splash.colorOf(R.drawable.splash_branding))
            }
        }
    }

    /** Android would lose the language chosen for the app, see [SplashColors]. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `does not tell Android the mode of the app`() = uiTest {
        var settings by mutableStateOf(Settings())
        setContent { SplashColors(settings) }
        val manager = shadowOf(checkNotNull(activity).getSystemService(UiModeManager::class.java))
        val before = manager.applicationNightMode
        for (mode in listOf(ThemeMode.Dark, ThemeMode.Light, ThemeMode.System)) {
            settings = Settings(themeMode = mode)
            waitForIdle()
            assertEquals("$mode", before, manager.applicationNightMode)
        }
    }

    @Test
    @Config(sdk = [31])
    fun `has the stored color where the app does not use those of the device`() {
        ShadowBuild.setManufacturer("Fairphone")
        ShadowBuild.setBrand("Fairphone")
        assertEquals(R.style.Splash_3F51B5, splashTheme(resources, Settings()))
        val switchedOff = Settings(useCustomColor = false, customColor = seedColors[8])
        assertEquals(R.style.Splash_009688, splashTheme(resources, switchedOff))
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `Android gets the theme of the next start with each color and mode that is chosen`() = uiTest {
        var settings by mutableStateOf(Settings())
        setContent { SplashColors(settings) }
        val splash = checkNotNull(activity).splashScreen as RoboSplashScreen
        for ((changed, theme) in listOf(
            settings to R.style.LaunchTheme,
            Settings(useCustomColor = true, customColor = seedColors[8]) to R.style.Splash_009688,
            Settings(useCustomColor = false, customColor = seedColors[8]) to R.style.LaunchTheme,
            Settings(themeMode = ThemeMode.Dark) to R.style.Splash_Dark,
            Settings(ThemeMode.Light, useCustomColor = true, customColor = seedColors[8]) to R.style.Splash_009688_Light,
        )) {
            settings = changed
            waitForIdle()
            assertEquals("$changed", theme, splash.splashScreenTheme)
        }
    }

    @Test
    fun `shows the icon and the name in these colors`() {
        val splash = Settings().splash()
        for ((attribute, drawable) in listOf(
            android.R.attr.windowSplashScreenAnimatedIcon to R.drawable.splash_icon,
            android.R.attr.windowSplashScreenBrandingImage to R.drawable.splash_branding,
        )) {
            assertEquals(drawable, splash.read(attribute) { getResourceId(0, 0) })
        }
    }

    @Test
    fun `has the color of the device for a color that cannot be chosen any more`() {
        val old = Settings(useCustomColor = true, customColor = 0xFF123456.toInt())
        assertEquals(R.style.LaunchTheme, splashTheme(resources, old))
    }
}
