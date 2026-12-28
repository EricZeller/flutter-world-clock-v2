package de.ericz.worldclockv2.ui.settings

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.SettingsStore
import de.ericz.worldclockv2.data.WeatherService
import de.ericz.worldclockv2.data.WttrServer
import de.ericz.worldclockv2.ui.LocalAppContainer

/**
 * The weather server as it is typed. The navigation shell keeps it, as the tab of the settings cannot be
 * left before a changed server is saved.
 */
@Stable
class SettingsPageState internal constructor(
    private val store: SettingsStore,
    private val weather: WeatherService,
) {
    internal val server = TextFieldState(store.settings.value.wttrServer)

    /** Without the space that keyboards add after a suggestion. */
    private val typedServer get() = server.text.trim().toString()
    private val isServerSaved get() = typedServer == store.settings.value.wttrServer

    /** The stored one counts as valid, although older versions of the app allowed more. */
    internal val isValidServer get() = isServerSaved || WttrServer.isValidUrl(typedServer)

    /** Shown by the page. */
    internal var notice by mutableStateOf<Notice?>(null)

    /** Without effect if the server is not valid, which its field says already. */
    internal fun saveServer() {
        if (isServerSaved) {
            notice = Notice(R.string.no_changes)
        } else if (isValidServer) {
            changeServer(typedServer)
            notice = Notice(R.string.url_saved, R.string.server_success_notice)
        }
    }

    internal fun resetServer() {
        changeServer(Settings.DEFAULT_WTTR_SERVER)
        showStoredServer()
        notice = Notice(R.string.url_restored, R.string.server_success_notice)
    }

    private fun changeServer(server: String) {
        store.setWttrServer(server)
        weather.forgetServerFailures()
    }

    /** Drops what was typed. */
    internal fun showStoredServer() = server.setTextAndPlaceCursorAtEnd(store.settings.value.wttrServer)

    /** Whether the settings may be left; asks to save a changed server first. */
    fun confirmLeave(): Boolean {
        if (isServerSaved) return true
        notice = Notice(R.string.unsaved_changes, R.string.save_changes_prompt)
        return false
    }
}

@Composable
fun rememberSettingsPageState(): SettingsPageState {
    val container = LocalAppContainer.current
    return remember(container) { SettingsPageState(container.settings, container.weather) }
}
