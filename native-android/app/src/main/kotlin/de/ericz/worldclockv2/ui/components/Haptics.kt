package de.ericz.worldclockv2.ui.components

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/** The vibrations of Flutter's `HapticFeedback`, as its engine performs them on Android. */
class Haptics(private val view: View) {
    /** For a changed setting, a chosen entry and most buttons. */
    fun lightImpact() = perform(HapticFeedbackConstants.VIRTUAL_KEY)

    fun mediumImpact() = perform(HapticFeedbackConstants.KEYBOARD_TAP)

    /** For another tab. */
    fun selectionClick() = perform(HapticFeedbackConstants.CLOCK_TICK)

    /** Flutter's `Feedback.forLongPress`. */
    fun longPress() = perform(HapticFeedbackConstants.LONG_PRESS)

    private fun perform(constant: Int) {
        view.performHapticFeedback(constant)
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}
