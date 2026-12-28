package de.ericz.worldclockv2.ui.map

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable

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
