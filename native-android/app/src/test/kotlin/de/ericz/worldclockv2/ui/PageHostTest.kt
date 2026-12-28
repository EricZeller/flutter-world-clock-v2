package de.ericz.worldclockv2.ui

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PageHostTest {
    @get:Rule
    val compose = createComposeRule()

    private var page by mutableStateOf<String?>(null)
    private var isCovered = false
    private lateinit var back: OnBackPressedDispatcher

    private fun show() = compose.setContent {
        back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
        PageHost(
            page = page,
            onBack = { page = null },
            base = { covered ->
                isCovered = covered
                var count by remember { mutableIntStateOf(0) }
                Text("base $count", Modifier.clickable { count++ })
            },
        ) { Text(it) }
    }

    @Test
    fun `the page below keeps its state while it is covered`() {
        show()
        compose.onNodeWithText("base 0").performClick()
        compose.onNodeWithText("base 1").assertIsDisplayed()

        page = "about"
        compose.onNodeWithText("about").assertIsDisplayed()
        compose.onNodeWithText("base 1").assertIsNotDisplayed()
        assertEquals(true, isCovered)

        page = null
        compose.onNodeWithText("base 1").assertIsDisplayed()
        compose.onNodeWithText("about").assertDoesNotExist()
        assertEquals(false, isCovered)
    }

    @Test
    fun `back closes the page`() {
        show()
        page = "about"
        compose.onNodeWithText("about").assertIsDisplayed()
        compose.runOnUiThread { back.onBackPressed() }
        compose.onNodeWithText("base 0").assertIsDisplayed()
        assertNull(page)
    }

    @Test
    fun `another page replaces the shown one`() {
        show()
        page = "Tokyo"
        compose.onNodeWithText("Tokyo").assertIsDisplayed()
        page = "Berlin"
        compose.onNodeWithText("Berlin").assertIsDisplayed()
        compose.onNodeWithText("Tokyo").assertDoesNotExist()
    }
}
