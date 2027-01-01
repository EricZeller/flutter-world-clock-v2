package de.ericz.worldclockv2.ui

import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.PrefKeys
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.home.rememberHomeWidgetSync
import de.ericz.worldclockv2.ui.settings.SettingsPage
import de.ericz.worldclockv2.ui.settings.rememberSettingsPageState
import de.ericz.worldclockv2.ui.settings.seedColorNames
import de.ericz.worldclockv2.ui.theme.color.seedColorScheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class CustomColorTest {
    /** Both are stored together and only differ once the list of colors has changed. */
    @Test
    fun `widgets are drawn in the stored color, while the settings name the one at the stored place`() = uiTest {
        val color = 0xFF123456
        val app = TestApp(
            this,
            preferences = mapOf(
                PrefKeys.USE_CUSTOM_COLOR to true, PrefKeys.CUSTOM_COLOR to color, PrefKeys.COLOR_INDEX to 9L,
            ),
        )
        lateinit var updateWidgets: () -> Unit
        setAppContent(app) {
            updateWidgets = rememberHomeWidgetSync()
            SettingsPage(rememberSettingsPageState(), onShowAbout = {}, onShowWidgetSettings = {}, onRestored = {})
        }
        onNodeWithText("Select color").assertTextEquals("Select color", seedColorNames[9])

        runOnIdle { updateWidgets() }
        waitForIdle()
        val scheme = seedColorScheme(color.toInt(), isDark = false)
        assertEquals(
            listOf(scheme.primaryContainer, scheme.onPrimaryContainer, scheme.primary)
                .map { "#%08x".format(it.toArgb()) },
            listOf("bgColor", "primaryColor", "secondaryColor").map { app.widgets.current[it] },
        )
    }
}
