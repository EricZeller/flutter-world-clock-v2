package de.ericz.worldclockv2.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced

/**
 * Shows [content] and above it the menus of the fields in it, like Flutter's overlay. A popup would be
 * a window of its own: it would not know about the keyboard, and a tap on the field of the menu would
 * count as one beside the menu.
 */
@Composable
internal fun MenuHost(content: @Composable () -> Unit) {
    val host = remember { MenuHostState() }
    Box(
        Modifier
            .fillMaxSize()
            .onPlaced { host.coordinates = it }
            .pointerInput(host) {
                awaitEachGesture {
                    // Only looks at it: the tap that closes a menu still does what it does without one.
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    host.onPress(down.position)
                }
            },
    ) {
        CompositionLocalProvider(LocalMenuHost provides host, content = content)
        for (menu in host.menus) key(menu) { menu.content() }
    }
}

internal val LocalMenuHost = staticCompositionLocalOf<MenuHostState> { error("no MenuHost") }

internal class MenuHostState {
    val menus = mutableStateListOf<HostedMenu>()
    var coordinates: LayoutCoordinates? = null

    /** Where something in the content is, even if it is scrolled out of sight. */
    fun boundsOf(child: LayoutCoordinates): Rect =
        coordinates?.takeIf { it.isAttached }?.localBoundingBoxOf(child, clipBounds = false) ?: Rect.Zero

    fun onPress(position: Offset) = menus.toList().forEach { menu ->
        if (!menu.contains(position)) menu.onPressBeside()
    }
}

internal class HostedMenu(
    val content: @Composable () -> Unit,
    /** Whether a position belongs to the menu or its field. */
    val contains: (Offset) -> Boolean,
    val onPressBeside: () -> Unit,
)

/** Shows the menu [content] in the [MenuHost] around for as long as this is composed. */
@Composable
internal fun ShowMenu(
    contains: (Offset) -> Boolean,
    onPressBeside: () -> Unit,
    content: @Composable () -> Unit,
) {
    val host = LocalMenuHost.current
    val currentContent by rememberUpdatedState(content)
    val currentOnPressBeside by rememberUpdatedState(onPressBeside)
    DisposableEffect(host) {
        val menu = HostedMenu({ currentContent() }, contains, { currentOnPressBeside() })
        host.menus += menu
        onDispose { host.menus -= menu }
    }
}
