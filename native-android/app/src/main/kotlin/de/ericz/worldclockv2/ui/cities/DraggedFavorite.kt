package de.ericz.worldclockv2.ui.cities

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize

/**
 * Draws the favorite that is dragged above everything on the screen, as
 * Flutter's overlay does: not only the rest of the page, but also the bar
 * below it, which the row covers when it is dragged on to scroll the list.
 *
 * [listOrigin] is where the list begins on the screen.
 */
@Composable
internal fun DraggedFavorite(order: FavoritesOrder, listOrigin: () -> Offset) {
    val drag = order.drag ?: return
    val view = LocalView.current
    val density = LocalDensity.current
    val row = remember(drag, density) {
        FloatingRow(order.picture, density) { listOrigin() + Offset(0f, drag.top) }
    }
    DisposableEffect(view, row) {
        row.setBounds(0, 0, view.width, view.height)
        view.overlay.add(row)
        onDispose { view.overlay.remove(row) }
    }
    LaunchedEffect(row) {
        snapshotFlow { drag.top }.collect { row.invalidateSelf() }
    }
}

private class FloatingRow(
    private val picture: GraphicsLayer,
    private val density: Density,
    private val origin: () -> Offset,
) : Drawable() {
    private val scope = CanvasDrawScope()

    override fun draw(canvas: Canvas) {
        val origin = origin()
        scope.draw(density, LayoutDirection.Ltr, ComposeCanvas(canvas), picture.size.toSize()) {
            translate(origin.x, origin.y) { drawLayer(picture) }
        }
    }

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java", ReplaceWith("PixelFormat.TRANSLUCENT", "android.graphics.PixelFormat"))
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
