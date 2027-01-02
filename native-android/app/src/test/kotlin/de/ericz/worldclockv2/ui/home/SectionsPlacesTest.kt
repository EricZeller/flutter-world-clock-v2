package de.ericz.worldclockv2.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.WeatherFailure
import de.ericz.worldclockv2.testing.Element
import de.ericz.worldclockv2.testing.SectionsReference
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.assertSamePlaces
import de.ericz.worldclockv2.testing.elements
import de.ericz.worldclockv2.testing.keyboard
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.testing.withDeviceZone
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** Compares where everything is with the Flutter app, with the same weather at the same time. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SectionsPlacesTest {
    private fun onDevices(
        vararg names: String,
        test: AndroidComposeUiTest<ComponentActivity>.(name: String, SectionsReference, TestApp) -> Unit,
    ) = withDeviceZone("Europe/Berlin") {
        for (name in names) {
            val reference = SectionsReference(name)
            uiTest(reference.screen, reference.language, reference.isDark, reference.fontScale) {
                val app = TestApp(this, preferences = SectionsReference.preferences, start = reference.time)
                app.insets = keyboard(height = 0, statusBar = reference.statusBar)
                test(name, reference, app)
            }
        }
    }

    @Test
    fun `the weather and the local time`() =
        onDevices("en-light", "de-dark", "de-font2", "en-320", "en-tablet", "de-tablet-dark") { name, reference, app ->
            val expected = reference.elements("home")
            val weather = expected.first()
            setAppContent(app) {
                Box(Modifier.testTag("page").fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer)) {
                    // Where the page has them: in the middle of a phone, or of 600 dp beside the list of cities.
                    val width = if (weather.left > 1000) 600.dp else 411.dp.takeIf { weather.right > 800 } ?: 320.dp
                    val left = (weather.left + weather.right) / 2 - with(LocalDensity.current) { width.roundToPx() } / 2
                    Column(
                        Modifier.offset { IntOffset(left, weather.top) }.requiredWidth(width),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        WeatherSection(
                            SectionsReference.berlin,
                            SectionsReference.report,
                            if (reference.isOffline) WeatherFailure.Network else null,
                            isLoading = false,
                            onClick = {},
                        )
                        Spacer(Modifier.height(24.dp))
                        LocalTimeSection(SectionsReference.berlin)
                    }
                }
            }
            waitForIdle()
            screenshot("sections/home-$name", onNodeWithTag("page"))
            assertSamePlaces(expected, elements())
        }

    /** The chips are between the handle, the city, the weather of now and the title of the hours. */
    private fun AndroidComposeUiTest<ComponentActivity>.chipsOf(reference: SectionsReference): List<Element> {
        val nextHours = checkNotNull(activity).getString(R.string.next_hours)
        return reference.elements("forecast").takeWhile { it.label != nextHours }.drop(5)
    }

    /**
     * Compose begins every part of a chip at a whole pixel and Flutter does not. That adds up along a
     * row of [chips], up to 2 pixels with each, and each of their rows is a pixel higher.
     */
    private fun toleranceFor(chips: List<Element>): (Element) -> Int {
        val placeInRow = mutableMapOf<String, Int>()
        var rows = 0
        var place = 0
        chips.forEachIndexed { index, chip ->
            val isInSameRow = index > 0 && chip.left > chips[index - 1].left
            if (!isInSameRow) rows++
            place = if (isInSameRow) place + 1 else 1
            placeInRow[chip.label] = place
        }
        return { element -> placeInRow[element.label]?.let { maxOf(6, 2 * it) } ?: maxOf(3, rows) }
    }

    @Test
    fun `the forecast`() = onDevices(
        "en-light", "de-dark", "de-font2", "en-320", "fr-320-font13", "en-land", "en-tablet", "de-tablet-dark",
    ) { name, reference, app ->
        setAppContent(app) {
            ForecastSheet(SectionsReference.berlin, SectionsReference.report, reference.isOffline, onDismiss = {})
        }
        waitForIdle()
        screenshot("sections/forecast-$name", onNode(isDialog()))
        val tolerance = toleranceFor(chipsOf(reference))
        assertSamePlaces(reference.elements("forecast"), elements(), tolerance)

        // In French the first letters of "Aujourd'hui" just fit into a line here and just do not in
        // Flutter, which counts the space behind the last one, so the day takes two lines and not three.
        if (name in setOf("de-font2", "en-320")) {
            onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
                .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> assertTrue(scroll(0f, 100_000f)) }
            waitForIdle()
            screenshot("sections/forecast-end-$name", onNode(isDialog()))
            assertSamePlaces(reference.elements("forecastEnd"), elements(), tolerance)
        }
    }
}
