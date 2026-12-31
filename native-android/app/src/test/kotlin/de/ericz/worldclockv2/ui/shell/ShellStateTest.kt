package de.ericz.worldclockv2.ui.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellStateTest {
    private var mayLeaveSettings = true
    private val state = ShellState { mayLeaveSettings }

    @Test
    fun `builds a tab only once it is opened`() {
        assertEquals(setOf(Tab.Clocks), state.opened)
        state.select(Tab.Cities)
        assertEquals(setOf(Tab.Clocks, Tab.Cities), state.opened)
        state.select(Tab.Clocks)
        assertEquals(setOf(Tab.Clocks, Tab.Cities), state.opened)
    }

    @Test
    fun `edited favorites are read again when the clocks are shown`() {
        state.select(Tab.Cities)
        state.onFavoritesChanged(Tab.Cities)
        state.onFavoritesChanged(Tab.Cities)
        assertEquals(0, state.favoritesRevision)
        state.select(Tab.Clocks)
        assertEquals(1, state.favoritesRevision)
        state.select(Tab.Cities)
        state.select(Tab.Clocks)
        assertEquals(1, state.favoritesRevision)
    }

    @Test
    fun `edited favorites are read again when the app is left`() {
        state.select(Tab.Cities)
        state.onFavoritesChanged(Tab.Cities)
        state.onInactive()
        assertEquals(1, state.favoritesRevision)
        assertEquals("the settings are not concerned", 0, state.settingsRevision)
    }

    @Test
    fun `favorites saved after the app was left are read at once`() {
        state.select(Tab.Cities)
        state.onInactive()
        state.onFavoritesChanged(Tab.Cities)
        assertEquals(1, state.favoritesRevision)
        state.onActive()
        state.onFavoritesChanged(Tab.Cities)
        assertEquals("back in the app they wait again", 1, state.favoritesRevision)
    }

    /** The widgets show the temperature in the unit that was just chosen. */
    @Test
    fun `leaving the app from the settings counts as leaving them`() {
        state.onInactive()
        state.select(Tab.Settings)
        assertEquals(0, state.settingsRevision)
        state.onInactive()
        assertEquals(1, state.settingsRevision)
        assertEquals(Tab.Settings, state.selected)
        mayLeaveSettings = false
        state.onInactive()
        assertEquals("also with a server that is not saved", 2, state.settingsRevision)
    }

    @Test
    fun `favorites saved after the change of the tab are read at once`() {
        state.onFavoritesChanged(Tab.Cities)
        assertEquals(1, state.favoritesRevision)
    }

    /** The pages start anew with it and read the favorites then. */
    @Test
    fun `an edit before a restored backup is not read once more`() {
        state.select(Tab.Cities)
        state.onFavoritesChanged(Tab.Cities)
        state.select(Tab.Settings)
        state.onRestored()
        state.select(Tab.Clocks)
        assertEquals(0, state.favoritesRevision)
        state.select(Tab.Cities)
        state.onFavoritesChanged(Tab.Cities)
        state.select(Tab.Clocks)
        assertEquals("but one after it", 1, state.favoritesRevision)
    }

    @Test
    fun `the map and the list of the cities read at once what the other has changed`() {
        state.select(Tab.Map)
        state.onFavoritesChanged(Tab.Map)
        assertEquals(listOf(0, 1), listOf(state.mapRevision, state.citiesRevision))
        state.select(Tab.Cities)
        repeat(2) { state.onFavoritesChanged(Tab.Cities) }
        assertEquals(listOf(2, 1), listOf(state.mapRevision, state.citiesRevision))
        assertEquals("the clocks wait until they are shown", 0, state.favoritesRevision)
    }

    @Test
    fun `an unsaved server keeps the settings open`() {
        state.select(Tab.Settings)
        mayLeaveSettings = false
        state.select(Tab.Clocks)
        assertEquals(Tab.Settings, state.selected)
        assertEquals(0, state.settingsRevision)
        assertFalse(state.openForTap(isEntryOpen = false) {})
        mayLeaveSettings = true
        state.select(Tab.Clocks)
        assertEquals(Tab.Clocks, state.selected)
        assertEquals(1, state.settingsRevision)
    }

    @Test
    fun `selecting the shown tab changes nothing`() {
        state.select(Tab.Settings)
        mayLeaveSettings = false
        state.select(Tab.Settings)
        assertEquals(Tab.Settings, state.selected)
        assertEquals(0, state.settingsRevision)
    }

    /** On the map the Flutter app closes it. */
    @Test
    fun `a tapped widget does not throw away what is being entered`() {
        var closed = 0
        for (tab in listOf(Tab.Map, Tab.Cities)) {
            state.select(tab)
            assertFalse(state.openForTap(isEntryOpen = true) { closed++ })
            assertEquals(tab, state.selected)
            assertEquals(0, closed)
        }
        assertTrue(state.openForTap(isEntryOpen = false) { closed++ })
        assertEquals(Tab.Clocks, state.selected)
        assertEquals(1, closed)
    }

    @Test
    fun `a tapped widget closes what is open above any tab`() {
        var closed = 0
        for (tab in Tab.entries) {
            state.select(tab)
            assertTrue(state.openForTap(isEntryOpen = false) { closed++ })
            assertEquals(Tab.Clocks, state.selected)
        }
        assertEquals(4, closed)
    }

    /** Else each tap would put another question about the server on top of the last. */
    @Test
    fun `a tapped widget closes the last question about the server before the next one`() {
        val open = mutableListOf<String>()
        val state = ShellState { false.also { open += "question" } }
        state.select(Tab.Settings)
        repeat(3) {
            assertFalse(state.openForTap(isEntryOpen = false, closeAll = open::clear))
            assertEquals(listOf("question"), open)
        }
    }
}
