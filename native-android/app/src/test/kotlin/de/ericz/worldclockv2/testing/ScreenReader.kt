package de.ericz.worldclockv2.testing

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import org.robolectric.Shadows.shadowOf

/** Where Compose tells its own tests which node a screen reader gets to next. */
private const val NEXT_NODE = "android.view.accessibility.extra.EXTRA_DATA_TEST_TRAVERSALBEFORE_VAL"

/**
 * What a screen reader says on its way through [window], from the first node to the last one. It is on
 * while the test does what [opens] the window.
 */
@OptIn(ExperimentalTestApi::class)
fun AndroidComposeUiTest<ComponentActivity>.readingOrder(
    window: () -> SemanticsNodeInteraction,
    opens: () -> Unit = {},
): List<String> {
    // Compose finds the order only with a screen reader, and tells Android of every change then.
    val manager = shadowOf(checkNotNull(activity).getSystemService(AccessibilityManager::class.java))
    manager.setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
    manager.setEnabled(true)
    opens()
    waitForIdle()
    val root = window().fetchSemanticsNode().root as ViewRootForTest
    val provider = root.view.accessibilityNodeProvider
    val nodes = onAllNodes(SemanticsMatcher("any") { true }).fetchSemanticsNodes().associateBy { it.id }
    val next = buildMap {
        for (id in nodes.keys) {
            val extras = provider.createAccessibilityNodeInfo(id)?.extras ?: continue
            if (extras.containsKey(NEXT_NODE)) put(id, extras.getInt(NEXT_NODE))
        }
    }
    manager.setEnabled(false)
    val first = next.keys.first { it !in next.values }
    return generateSequence(first, next::get).toList().mapNotNull { nodes[it]?.spoken() }
}

private fun SemanticsNode.spoken(): String? =
    config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
        ?: config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }

/** At such a node a screen reader stops without a word. */
val isSilentStop = SemanticsMatcher("is a stop for screen readers with nothing to say") {
    it.config.isMergingSemanticsOfDescendants && !it.config.any()
}
