package de.ericz.worldclockv2.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf

/**
 * What a page has to keep clear of while it draws behind it: the status bar,
 * cutouts, the keyboard and at the bottom the system bar or, in the tabs of a
 * phone, the floating bar above it. The navigation shell provides it, so app
 * bars, buttons, messages and the end of lists need to know nothing else.
 */
val LocalPageInsets: ProvidableCompositionLocal<WindowInsets?> = compositionLocalOf { null }

@Composable
fun pageInsets(): WindowInsets = LocalPageInsets.current ?: WindowInsets.safeDrawing
