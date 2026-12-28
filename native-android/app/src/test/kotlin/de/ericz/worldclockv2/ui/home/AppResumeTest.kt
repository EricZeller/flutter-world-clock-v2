package de.ericz.worldclockv2.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.TestLifecycleOwner
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.shell.LocalModals
import de.ericz.worldclockv2.ui.shell.Modals
import de.ericz.worldclockv2.ui.shell.TrackModal
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** When the user comes back to the app, by the table in `LifecycleChannel.java` of Flutter's engine. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppResumeTest {
    private val window = object : WindowInfo {
        override var isWindowFocused by mutableStateOf(false)
    }
    private val owner = TestLifecycleOwner()
    private val modals = Modals()
    private var isMenuOpen by mutableStateOf(false)
    private var returns = 0

    private fun AndroidComposeUiTest<ComponentActivity>.show() {
        setContent {
            CompositionLocalProvider(
                LocalWindowInfo provides window,
                LocalLifecycleOwner provides owner,
                LocalModals provides modals,
            ) {
                OnAppResumed { returns++ }
                if (isMenuOpen) TrackModal(onDismiss = {})
            }
        }
        waitForIdle()
    }

    private fun AndroidComposeUiTest<ComponentActivity>.focus(isFocused: Boolean) {
        window.isWindowFocused = isFocused
        waitForIdle()
    }

    @Test
    fun `the start of the app does not count`() = uiTest {
        show()
        focus(true)
        assertEquals(0, returns)
    }

    @Test
    fun `coming back from another app counts once`() = uiTest {
        show()
        focus(true)
        owner.lifecycle.currentState = Lifecycle.State.CREATED
        focus(false)
        assertEquals(0, returns)
        owner.lifecycle.currentState = Lifecycle.State.RESUMED
        waitForIdle()
        assertEquals("the window does not have the focus yet", 0, returns)
        focus(true)
        assertEquals(1, returns)
    }

    @Test
    fun `closing the quick settings above the app counts`() = uiTest {
        show()
        focus(true)
        focus(false)
        assertEquals(0, returns)
        focus(true)
        assertEquals(1, returns)
    }

    @Test
    fun `a menu, dialog or sheet of the app does not count`() = uiTest {
        show()
        focus(true)
        isMenuOpen = true
        waitForIdle()
        focus(false)
        // The menu is gone before the window has the focus again.
        isMenuOpen = false
        waitForIdle()
        focus(true)
        assertEquals(0, returns)
    }
}
