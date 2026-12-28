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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.ericz.worldclockv2.model.City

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

    /** Draws the selected cities and the highlighted one last so they are on top. */
    fun DrawScope.drawMarkers(viewer: MapViewer, colors: MarkerColors) {
        drawMarkers(viewer, colors, isOnTop = false)
        drawMarkers(viewer, colors, isOnTop = true)
    }

    private fun DrawScope.drawMarkers(viewer: MapViewer, colors: MarkerColors, isOnTop: Boolean) {
        val originX = viewer.x
        val originY = viewer.y
        val scale = viewer.scale
        val drawnScale = viewer.drawnScale
        val projection = viewer.projection
        val growth = (scale / drawnScale).toFloat()
        val haloReach = HALO_RADIUS.toPx() * growth
        val labelReach = (LABEL_START + LABEL_PADDING * 2 + MAX_LABEL_WIDTH).toPx() * growth
        for (index in cities.all.indices) {
            if (markers.isOnTop[index] != isOnTop) continue
            val position = cities.positions[index]
            val mapX = projection.x(position.longitude)
            val x = ((originX + scale * mapX) * density).toFloat()
            val y = ((originY + scale * projection.y(position.latitude)) * density).toFloat()
            // How far it is to the east end of the map.
            val room = ((projection.size.width - mapX) * drawnScale * density).toFloat()
            val reachOnRight = if (room * growth < labelReach) labelReach else haloReach
            if (x < -labelReach || x > size.width + reachOnRight) continue
            if (y < -haloReach || y > size.height + haloReach) continue
            val city = cities.all[index]
            if (!isMarkerVisible(city, isOnTop, drawnScale)) continue
            val isLabeled = isLabelVisible(city, isOnTop, drawnScale)
            withTransform({
                translate(x, y)
                scale(growth, growth, Offset.Zero)
            }) {
                drawMarker(city, isOnTop, colors)
                if (isLabeled) drawLabel(labels.of(index, isOnTop), isOnTop, room, colors)
            }
        }
    }

    private fun DrawScope.drawMarker(city: City, isSelected: Boolean, colors: MarkerColors) {
        val radius = when {
            isSelected -> 6.dp
            city.isCustom -> 5.dp
            isBigCity(city) -> 3.5.dp
            else -> 2.5.dp
        }
        val alpha = when {
            isSelected -> 1f
            city.isCustom -> 0.9f
            else -> 0.75f
        }
        if (isSelected) drawCircle(colors.marker.copy(alpha = 0.25f), HALO_RADIUS.toPx(), Offset.Zero)
        drawCircle(colors.labelBackground, (radius + 1.5.dp).toPx(), Offset.Zero)
        drawCircle(colors.marker.copy(alpha = alpha), radius.toPx(), Offset.Zero)
    }

    /** To the right of the marker, or to the left where the map ends within [room] pixels, as in Fiji. */
    private fun DrawScope.drawLabel(
        label: TextLayoutResult,
        isSelected: Boolean,
        room: Float,
        colors: MarkerColors,
    ) {
        val padding = LABEL_PADDING.toPx()
        val paddingAbove = 2.dp.toPx()
        val width = label.size.width + 2 * padding
        val start = LABEL_START.toPx()
        val left = if (start + width <= room) start else -start - width
        val top = -label.size.height / 2f - paddingAbove
        drawRoundRect(
            color = colors.labelBackground.copy(alpha = if (isSelected) 0.9f else 0.7f),
            topLeft = Offset(left, top),
            size = Size(width, label.size.height + 2 * paddingAbove),
            cornerRadius = CornerRadius(6.dp.toPx()),
        )
        drawText(label, colors.label, Offset(left + padding, top + paddingAbove))
    }

    private companion object {
        val HALO_RADIUS = 14.dp
        val LABEL_START = 8.dp
        val LABEL_PADDING = 5.dp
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
}

/**
 * Lays out each name once. The labels do not follow the text size of the
 * device and have the font of the system instead of the app's, both as in the
 * Flutter app: a painter there knows neither unless it is told.
 */
class LabelLayouts(private val measurer: TextMeasurer, density: Density) {
    private val density = Density(density.density, fontScale = 1f)
    private val plain = HashMap<String, TextLayoutResult>()
    private val selected = HashMap<String, TextLayoutResult>()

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
            fontFamily = FontFamily.SansSerif,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
        val selectedStyle = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}
