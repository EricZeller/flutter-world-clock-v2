package de.ericz.worldclockv2.ui.cities

import android.view.KeyEvent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performImeAction
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.LogicReference
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.LocalPlaceNames
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The steps of [CustomCityStepsTest], done with fingers and keys in the dialog on the screen. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class CustomCityDialogStepsTest {
    private val reference = LogicReference.load("dialogs_steps")
    private var language by mutableStateOf("en")
    private var editing by mutableStateOf<City?>(null)
    private var round by mutableIntStateOf(0)

    @Test
    fun `a new city is entered as in the Flutter app`() = uiTest {
        showDialog()
        for (steps in reference.list("adding")) {
            restart()
            replay(steps)
        }
    }

    @Test
    fun `a city of an older version is edited as in the Flutter app`() = uiTest {
        showDialog()
        for ((trace, steps) in reference.map("editing")) {
            val (country, flag, timeZone) = trace.substringBefore(':').split('|')
            restart(custom(country, flag, timeZone))
            replay(steps)
        }
    }

    private fun PageTest.showDialog() = setAppContent(TestApp(this)) {
        CompositionLocalProvider(LocalPlaceNames provides LogicData.placeNames(language)) {
            key(round) {
                CustomCityDialog(LogicData.cities, allCountryZones, editing, onSave = {}, onDismiss = {})
            }
        }
    }

    private fun PageTest.restart(city: City? = null) {
        language = "en"
        editing = city
        round++
        waitForIdle()
    }

    private fun PageTest.replay(steps: JsonElement) {
        val done = mutableListOf<String>()
        for (step in DialogStep.all(steps)) {
            does(step.action)
            done += step.action
            val case = "after ${done.joinToString()}"
            val expected = listOf(step.open, step.country, step.timeZone, step.errors, step.canSave)
            assertEquals(case, expected, sees())
            assertEquals("the focus $case", step.focused, focused())
            if (step.open != null) assertMenu(case, step)
        }
    }

    private fun PageTest.does(step: String) {
        val argument = step.substringAfter(' ', "")
        when (step.substringBefore(' ')) {
            "" -> Unit
            "name" -> {
                tap(field(DialogField.Name))
                type(DialogField.Name, argument)
            }
            "type" -> {
                val field = dialogField(argument.substringBefore(' '))
                // The time zone cannot be entered before the country.
                val isEnabled = SemanticsProperties.Disabled !in field(field).fetchSemanticsNode().config
                if (isEnabled) type(field, argument.substringAfter(' ', ""))
            }
            "tap" -> tap(field(dialogField(argument)))
            "arrow" -> tap(arrow(dialogField(argument)))
            "pick" -> pick(argument)
            "outside" -> tap(onNodeWithText("Add custom city"))
            "enter" -> {
                val field = focused()
                if (field == null) press(KeyEvent.KEYCODE_ENTER)
                else field(dialogField(field)).performImeAction()
            }
            "down" -> press(KeyEvent.KEYCODE_DPAD_DOWN)
            "up" -> press(KeyEvent.KEYCODE_DPAD_UP)
            "escape" -> press(KeyEvent.KEYCODE_ESCAPE)
            "language" -> language = argument
            else -> error("unknown step $step")
        }
        waitForIdle()
    }

    private fun PageTest.focused(): String? = listOf("name", "country", "zone").firstOrNull {
        field(dialogField(it)).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused) == true
    }

    private fun PageTest.sees(): List<Any?> = listOf(
        listOf("country", "zone").firstOrNull {
            arrow(dialogField(it)).fetchSemanticsNode().config[SemanticsProperties.Selected]
        },
        typedText(DialogField.Country),
        typedText(DialogField.TimeZone),
        listOf(errorOf(DialogField.Country) != null, errorOf(DialogField.TimeZone) != null),
        SemanticsProperties.Disabled !in onNodeWithText("Add").fetchSemanticsNode().config,
    )

    private fun PageTest.assertMenu(case: String, step: DialogStep) {
        assertEquals("the menu $case", 1, onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().size)
        val entries = menuEntries()
        assertEquals("the number of entries $case", step.count == 0, entries.isEmpty())
        if (step.count == 0) return
        if (step.scrolledTo == 0) {
            val first = entries.take(6).joinToString(", ")
            assertTrue("$first $case", step.labels.startsWith(first))
        } else if (step.open == "country") {
            val countries = countryOptions(LogicData.cities, allCountryZones, LogicData.placeNames(language))
            assertEquals("the first entry $case", countries[step.scrolledTo!!].label, entries.first())
        }
    }
}
