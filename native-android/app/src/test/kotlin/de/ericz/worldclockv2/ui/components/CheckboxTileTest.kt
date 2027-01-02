package de.ericz.worldclockv2.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoundEffect
import androidx.compose.ui.platform.SoundEffect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsEqualTo
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class CheckboxTileTest {
    private var value by mutableStateOf(false)
    private var changes = 0

    private fun onChange(isChecked: Boolean) {
        value = isChecked
        changes++
    }

    private var sounds = 0
    private val sound = object : SoundEffect {
        override fun playClickSound() {
            sounds++
        }
    }

    private fun AndroidComposeUiTest<ComponentActivity>.showSetting() = setContent {
        WorldClockTheme(Settings()) {
            CompositionLocalProvider(LocalSoundEffect provides sound) {
                CheckboxTile(
                    value = value,
                    onChange = ::onChange,
                    title = { Text("UTC offset") },
                    isCompact = true,
                    contentPadding = PaddingValues(start = 56.dp, end = 17.dp),
                )
            }
        }
    }

    @Test
    fun `a tap anywhere on the tile changes it once`() = uiTest {
        showSetting()
        onNodeWithText("UTC offset").assertIsOff().performClick()
        onNodeWithText("UTC offset").assertIsOn()
        assertEquals(1, changes)
        assertEquals(1, sounds)

        // The middle of the check box, which is silent in Flutter.
        onNodeWithText("UTC offset").performTouchInput { click(Offset(right - 37.dp.toPx(), centerY)) }
        onNodeWithText("UTC offset").assertIsOff()
        assertEquals(2, changes)
        assertEquals(1, sounds)
    }

    @Test
    fun `screen readers find one check box with the name of the tile`() = uiTest {
        showSetting()
        onAllNodes(isToggleable()).assertCountEquals(1)
        onNodeWithText("UTC offset")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            .assertHeightIsEqualTo(48.dp)
    }

    @Test
    fun `the keyboard stops at each tile once`() = uiTest {
        lateinit var focus: FocusManager
        lateinit var input: InputModeManager
        setContent {
            focus = LocalFocusManager.current
            input = LocalInputModeManager.current
            WorldClockTheme(Settings()) {
                Column {
                    for (name in listOf("Berlin", "Tokyo")) {
                        CheckboxTile(value = value, onChange = ::onChange, title = { Text(name) })
                    }
                }
            }
        }
        runOnUiThread { input.requestInputMode(InputMode.Keyboard) }
        for (name in listOf("Berlin", "Tokyo")) {
            runOnUiThread { focus.moveFocus(FocusDirection.Next) }
            onNodeWithText(name).assertIsFocused()
        }
    }

    @Test
    fun `the check box can be first, with a button of its own at the end`() = uiTest {
        var isMenuOpen = false
        setContent {
            WorldClockTheme(Settings()) {
                Box(Modifier.fillMaxWidth()) {
                    CheckboxTile(
                        value = value,
                        onChange = ::onChange,
                        title = { Text("Berlin") },
                        subtitle = { Text("Germany, UTC+01:00 \nEurope/Berlin") },
                        secondary = { EditButton { isMenuOpen = true } },
                        isCheckboxFirst = true,
                        isThreeLine = true,
                    )
                }
            }
        }
        onNodeWithText("Berlin").assertHeightIsEqualTo(88.dp)
        onNodeWithText("Berlin", useUnmergedTree = true).getBoundsInRoot().left
            .assertIsEqualTo(16.dp + 40.dp + 16.dp, "title after a check box of 40 dp")

        onNodeWithContentDescription("Edit").performClick()
        assertEquals(true, isMenuOpen)
        assertEquals(0, changes)
        onNodeWithText("Berlin").performClick()
        assertEquals(1, changes)
    }

    @Composable
    private fun EditButton(onClick: () -> Unit) = IconButton(onClick) {
        Icon(painterResource(R.drawable.ic_edit_outlined), contentDescription = "Edit")
    }
}
