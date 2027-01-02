package de.ericz.worldclockv2.ui.shell

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class Tab { Clocks, Map, Cities, Settings }

/**
 * Which tab is shown and what the tabs have to know about each other.
 * [confirmLeaveSettings] tells whether the settings may be left; it asks to
 * save a changed weather server first.
 */
class ShellState(private val confirmLeaveSettings: () -> Boolean) {
    var selected by mutableStateOf(Tab.Clocks)
        private set

    /** The tabs opened so far; the others are not built yet. */
    var opened by mutableStateOf(setOf(Tab.Clocks))
        private set

    /** Incremented to have the clocks read the favorites again. */
    var favoritesRevision by mutableIntStateOf(0)
        private set

    /** Incremented to have the map read the cities again, which another tab has changed. */
    var mapRevision by mutableIntStateOf(0)
        private set

    /** The same for the list of cities. */
    var citiesRevision by mutableIntStateOf(0)
        private set

    /** Incremented when the settings were left, also for another app. */
    var settingsRevision by mutableIntStateOf(0)
        private set

    /**
     * Counts the restored backups. The pages start anew with each, so none
     * keeps cities that are gone.
     */
    var restores by mutableIntStateOf(0)
        private set

    private var favoritesEdited = false
    private var isInactive = false

    fun select(tab: Tab) {
        if (tab == selected) return
        val leavesSettings = selected == Tab.Settings
        if (leavesSettings && !confirmLeaveSettings()) return
        selected = tab
        opened = opened + tab
        if (leavesSettings) settingsRevision++
        if (tab == Tab.Clocks) reloadEditedFavorites()
    }

    /**
     * The app is left. The home screen widgets show the favorites as well, and
     * the temperature in the unit that was just chosen.
     */
    fun onInactive() {
        isInactive = true
        reloadEditedFavorites()
        if (selected == Tab.Settings) settingsRevision++
    }

    /** The user is back in the app. */
    fun onActive() {
        isInactive = false
    }

    /**
     * The clocks read the favorites again when they are shown or the app is
     * left, not with every edit: each time the home screen widgets are synced
     * as well, which may ask the weather server.
     */
    private fun reloadEditedFavorites() {
        if (!favoritesEdited) return
        favoritesEdited = false
        favoritesRevision++
    }

    /** The tab [from] has stored favorites or custom cities. */
    fun onFavoritesChanged(from: Tab) {
        favoritesEdited = true
        if (from != Tab.Map) mapRevision++
        if (from != Tab.Cities) citiesRevision++
        // Saving took longer than changing the tab or leaving the app.
        if (selected == Tab.Clocks || isInactive) reloadEditedFavorites()
    }

    fun onRestored() {
        favoritesEdited = false
        restores++
    }

    /**
     * Shows the clocks for the city of a tapped widget, once [closeAll] has
     * closed what is open above the tabs. Returns `false` if the tap is to be
     * ignored: a city or name that is being entered ([isEntryOpen]) is not
     * thrown away, and the settings stay while a changed server is not saved.
     */
    fun openForTap(isEntryOpen: Boolean, closeAll: () -> Unit): Boolean {
        if (isEntryOpen) return false
        closeAll()
        select(Tab.Clocks)
        return selected == Tab.Clocks
    }
}
