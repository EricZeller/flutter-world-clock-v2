package de.ericz.worldclockv2.ui.shell

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.components.AppDialog
import de.ericz.worldclockv2.ui.components.InfoDialog
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ModalsTest {
    @Test
    fun `tells a dialog in which something is entered from the others`() = uiTest {
        val app = TestApp(this)
        var isInfoShown by mutableStateOf(false)
        var isEntryShown by mutableStateOf(false)
        setAppContent(app) {
            if (isInfoShown) InfoDialog("Info", "Text", onDismiss = { isInfoShown = false })
            if (isEntryShown) {
                AppDialog(
                    onDismiss = { isEntryShown = false },
                    title = { Text("Own name") },
                    actions = { Text("OK") },
                    isEntry = true,
                )
            }
        }
        fun modals(): Pair<Boolean, Boolean> {
            waitForIdle()
            return app.modals.isAnyOpen to app.modals.isEntryOpen
        }

        assertEquals(false to false, modals())
        isInfoShown = true
        assertEquals(true to false, modals())
        isEntryShown = true
        assertEquals(true to true, modals())
        runOnUiThread { app.modals.dismissAll() }
        assertEquals(false to false, modals())
    }
}
