package de.ericz.worldclockv2.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity

/**
 * What a page has to keep clear of while it draws behind it: the status bar,
 * cutouts, the keyboard and at the bottom the system bar or, in the tabs of a
 * phone, the floating bar above it. The navigation shell provides it, so app
 * bars, buttons, messages and the end of lists need to know nothing else.
 */
val LocalPageInsets: ProvidableCompositionLocal<WindowInsets?> = compositionLocalOf { null }

@Composable
fun pageInsets(): WindowInsets = LocalPageInsets.current ?: WindowInsets.safeDrawing

/** Whether the keyboard takes room from the pages. One that floats is visible, but does not. */
@Composable
fun isKeyboardOpen(): Boolean {
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    return remember(keyboard, density) { derivedStateOf { keyboard.getBottom(density) > 0 } }.value
}
