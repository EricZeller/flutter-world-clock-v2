package de.ericz.worldclockv2.ui.cities

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.LogicReference
import de.ericz.worldclockv2.testing.text
import de.ericz.worldclockv2.ui.components.SearchableDropdownState
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Does step by step what `tools/reference/dialogs_reference_test.dart` did in the real dialog and
 * compares what both show after each step.
 */
class CustomCityStepsTest {
    private val reference = LogicReference.load("dialogs_steps")

    @Test
    fun `a new city is entered as in Dart`() {
        for (steps in reference.list("adding")) replay(bundledState(), steps)
    }

    @Test
    fun `a city of an older version is edited as in Dart`() {
        for ((trace, steps) in reference.map("editing")) {
            val (country, flag, timeZone) = trace.substringBefore(':').split('|')
            replay(bundledState(editing = custom(country, flag, timeZone)), steps)
        }
    }

    private fun replay(state: CustomCityState, steps: JsonElement) {
        val user = User(state)
        val done = mutableListOf<String>()
        for (step in DialogStep.all(steps)) {
            user.does(step.action)
            done += step.action
            assertEquals("after ${done.joinToString()}", step.state, user.sees())
        }
    }

    /** Does with the state of the dialog what the dialog does with it. */
    private class User(private val state: CustomCityState) {
        /** The menu whose field or arrow was used last, which gets the keys. */
        private var focused: SearchableDropdownState? = null
        private var isInField = false

        private fun menu(name: String) = if (name == "country") state.countryMenu else state.zoneMenu

        private fun enter(menu: SearchableDropdownState) {
            focused = menu
            isInField = true
            listOf(state.countryMenu, state.zoneMenu).filter { it != menu }.forEach { it.close() }
        }

        fun does(step: String) {
            val argument = step.substringAfter(' ', "")
            // The time zone cannot be entered before the country.
            if (argument.substringBefore(' ') == "zone" && state.country == null) return
            when (step.substringBefore(' ')) {
                "" -> Unit
                "name" -> {
                    leaveMenus()
                    state.name.setTextAndPlaceCursorAtEnd(argument)
                }
                "type" -> {
                    val menu = menu(argument.substringBefore(' '))
                    // The Dart test types without a tap, which leaves the menu of another field open.
                    focused = menu
                    isInField = true
                    menu.type(argument.substringAfter(' ', ""))
                }
                "tap" -> menu(argument).let {
                    enter(it)
                    it.toggle()
                }
                "arrow" -> menu(argument).let {
                    it.toggle()
                    if (it.isOpen) {
                        focused = it
                        isInField = false
                    }
                }
                "pick" -> listOf(state.countryMenu, state.zoneMenu).single { it.isOpen }.pick(argument)
                "outside" -> listOf(state.countryMenu, state.zoneMenu).forEach { it.close() }
                "enter" -> {
                    focused?.submit()
                    isInField = false
                }
                "down" -> focused?.move(1)
                "up" -> focused?.move(-1)
                "escape" -> focused?.close()
                "language" -> state.relabel(LogicData.placeNames(argument))
                else -> error("unknown step $step")
            }
        }

        private fun leaveMenus() {
            listOf(state.countryMenu, state.zoneMenu).forEach { it.close() }
            focused = null
            isInField = false
        }

        fun sees(): List<String?> {
            val menus = listOf("country" to state.countryMenu, "zone" to state.zoneMenu)
            val open = menus.filter { it.second.isOpen }
            val menu = open.lastOrNull()?.second
            return listOf(
                open.lastOrNull()?.first,
                "${menu?.shown?.size ?: 0}",
                menu?.shown.orEmpty().take(6).joinToString(", ") { it.label },
                menu?.highlighted?.let { menu.shown[it].label },
                state.countryMenu.text,
                state.zoneMenu.text,
                state.country?.flag,
                state.timeZone,
                "${state.unknownCountry != null}",
                "${state.isZoneForeign}",
                "${state.canSave}",
            )
        }
    }
}

/** A step of the reference and what the dialog shows after it. */
internal class DialogStep(row: List<String?>) {
    val action = row[0]!!

    /** The field whose menu is open. */
    val open = row[1]

    /** How many entries the menu has. */
    val count = row[2]!!.toInt()

    /** The first six of them. */
    val labels = row[3]!!

    /** The entry at the top of the menu. */
    val scrolledTo = row[5]?.toInt()
    val country = row[6]
    val timeZone = row[7]

    /** Whether there is one at the country and at the time zone. */
    val errors = listOf(row[10].toBoolean(), row[11].toBoolean())
    val canSave = row[12].toBoolean()
    val focused = row[13]

    /** Everything that is up to [CustomCityState]: not where the menu is scrolled to, nor the focus. */
    val state: List<String?> = row.slice(listOf(1, 2, 3, 4, 6, 7, 8, 9, 10, 11, 12))

    companion object {
        fun all(steps: JsonElement): List<DialogStep> =
            steps.jsonArray.map { row -> DialogStep(row.jsonArray.map { it.text }) }
    }
}
