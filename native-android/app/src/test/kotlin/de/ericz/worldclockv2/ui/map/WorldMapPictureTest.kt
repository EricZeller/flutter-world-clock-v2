package de.ericz.worldclockv2.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.ThemeMode
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.LatLng
import de.ericz.worldclockv2.time.Daylight
import de.ericz.worldclockv2.time.daylightAt
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The colors of the map on screen, in both modes of the theme. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w400dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorldMapPictureTest {
    @get:Rule
    val compose = createComposeRule()

    // Sunset in the middle of Europe: day, twilight and night are on screen.
    private val state = WorldMapState(landMask) { Instant.parse("2026-10-03T16:40:00Z") }
    private val viewer = state.viewer
    private lateinit var colors: ColorScheme
    private val cities = listOf(
        City.Berlin,
        city("London", "Europe/London"),
        city("Lagos", "Africa/Lagos"),
        city("Johannesburg", "Africa/Johannesburg"),
        city("Nairobi", "Africa/Nairobi"),
    )

    private fun showMap(mode: ThemeMode, highlighted: City? = City.Berlin) {
        compose.setContent {
            WorldClockTheme(Settings(themeMode = mode, useCustomColor = true)) {
                colors = MaterialTheme.colorScheme
                Box(Modifier.requiredSize(400.dp, 800.dp).background(colors.surfaceContainer)) {
                    WorldMap(
                        state = state,
                        cities = cities,
                        selectedCities = listOf(City.Berlin),
                        highlighted = highlighted,
                        nameOf = City::name,
                        zones = timeZones,
                        onCityTap = {},
                        modifier = Modifier.testTag("map"),
                    )
                }
            }
        }
        compose.waitForIdle()
        if (highlighted != null) compose.waitUntil(timeoutMillis = 30_000) { state.strip != null }
        compose.waitForIdle()
    }

    private fun picture(): PixelMap = compose.onNodeWithTag("map").captureToImage().toPixelMap()

    /** Checks the middle of every cell of [grid] on screen, apart from those near a marker. */
    private fun assertDots(picture: PixelMap, grid: LandGrid, areAllShadesInSight: Boolean = true) {
        val markers = cities.map { viewer.projection.project(cityPosition(it)) }
        val shades = mutableSetOf<Pair<Daylight, Boolean>>()
        for ((row, latitude) in grid.latitudes.withIndex()) {
            for ((column, longitude) in grid.longitudes.withIndex()) {
                val place = viewer.projection.project(LatLng(latitude, longitude))
                val x = viewer.x + viewer.scale * place.x
                val y = viewer.y + viewer.scale * place.y
                if (x !in 1.0..399.0 || y !in 1.0..799.0) continue
                val isNearMarker = markers.any { marker ->
                    abs(place.y - marker.y) * viewer.scale < 20 &&
                        abs(place.x - marker.x) * viewer.scale < 80
                }
                if (isNearMarker) continue
                val daylight = daylightAt(LatLng(latitude, longitude), state.sun)
                val isInStrip = state.strip?.contains(latitude, longitude) == true
                val expected = if (grid.isLand(row, column)) {
                    shades += daylight to isInStrip
                    dotColor(daylight, isInStrip)
                } else {
                    colors.surfaceContainer
                }
                val actual = picture[x.toInt(), y.toInt()]
                assertColor("$latitude, $longitude: $daylight, $isInStrip", expected, actual)
            }
        }
        if (!areAllShadesInSight) return
        val strips = if (state.strip == null) listOf(false) else listOf(false, true)
        for (daylight in Daylight.entries) {
            for (isInStrip in strips) assertTrue("$daylight $isInStrip", daylight to isInStrip in shades)
        }
    }

    private fun dotColor(daylight: Daylight, isInStrip: Boolean): Color {
        val alpha = when (daylight) {
            Daylight.Day -> if (isInStrip) 0.85f else 0.5f
            Daylight.Twilight -> if (isInStrip) 0.78f else 0.3f
            Daylight.Night -> if (isInStrip) 0.7f else 0.14f
        }
        return colors.primary.copy(alpha = alpha).compositeOver(colors.surfaceContainer)
    }

    private val Color.hex get() = toArgb().toUInt().toString(16)

    private fun assertColor(message: String, expected: Color, actual: Color) {
        val differences = listOf(
            expected.red - actual.red, expected.green - actual.green, expected.blue - actual.blue,
        ).map { abs(it) * 255 }
        assertTrue("$message: expected ${expected.hex}, was ${actual.hex}", differences.all { it < 2.5 })
    }

    @Test
    fun `the land is dimmed by night and the strip stands out in light colors`() {
        showMap(ThemeMode.Light)
        assertDots(picture(), landMask.levels[0])
    }

    @Test
    fun `the land is dimmed by night and the strip stands out in dark colors`() {
        showMap(ThemeMode.Dark)
        assertDots(picture(), landMask.levels[0])
    }

    @Test
    fun `without a tapped city no land stands out`() {
        showMap(ThemeMode.Light, highlighted = null)
        assertDots(picture(), landMask.levels[0])
    }

    @Test
    fun `the finer grids have the same colors`() {
        showMap(ThemeMode.Dark)
        for ((level, scale) in listOf(1 to 4.0, 2 to 9.0)) {
            val place = viewer.projection.project(LatLng(-6.0, 23.0))
            compose.runOnUiThread { viewer.zoomTo(scale, 200 - scale * place.x, 400 - scale * place.y) }
            compose.waitForIdle()
            assertEquals(level.toFloat(), state.level, 0f)
            assertDots(picture(), landMask.levels[level], areAllShadesInSight = level == 1)
        }
    }

    @Test
    fun `the marker and the label of a selected city have the colors of Dart`() {
        showMap(ThemeMode.Light)
        val place = viewer.projection.project(cityPosition(City.Berlin))
        val x = (viewer.x + place.x).roundToInt()
        val y = (viewer.y + place.y).toInt()
        val picture = picture()
        assertColor("the marker", colors.secondary, picture[x, y])
        assertColor("its ring", colors.inverseSurface, picture[x - 7, y])
        assertColorOverLand("its halo", colors.secondary.copy(alpha = 0.25f), picture[x - 11, y])
        assertColorOverLand("its label", colors.inverseSurface.copy(alpha = 0.9f), picture[x + 10, y])
        val text = colors.inverseOnSurface.red
        val nearest = (x + 13..x + 60).minOf { column -> abs(picture[column, y].red - text) }
        assertEquals("the text of its label", 0f, nearest, 0.1f)
    }

    /** Checks a color through which a dot may be seen or the sea, or something in between at its edge. */
    private fun assertColorOverLand(message: String, color: Color, actual: Color) {
        val overSea = color.compositeOver(colors.surfaceContainer)
        val overDot = color.compositeOver(dotColor(Daylight.Twilight, isInStrip = true))
        for (channel in listOf(Color::red, Color::green, Color::blue)) {
            val (low, high) = listOf(channel.get(overSea), channel.get(overDot)).sorted()
            assertTrue("$message: ${actual.hex}", channel.get(actual) in low - 0.01f..high + 0.01f)
        }
    }
}
