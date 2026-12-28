package de.ericz.worldclockv2.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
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
import de.ericz.worldclockv2.data.WeatherFailure
import de.ericz.worldclockv2.testing.Element
import de.ericz.worldclockv2.testing.SectionsReference
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.assertSamePlaces
import de.ericz.worldclockv2.testing.elements
import de.ericz.worldclockv2.testing.keyboard
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.topOf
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
        onDevices("en-light", "de-dark", "en-320-font2", "en-700", "en-land", "en-tablet") { name, reference, app ->
            val expected = reference.elements("home")
            val page = reference.page
            val hasWeather = reference.city == SectionsReference.berlin
            setAppContent(app) {
                val (width, end) = with(LocalDensity.current) { page.width.toDp() to page.bottom.toDp() }
                Box(
                    Modifier.testTag("page").fillMaxWidth().height(end).clipToBounds()
                        .background(MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Column(
                        Modifier.offset { IntOffset(page.left, expected.first().top) }
                            .requiredWidth(width)
                            .wrapContentHeight(Alignment.Top, unbounded = true),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        WeatherSection(
                            reference.city,
                            SectionsReference.report.takeIf { hasWeather },
                            if (reference.isOffline) WeatherFailure.Network else null,
                            isLoading = false,
                            onClick = {},
                        )
                        Spacer(Modifier.height(24.dp))
                        LocalTimeSection(reference.city)
                    }
                }
            }
            waitForIdle()
            screenshot("sections/home-$name", onNodeWithTag("page"))
            val weather = expected.first()
            assertSamePlaces(expected.drop(1) + if (hasWeather) weather else textOf(weather), elements())
        }

    /** Without weather the line is no button and only its text an element here, not the icon and the space around. */
    private fun AndroidComposeUiTest<ComponentActivity>.textOf(line: Element): Element = with(density) {
        line.copy(
            left = line.left + (16 + 20 + 8).dp.roundToPx(),
            top = line.top + 10.dp.roundToPx(),
            right = line.right - 16.dp.roundToPx(),
            bottom = line.bottom - 10.dp.roundToPx(),
        )
    }

    @Test
    fun `the forecast`() = onDevices(
        "en-light", "de-dark", "en-320-font2", "en-700", "en-land", "en-tablet",
    ) { name, reference, app ->
        setAppContent(app) {
            ForecastSheet(SectionsReference.berlin, SectionsReference.report, isOffline = true, onDismiss = {})
        }
        waitForIdle()
        screenshot("sections/forecast-$name", onNode(isDialog()))
        assertSamePlaces(reference.elements("forecast"), elements())

        if (reference.has("forecastEnd")) {
            // Taken somewhere on the way to the end.
            val scrolled = reference.elements("forecastEnd")
            val handle = scrolled.first()
            val first = scrolled.first { it.top > handle.bottom }
            val distance = topOf(first.label) - first.top
            onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
                .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> assertTrue(scroll(0f, distance)) }
            waitForIdle()
            screenshot("sections/forecast-end-$name", onNode(isDialog()))
            assertSamePlaces(scrolled, elements())
        }
    }
}
