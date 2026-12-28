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
    internal class Modal(val isEntry: Boolean, val dismiss: () -> Unit)

    private val open = mutableStateListOf<Modal>()

    val isAnyOpen: Boolean get() = open.isNotEmpty()

    /** Whether a city or name is being entered. */
    val isEntryOpen: Boolean get() = open.any { it.isEntry }

    fun dismissAll() = open.toList().asReversed().forEach { it.dismiss() }

    internal fun add(modal: Modal) {
        open += modal
    }

    internal fun remove(modal: Modal) {
        open -= modal
    }
}

val LocalModals = staticCompositionLocalOf { Modals() }

/**
 * Belongs into every dialog, menu and sheet, see [Modals]. With [isEntry] what
 * is typed into it would be lost if it was closed.
 */
@Composable
fun TrackModal(onDismiss: () -> Unit, isEntry: Boolean = false) {
    val modals = LocalModals.current
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    DisposableEffect(modals, isEntry) {
        val modal = Modals.Modal(isEntry) { currentOnDismiss() }
        modals.add(modal)
        onDispose { modals.remove(modal) }
    }
}
