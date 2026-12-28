package de.ericz.worldclockv2.ui.map

import android.view.accessibility.AccessibilityManager
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import de.ericz.worldclockv2.ui.cities.PageTest
import de.ericz.worldclockv2.ui.cities.window
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import org.robolectric.Shadows.shadowOf

/**
 * Runs what it is given at once, or while it is held only once it is let go. On a device reading and sorting
 * take a while, in which the page is laid out and the user goes on.
 */
internal class HeldDispatcher(isHeld: Boolean = false) : CoroutineDispatcher() {
    private val waiting = ArrayDeque<Runnable>()

    var isHeld = isHeld
        set(value) {
            field = value
            while (!field && waiting.isNotEmpty()) waiting.removeFirst().run()
        }

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        if (isHeld) waiting += block else block.run()
    }
}

/** Where Compose tells its own tests which node a screen reader gets to next. */
private const val NEXT_NODE = "android.view.accessibility.extra.EXTRA_DATA_TEST_TRAVERSALBEFORE_VAL"

/** What a screen reader says on its way through the page, from the first node to the last one. */
@OptIn(ExperimentalTestApi::class)
internal fun PageTest.readingOrder(): List<String> {
    val root = window().fetchSemanticsNode().root as ViewRootForTest
    val manager = shadowOf(root.view.context.getSystemService(AccessibilityManager::class.java))
    // Compose finds the order only with a screen reader, and tells Android of every change then.
    manager.setEnabled(true)
    root.forceAccessibilityForTesting(true)
    waitForIdle()
    val provider = root.view.accessibilityNodeProvider
    val nodes = onAllNodes(SemanticsMatcher("any") { true }).fetchSemanticsNodes().associateBy { it.id }
    val next = buildMap {
        for (id in nodes.keys) {
            val extras = provider.createAccessibilityNodeInfo(id)?.extras ?: continue
            if (extras.containsKey(NEXT_NODE)) put(id, extras.getInt(NEXT_NODE))
        }
    }
    root.forceAccessibilityForTesting(false)
    manager.setEnabled(false)
    val first = next.keys.first { it !in next.values }
    return generateSequence(first, next::get).toList().mapNotNull { nodes[it]?.spoken() }
}

private fun SemanticsNode.spoken(): String? =
    config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
        ?: config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
