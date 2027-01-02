package de.ericz.worldclockv2.ui.map

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.ui.theme.AppFont
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.yield

/** The colors of the markers and their labels. */
data class MarkerColors(val marker: Color, val labelBackground: Color, val label: Color)

/**
 * Draws the city markers and their labels, as far as they are on screen. They
 * keep their size there while the map is zoomed, apart from the little they
 * grow with it until it is drawn for the next zoom level, see
 * [MapViewer.drawnScale].
 */
class MarkerPainter(private val markers: MapMarkers, private val labels: MapLabels) {
    private val cities = markers.cities

    /** The labels on screen and the cities of their markers, as they were drawn last. */
    private var places: LabelPlaces? = null
    private var placed = emptyList<Int>()

    /**
     * The city whose label or marker is at a [place] of the map. A label
     * counts more than the markers around it, which are often closer to the
     * finger than its own.
     */
    fun cityAt(place: MapPoint, viewer: MapViewer, density: Density): City? {
        val x = (place.x * viewer.drawnScale * density.density).toFloat()
        val y = (place.y * viewer.drawnScale * density.density).toFloat()
        fun labeled(reach: Float) = places?.labelAt(x, y, reach)?.let(placed::getOrNull)?.let(cities.all::get)
        return labeled(reach = 0f)
            ?: markers.closestTo(place, viewer.projection, viewer.drawnScale)
            ?: labeled(reach = with(density) { LABEL_REACH.toPx() })
    }

    fun DrawScope.drawMarkers(viewer: MapViewer, colors: MarkerColors) {
        val scale = viewer.scale
        val drawnScale = viewer.drawnScale
        val projection = viewer.projection
        val growth = (scale / drawnScale).toFloat()
        // Everything that is or has a label on screen, and what those labels give way to.
        val reachX = 2 * (LABEL_START + LABEL_PADDING * 2 + MAX_LABEL_WIDTH).toPx() * growth
        val reachY = 2 * HALO_RADIUS.toPx() * growth

        fun screenX(index: Int) = ((viewer.x + scale * projection.x(cities.positions[index].longitude)) * density).toFloat()
        fun screenY(index: Int) = ((viewer.y + scale * projection.y(cities.positions[index].latitude)) * density).toFloat()
        fun isShown(index: Int): Boolean {
            val x = screenX(index)
            val y = screenY(index)
            return x > -reachX && x < size.width + reachX && y > -reachY && y < size.height + reachY &&
                isMarkerVisible(cities.all[index], markers.isSelected[index], drawnScale)
        }

        // Places of the map at the zoom level it is drawn for, so the labels keep their sides while it moves.
        fun mapX(index: Int) = (projection.x(cities.positions[index].longitude) * drawnScale * density).toFloat()
        fun mapY(index: Int) = (projection.y(cities.positions[index].latitude) * drawnScale * density).toFloat()

        val shown = markers.order.filter(::isShown)
        // From the least important one to the most, which is on top.
        for (index in shown.asReversed()) {
            withTransform({
                translate(screenX(index), screenY(index))
                scale(growth, growth, Offset.Zero)
            }) { drawMarker(cities.all[index], markers.isSelected[index], colors) }
        }

        val places = LabelPlaces(
            start = LABEL_START.toPx(),
            gap = 2.dp.toPx(),
            mapWidth = (projection.size.width * drawnScale * density).toFloat(),
            size = shown.size,
        )
        for (index in shown) {
            places.addMarker(mapX(index), mapY(index), radius(cities.all[index], markers.isSelected[index]).toPx())
        }
        this@MarkerPainter.places = places
        placed = shown
        for ((marker, index) in shown.withIndex()) {
            val isSelected = markers.isSelected[index]
            if (!isLabelVisible(cities.all[index], isSelected, drawnScale)) continue
            val label = labels.of(index, isSelected)
            val width = label.size.width + 2 * LABEL_PADDING.toPx()
            val height = label.size.height + 2 * LABEL_PADDING_ABOVE.toPx()
            val side = places.place(marker, width, height, isNeeded = isSelected) ?: continue
            withTransform({
                translate(screenX(index), screenY(index))
                scale(growth, growth, Offset.Zero)
            }) {
                val topLeft = Offset(places.left(side, width), places.top(side, height))
                drawLabel(label, isSelected, topLeft, Size(width, height), colors)
            }
        }
    }

