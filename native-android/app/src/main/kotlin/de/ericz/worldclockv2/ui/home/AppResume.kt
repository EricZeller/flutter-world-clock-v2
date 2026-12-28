package de.ericz.worldclockv2.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.ericz.worldclockv2.ui.shell.LocalModals

/**
 * Calls [onResume] whenever the user comes back to the app. As with Flutter's
 * `AppLifecycleListener` that is also when something above it closes, such as
 * the quick settings, where a lost connection can be switched on again. The
 * dialogs, menus and sheets of the app itself do not count.
 */
@Composable
fun OnAppResumed(onResume: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val window = LocalWindowInfo.current
    val modals = LocalModals.current
    val currentOnResume by rememberUpdatedState(onResume)
    val presence = remember(lifecycle) {
        Presence(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) { currentOnResume() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { presence.isResumed = true }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { presence.isResumed = false }
    LaunchedEffect(presence, window) {
        // The window has the focus only a moment after the app was started.
        var hadFocus = false
        snapshotFlow { window.isWindowFocused }.collect { isFocused ->
            if (isFocused) {
                hadFocus = true
                presence.isFocused = true
            } else if (hadFocus && !modals.isAnyOpen) {
                presence.isFocused = false
            }
        }
    }
}

/** The app is there for the user while it is resumed and has the focus, as Flutter's engine sees it. */
private class Presence(isResumed: Boolean, private val onResume: () -> Unit) {
    var isResumed = isResumed
        set(value) {
            field = value
            update()
        }
    var isFocused = true
        set(value) {
            field = value
            update()
        }
    private var isThere = isResumed

    private fun update() {
        val wasThere = isThere
        isThere = isResumed && isFocused
        if (isThere && !wasThere) onResume()
    }
}
