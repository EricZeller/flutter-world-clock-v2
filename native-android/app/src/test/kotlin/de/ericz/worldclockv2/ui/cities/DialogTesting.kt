package de.ericz.worldclockv2.ui.cities

import android.view.KeyEvent
import androidx.activity.ComponentDialog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.testing.keyboard
import org.robolectric.shadows.ShadowDialog

/** What a dialog returned, once it is closed. */
internal class DialogResult<T> {
    var isClosed by mutableStateOf(false)
        private set
    var value: T? = null
        private set

    fun close(value: T? = null) {
        check(!isClosed) { "closed twice" }
        isClosed = true
        this.value = value
    }
}

/** The fields of the dialog for custom cities, from top to bottom. */
internal enum class DialogField { Name, Country, TimeZone }

@OptIn(ExperimentalTestApi::class)
internal fun PageTest.field(field: DialogField): SemanticsNodeInteraction =
    onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText))[field.ordinal]

@OptIn(ExperimentalTestApi::class)
internal fun PageTest.arrow(field: DialogField): SemanticsNodeInteraction =
    onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))[field.ordinal - 1]

@OptIn(ExperimentalTestApi::class)
internal fun PageTest.typedText(field: DialogField): String =
    field(field).fetchSemanticsNode().config[SemanticsProperties.EditableText].text

@OptIn(ExperimentalTestApi::class)
internal fun PageTest.errorOf(field: DialogField): String? =
    field(field).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Error)

/** The open menu. */
@OptIn(ExperimentalTestApi::class)
internal fun PageTest.menu(): SemanticsNodeInteraction = onNode(hasScrollToIndexAction())

internal val isEntry = hasClickAction() and hasAnyAncestor(hasScrollToIndexAction())

@OptIn(ExperimentalTestApi::class)
internal fun PageTest.entry(label: String): SemanticsNodeInteraction = onNode(isEntry and hasText(label))

/** The labels in the open menu, as far as they are in sight. */
@OptIn(ExperimentalTestApi::class)
internal fun PageTest.menuEntries(): List<String> = onAllNodes(isEntry).fetchSemanticsNodes()
    .filter { it.boundsInRoot.height > 0 }
    .sortedBy { it.boundsInRoot.top }
    .map { it.texts.first() }

/** Types into [field] without a tap on it, as if it was entered before. */
@OptIn(ExperimentalTestApi::class)
internal fun PageTest.type(field: DialogField, text: String) {
    field(field).performTextReplacement(text)
    waitForIdle()
}

/** Taps, and waits longer than a double tap may take. */
@OptIn(ExperimentalTestApi::class)
internal fun PageTest.tap(node: SemanticsNodeInteraction) {
    node.performClick()
    mainClock.advanceTimeBy(400)
    waitForIdle()
}

@OptIn(ExperimentalTestApi::class)
internal fun PageTest.pick(label: String) {
    menu().performScrollToNode(hasText(label))
    tap(entry(label))
}

/** Searches the entries of [field] for [query] and picks the one with this [label]. */
@OptIn(ExperimentalTestApi::class)
internal fun PageTest.find(field: DialogField, query: String, label: String) {
    type(field, query)
    pick(label)
}

/** Presses the key with this code of Android on a keyboard, which the window of the dialog gets first. */
@OptIn(ExperimentalTestApi::class)
internal fun PageTest.press(keyCode: Int) {
    runOnUiThread {
        val dialog = ShadowDialog.getLatestDialog()
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            dialog.dispatchKeyEvent(KeyEvent(action, keyCode))
        }
    }
    waitForIdle()
}

/** Taps beside the dialog, near the lower end of the screen. */
@OptIn(ExperimentalTestApi::class)
internal fun PageTest.tapBesideDialog() {
    onNode(isDialog()).performTouchInput { click(Offset(centerX, bottom - 10)) }
    waitForIdle()
}

@OptIn(ExperimentalTestApi::class)
internal fun PageTest.pressBack() {
    runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
    waitForIdle()
}

/** Tells the window of the dialog about the [keyboard] and the bars of the system. */
@OptIn(ExperimentalTestApi::class)
internal fun PageTest.setDialogInsets(keyboard: Dp, statusBar: Dp = 0.dp, navigationBar: Dp = 0.dp) {
    val insets = with(density) {
        keyboard(keyboard.roundToPx(), statusBar.roundToPx(), navigationBar.roundToPx())
    }
    runOnUiThread {
        val window = checkNotNull(ShadowDialog.getLatestDialog().window)
        window.decorView.dispatchApplyWindowInsets(checkNotNull(insets.toWindowInsets()))
    }
    waitForIdle()
}