    private fun radius(city: City, isSelected: Boolean) = when {
        isSelected -> 6.dp
        city.isCustom -> 5.dp
        isBigCity(city) -> 3.5.dp
        else -> 2.5.dp
    }

    /** Only the user's own cities have a ring, so they stand out. */
    private fun DrawScope.drawMarker(city: City, isSelected: Boolean, colors: MarkerColors) {
        val radius = radius(city, isSelected)
        val alpha = when {
            isSelected -> 1f
            city.isCustom -> 0.9f
            else -> 0.75f
        }
        if (isSelected) drawCircle(colors.marker.copy(alpha = 0.25f), HALO_RADIUS.toPx(), Offset.Zero)
        if (isSelected || city.isCustom) {
            drawCircle(colors.labelBackground, (radius + 1.5.dp).toPx(), Offset.Zero)
        }
        drawCircle(colors.marker.copy(alpha = alpha), radius.toPx(), Offset.Zero)
    }

    private fun DrawScope.drawLabel(
        label: TextLayoutResult,
        isSelected: Boolean,
        topLeft: Offset,
        size: Size,
        colors: MarkerColors,
    ) {
        drawRoundRect(
            color = colors.labelBackground.copy(alpha = if (isSelected) 0.9f else 0.7f),
            topLeft = topLeft,
            size = size,
            cornerRadius = CornerRadius(6.dp.toPx()),
        )
        drawText(label, colors.label, topLeft + Offset(LABEL_PADDING.toPx(), LABEL_PADDING_ABOVE.toPx()))
    }

    private companion object {
        val HALO_RADIUS = 14.dp
        val LABEL_START = 8.dp
        val LABEL_PADDING = 5.dp
        val LABEL_PADDING_ABOVE = 2.dp

        /** How far beside a label a finger may be. */
        val LABEL_REACH = 10.dp
    }
}

private val MAX_LABEL_WIDTH = 140.dp

/**
 * The laid-out names of [cities]: laying out the names of hundreds of cities
 * on every zoom step would stutter.
 */
class MapLabels(
    private val cities: MapCities,
    private val nameOf: (City) -> String,
    private val layouts: LabelLayouts,
) {
    private val names = arrayOfNulls<String>(cities.all.size)

    fun of(index: Int, isSelected: Boolean): TextLayoutResult {
        val name = names[index] ?: nameOf(cities.all[index]).also { names[index] = it }
        return layouts.of(name, isSelected)
    }

    /** Lays out all names before they are needed, which would hold up a frame with many new ones. */
    suspend fun prepare() {
        for (city in cities.all) {
            layouts.of(nameOf(city), isSelected = false)
            yield()
        }
    }
}

/**
 * Lays out each name once. The labels do not follow the text size of the
 * device, as in the Flutter app: a painter there does not know it unless it is
 * told.
 */
class LabelLayouts(private val measurer: TextMeasurer, density: Density) {
    private val density = Density(density.density, fontScale = 1f)
    private val plain = ConcurrentHashMap<String, TextLayoutResult>()
    private val selected = ConcurrentHashMap<String, TextLayoutResult>()

    fun of(name: String, isSelected: Boolean): TextLayoutResult =
        (if (isSelected) selected else plain).getOrPut(name) {
            measurer.measure(
                text = name,
                style = if (isSelected) selectedStyle else plainStyle,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                constraints = Constraints(maxWidth = with(density) { MAX_LABEL_WIDTH.roundToPx() }),
                layoutDirection = LayoutDirection.Ltr,
                density = density,
            )
        }

    private companion object {
        val plainStyle = TextStyle(
            fontFamily = AppFont.RedHatDisplay.family,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            // Places letters between pixels like Flutter, not at whole ones.
            textMotion = TextMotion.Animated,
        )
        val selectedStyle = plainStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}
