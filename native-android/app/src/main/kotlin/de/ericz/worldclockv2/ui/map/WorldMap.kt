package de.ericz.worldclockv2.ui.map

import android.view.ViewConfiguration
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.NonSkippableComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.core.view.ViewConfigurationCompat
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.time.TimeZones
import de.ericz.worldclockv2.time.subsolarPoint
import de.ericz.worldclockv2.ui.LocalAppContainer
import java.time.Instant
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Dot matrix world map with day and night shading. The map keeps its
 * proportions, covers the available space and can be panned and zoomed; it
 * opens centered on the first selected city and stays there when its size
 * changes.
 *
 * Screen readers only hear that it is there and get to none of its cities,
 * which are all in the list as well.
 *
 * It is never skipped, because Compose would take [cities] with an edited
 * city for the same as before if that city [equals][City.equals] the old one.
 * Whoever keeps the list has to tell the two apart as well, for example with
 * `referentialEqualityPolicy()`.
 */
@Composable
@NonSkippableComposable
fun WorldMap(
    /** The same list as long as nothing changed, since the map is prepared anew for another one. */
    cities: List<City>,
    /** Highlighted cities; the map opens centered on the first one, without any at its north west corner. */
    selectedCities: List<City>,
    /**
     * The city last tapped, highlighted as well, along with the land where it
     * is as late as there.
     */
    highlighted: City?,
    /** The name a city is labeled with; another function once the language changes. */
    nameOf: (City) -> String,
    zones: TimeZones,
    onCityTap: (City) -> Unit,
    modifier: Modifier = Modifier,
    /** Whether the map is shown, so that its sun has to move on. */
    isActive: Boolean = true,
    state: WorldMapState = rememberWorldMapState(),
) {
    val viewer = state.viewer
    val context = LocalContext.current
    val density = LocalDensity.current
    val wheelStep = remember(context, density) {
        ViewConfigurationCompat.getScaledVerticalScrollFactor(ViewConfiguration.get(context), context)
    }
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val placed = state.placed(cities)
    val markers = remember(placed, selectedCities, highlighted) {
        MapMarkers(placed, selectedCities, highlighted)
    }
    val layouts = remember(measurer, density) { LabelLayouts(measurer, density) }
    val labels = remember(placed, nameOf, layouts) { MapLabels(placed, nameOf, layouts) }
    val painter = remember(markers, labels) { MarkerPainter(markers, labels) }
    val onTap by rememberUpdatedState<(MapPoint) -> Unit> { place ->
        markers.closestTo(place, viewer.projection, viewer.drawnScale)?.let(onCityTap)
    }

    LaunchedEffect(state, isActive) { state.followSun(isActive) }
    // Found again when the map is shown again, as the clocks may have changed meanwhile.
    LaunchedEffect(state, placed, highlighted, zones, isActive) {
        if (isActive) state.showStripOf(highlighted, placed, zones)
    }
    LaunchedEffect(state) { state.prepareZoom() }

    val description = stringResource(R.string.world_map)
    val color = MaterialTheme.colorScheme.primary
    val stripColor = MaterialTheme.colorScheme.tertiary
    val markerColors = MarkerColors(
        marker = MaterialTheme.colorScheme.secondary,
        labelBackground = MaterialTheme.colorScheme.inverseSurface,
        label = MaterialTheme.colorScheme.inverseOnSurface,
    )
    Spacer(
        modifier
            .fillMaxSize()
            .semantics { contentDescription = description }
            .clipToBounds()
            .onSizeChanged { size ->
                val pixels = density.density.toDouble()
                val viewport = MapSize(size.width / pixels, size.height / pixels)
                viewer.resize(viewport, selectedCities.firstOrNull()?.let(::cityPosition))
            }
            .mapGestures(viewer, wheelStep) { onTap(it) }
            .drawBehind {
                if (size.isEmpty()) return@drawBehind
                val canvas = drawContext.canvas.nativeCanvas
                canvas.save()
                canvas.scale(density.density, density.density)
                state.land.draw(canvas, viewer, state.sun, state.strip, color, stripColor)
                canvas.restore()
                with(painter) { drawMarkers(viewer, markerColors) }
            },
    )
}

@Composable
fun rememberWorldMapState(): WorldMapState {
    val assets = LocalContext.current.assets
    val clock = LocalAppContainer.current.clock
    return remember { WorldMapState(LandMask.of(assets), clock) }
}

/** What the map keeps from one composition to the next. */
@Stable
class WorldMapState(private val mask: LandMask, private val now: () -> Instant = Instant::now) {
    val viewer = MapViewer()
    val land = LandPainter(mask)

    var sun by mutableStateOf(subsolarPoint(now()))
        private set

    /** The land with the time of the highlighted city. */
    var strip by mutableStateOf<TimeStrip?>(null)
        private set

    private var placed: MapCities? = null

    /** The places of [cities], found again only once the list changed. */
    fun placed(cities: List<City>): MapCities =
        placed?.takeIf { it.isOf(cities) } ?: MapCities(cities).also { placed = it }

    /**
     * Shows the current sun, and moves it on as long as the map [isActive]:
     * the day/night boundary moves a quarter degree per minute.
     */
    suspend fun followSun(isActive: Boolean) {
        sun = subsolarPoint(now())
        while (isActive) {
            delay(1.minutes)
            sun = subsolarPoint(now())
        }
    }

    /** Finds the land where it is as late as in [city] now; it stays the same while the map is shown. */
    suspend fun showStripOf(city: City?, cities: MapCities, zones: TimeZones) {
        strip = city?.let { withContext(Dispatchers.Default) { cities.nearest.stripOf(it, zones, now()) } }
    }

    /** Decodes the fine grid before it is needed, which would hold up the first zoom. */
    suspend fun prepareZoom() {
        withContext(Dispatchers.Default) { mask.fine }
    }
}
