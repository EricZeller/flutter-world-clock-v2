package de.ericz.worldclockv2.ui.about

import android.content.Intent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.BuildConfig
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.SectionsReference
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.TextLook
import de.ericz.worldclockv2.testing.assertLooks
import de.ericz.worldclockv2.testing.assertSamePlaces
import de.ericz.worldclockv2.testing.elements
import de.ericz.worldclockv2.testing.keyboard
import de.ericz.worldclockv2.testing.picture
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.squareBefore
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.theme.AppFont
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AboutPageTest {
    private var backs = 0
    private lateinit var view: View
    private lateinit var colors: ColorScheme
    private var barColor = 0
    private var tintedBarColor = 0

    private fun AndroidComposeUiTest<ComponentActivity>.showPage(
        insets: WindowInsetsCompat = keyboard(height = 0),
    ) {
        val app = TestApp(this, preferences = SectionsReference.preferences)
        app.insets = insets
        setAppContent(app) {
            view = LocalView.current
            colors = MaterialTheme.colorScheme
            barColor = colors.primaryContainer.toArgb()
            val tint = colors.surfaceTint.copy(alpha = 0.08f)
            tintedBarColor = tint.compositeOver(colors.primaryContainer).toArgb()
            Box(Modifier.testTag("page")) { AboutPage(onBack = { backs++ }) }
        }
        waitForIdle()
    }

    private fun AndroidComposeUiTest<ComponentActivity>.scrollBy(distance: Float) {
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> assertTrue(scroll(0f, distance)) }
        waitForIdle()
    }

    @Test
    fun `credits the data sources with their licenses`() = uiTest {
        showPage()
        onNodeWithText("Data sources").assertExists()
        val sources = listOf(
            "GeoNames", "Unicode CLDR", "IANA Time Zone Database", "flagpedia.net", "wttr.in", "Google Fonts",
        )
        for (source in sources) onAllNodes(hasText(source) and hasClickAction()).assertCountEquals(1)
        // The license of GeoNames.
        onAllNodesWithText("CC BY 4.0", substring = true).assertCountEquals(1)
        onAllNodesWithText("SIL Open Font License", substring = true).assertCountEquals(1)
        onAllNodesWithContentDescription("Open website").assertCountEquals(sources.size)
    }

    /** The Dart tests check how the version is read from pubspec.yaml; here it is that of the build. */
    @Test
    fun `shows the version without a build number`() = uiTest {
        showPage()
        onNodeWithText("Current version: v${BuildConfig.VERSION_NAME}").assertExists()
        assertFalse(BuildConfig.VERSION_NAME.contains('+'))
        onNodeWithText("World Clock shows the time and weather", substring = true).assertExists()
    }

    @Test
    fun `each source opens its site in the browser`() = uiTest {
        showPage()
        val sites = mapOf(
            "GeoNames" to "https://www.geonames.org",
            "Unicode CLDR" to "https://cldr.unicode.org",
            "IANA Time Zone Database" to "https://www.iana.org/time-zones",
            "flagpedia.net" to "https://flagpedia.net",
            "wttr.in" to "https://wttr.in",
            "Google Fonts" to "https://fonts.google.com",
        )
        for ((source, site) in sites) {
            onNodeWithText(source).performScrollTo().performClick()
            waitForIdle()
            val intent = shadowOf(activity).nextStartedActivity
            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertEquals(site, intent.dataString)
            assertFalse("not in a custom tab", intent.hasExtra("android.support.customtabs.extra.SESSION"))
        }
    }

    @Test
    fun `shows the address of a site that no app can open`() = uiTest {
        showPage()
        shadowOf(activity!!.application).checkActivities(true)
        onNodeWithText("GeoNames").performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Could not open https://www.geonames.org").assertIsDisplayed()
    }

    @Test
    fun `texts, icons and dividers look like in the Flutter app`() = uiTest {
        showPage()
        val color = colors.onSurface
        val heading = TextLook(24f, color, font = AppFont.Pacifico)
        val body = TextLook(18f, color)
        fun text(@StringRes id: Int) = checkNotNull(activity).getString(id)
        assertLooks(
            "About" to TextLook(24f, colors.onPrimaryContainer, font = AppFont.Pacifico),
            "World Clock v2" to heading,
            "Current version: v${BuildConfig.VERSION_NAME}" to TextLook(20f, color),
            text(R.string.about_description) to body,
            "License" to heading,
            text(R.string.license_description) to body,
            "Data sources" to heading,
            text(R.string.data_sources_description) to body,
            "GeoNames" to TextLook(18f, color, FontWeight.Bold),
            "Contact" to heading,
            text(R.string.contact_description) to body,
        )
        with(picture("sections/looks-about", onNodeWithTag("page"))) {
            assertColor(colors.surfaceContainer, 5.dp, 900.dp)
            val source = onNodeWithText("GeoNames").getBoundsInRoot()
            val end = source.copy(left = source.right).squareBefore(24.dp, 0.dp)
            assertIcon(R.drawable.ic_open_in_new, color, end)
            val description = onNodeWithText(text(R.string.about_description)).getBoundsInRoot()
            val license = onNodeWithText("License").getBoundsInRoot()
            val line = colors.outlineVariant
            assertDivider(line, description.bottom, license.top, height = 60.dp, indent = 16.dp)
        }
    }

    @Test
    fun `the button in the app bar leads back`() = uiTest {
        showPage()
        onNodeWithContentDescription("Back").performClick()
        waitForIdle()
        assertEquals(1, backs)
        assertEquals("cannot be felt", -1, shadowOf(view).lastHapticFeedbackPerformed())
    }

    @Test
    fun `the app bar is tinted while the page is scrolled`() = uiTest {
        showPage(keyboard(height = 0, statusBar = 128))
        assertNotEquals(barColor, tintedBarColor)
        fun colorOfBar() = screenshot("sections/about-tint", onNodeWithTag("page")).getPixel(300, 20)
        assertEquals(Color(barColor), Color(colorOfBar()))
        scrollBy(300f)
        assertEquals(Color(tintedBarColor), Color(colorOfBar()))
        scrollBy(-300f)
        assertEquals(Color(barColor), Color(colorOfBar()))
    }

    @Test
    fun `everything is where it is in the Flutter app`() {
        for (name in listOf("en-light", "de-dark", "en-320-font2", "en-700", "en-land", "en-tablet")) {
            val reference = SectionsReference(name)
            uiTest(reference.screen, reference.language, reference.isDark, reference.fontScale) {
                val bottom = 63
                showPage(keyboard(height = 0, statusBar = reference.statusBar, navigationBar = bottom))
                screenshot("sections/about-$name", onNodeWithTag("page"))
                // The version is another one.
                val expected = reference.elements("about").filter { "1.14.1" !in it.label }
                // Each line of text is a whole number of pixels high here, which adds up down the page.
                assertSamePlaces(expected, elements()) { 4 }

                scrollBy(100_000f)
                screenshot("sections/about-end-$name", onNodeWithTag("page"))
                val end = onNodeWithText(checkNotNull(activity).getString(R.string.contact_description))
                assertEquals(
                    "$name ends above the system bar",
                    checkNotNull(activity).window.decorView.height - bottom - with(density) { 16.dp.toPx() },
                    end.fetchSemanticsNode().boundsInRoot.bottom,
                    1f,
                )
            }
        }
    }

    @Test
    fun `keeps clear of a cutout and a system bar at the side only once`() = uiTest(Screen.Narrow) {
        showPage(
            WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(80, 0, 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 100, 0))
                .build(),
        )
        val space = with(density) { 16.dp.roundToPx() }
        val width = checkNotNull(activity).window.decorView.width
        fun boundsOf(text: String) = onNodeWithText(text).performScrollTo().fetchSemanticsNode().boundsInRoot
        assertEquals(80f + space, boundsOf("License").left, 1f)
        assertEquals(80f + space, boundsOf("GeoNames").left, 1f)
        assertEquals(width - 100f - space, boundsOf("GeoNames").right, 1f)
    }

    @Test
    fun `screen readers hear a source once, with what a tap does`() = uiTest {
        showPage()
        onAllNodes(hasText("GeoNames") and hasClickAction() and hasContentDescription("Open website"))
            .assertCountEquals(1)
    }
}
