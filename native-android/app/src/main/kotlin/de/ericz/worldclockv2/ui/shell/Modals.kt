package de.ericz.worldclockv2.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The dialogs, menus and sheets that are open above the tabs. A tap on a home
 * screen widget closes them, unless a city or name is being entered.
 */
class Modals {
    private val open = mutableStateListOf<() -> Unit>()

    val isAnyOpen: Boolean get() = open.isNotEmpty()

    fun dismissAll() = open.toList().asReversed().forEach { dismiss -> dismiss() }

    internal fun add(dismiss: () -> Unit) {
        open += dismiss
    }

    internal fun remove(dismiss: () -> Unit) {
        open -= dismiss
    }
}

val LocalModals = staticCompositionLocalOf { Modals() }

/** Belongs into every dialog, menu and sheet, see [Modals]. */
@Composable
fun TrackModal(onDismiss: () -> Unit) {
    val modals = LocalModals.current
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    DisposableEffect(modals) {
        val dismiss = { currentOnDismiss() }
        modals.add(dismiss)
        onDispose { modals.remove(dismiss) }
    }
}
