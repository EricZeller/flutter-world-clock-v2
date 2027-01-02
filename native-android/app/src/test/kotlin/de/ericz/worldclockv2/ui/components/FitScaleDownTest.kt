package de.ericz.worldclockv2.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.uiTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FitScaleDownTest {
    private fun check(
        modifier: Modifier,
        box: DpRect,
        content: DpRect,
        alignment: Alignment = Alignment.Center,
    ) = uiTest(Screen.Tablet) {
        setContent {
            Box {
                FitScaleDown(modifier.testTag("box"), alignment) {
                    Box(Modifier.size(200.dp, 40.dp).testTag("content"))
                }
            }
        }
        assertEquals(box, onNodeWithTag("box").getBoundsInRoot())
        assertEquals(content, onNodeWithTag("content").getBoundsInRoot())
    }

    private fun rect(left: Int, top: Int, right: Int, bottom: Int) =
        DpRect(left.dp, top.dp, right.dp, bottom.dp)

    @Test
    fun `shrinks to the width`() =
        check(Modifier.sizeIn(maxWidth = 100.dp), box = rect(0, 0, 100, 20), content = rect(0, 0, 100, 20))

    @Test
    fun `shrinks to the height`() =
        check(Modifier.sizeIn(maxHeight = 10.dp), box = rect(0, 0, 50, 10), content = rect(0, 0, 50, 10))

    @Test
    fun `does not grow`() =
        check(Modifier.size(400.dp, 100.dp), box = rect(0, 0, 400, 100), content = rect(100, 30, 300, 70))

    @Test
    fun `is aligned in the space left`() = check(
        modifier = Modifier.size(100.dp, 100.dp),
        box = rect(0, 0, 100, 100),
        content = rect(0, 80, 100, 100),
        alignment = Alignment.BottomStart,
    )
}
