package de.ericz.worldclockv2.ui.components

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class HapticsTest {
    private val view = View(ApplicationProvider.getApplicationContext())
    private val haptics = Haptics(view)

    @Test
    fun `the vibrations are those of Flutter's engine`() {
        haptics.lightImpact()
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, performed())
        haptics.mediumImpact()
        assertEquals(HapticFeedbackConstants.KEYBOARD_TAP, performed())
        haptics.selectionClick()
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, performed())
        haptics.longPress()
        assertEquals(HapticFeedbackConstants.LONG_PRESS, performed())
    }

    private fun performed() = shadowOf(view).lastHapticFeedbackPerformed()
}
