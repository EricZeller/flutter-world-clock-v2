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
        state.onFavoritesChanged()
        state.onFavoritesChanged()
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
        state.onFavoritesChanged()
        state.reloadEditedFavorites()
        assertEquals(1, state.favoritesRevision)
    }

    @Test
    fun `favorites saved after the change of the tab are read at once`() {
        state.onFavoritesChanged()
        assertEquals(1, state.favoritesRevision)
    }

    @Test
    fun `an unsaved server keeps the settings open`() {
        state.select(Tab.Settings)
        mayLeaveSettings = false
        state.select(Tab.Clocks)
        assertEquals(Tab.Settings, state.selected)
        assertEquals(0, state.settingsRevision)
        assertFalse(state.openForTap(isModalOpen = false))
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

    @Test
    fun `a tapped widget does not throw away what is being entered in the cities`() {
        state.select(Tab.Cities)
        assertFalse(state.openForTap(isModalOpen = true))
        assertEquals(Tab.Cities, state.selected)
        assertTrue(state.openForTap(isModalOpen = false))
        assertEquals(Tab.Clocks, state.selected)
    }

    @Test
    fun `a tapped widget closes what is open above the other tabs`() {
        assertTrue(state.openForTap(isModalOpen = true))
        state.select(Tab.Settings)
        assertTrue(state.openForTap(isModalOpen = true))
        assertEquals(Tab.Clocks, state.selected)
    }
}
