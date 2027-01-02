package de.ericz.worldclockv2.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.LatLng
import de.ericz.worldclockv2.time.subsolarPoint
import java.io.File
import java.time.Instant
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.measureTime
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Prints how long the parts of the map take on the JVM, which tells what is
 * worth doing in the background, not how long it takes on a phone. The limit
 * is that of the Dart test for the nearest cities.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MapSpeedTest {
    private fun time(what: String, action: () -> Unit) {
        val times = List(5) { measureTime(action) }
        println("$what: first ${times.first()}, then ${times.drop(1).min()}")
        assertTrue("$what: $times", times.min() < 500.milliseconds)
    }

    /** Counts the dots instead of drawing them. */
    private class Counter : Canvas() {
        var dots = 0

        override fun drawPoints(points: FloatArray, offset: Int, count: Int, paint: Paint) {
            dots += count / 2
        }
    }

    @Test
    fun `is calculated and drawn fast enough`() {
        val data = File("src/main/assets/${LandMask.ASSET}").readBytes()
        time("prepare the grids") { LandMask(data) }
        time("find the nearest of ${bundledCities.size} cities") { NearestCities(bundledCities) }

        val now = Instant.parse("2026-10-03T16:40:00Z")
        val sun = subsolarPoint(now)
        val nearest = NearestCities(bundledCities)
        time("find the strip of a city") { nearest.stripOf(tokyo, timeZones, now) }
        val strip = nearest.stripOf(tokyo, timeZones, now)

        val viewer = MapViewer()
        viewer.resize(MapSize(411.0, 840.0), LatLng(15.0, 20.0))
        val place = viewer.projection.project(LatLng(15.0, 20.0))
        val picture = Canvas(Bitmap.createBitmap(1079, 2205, Bitmap.Config.ARGB_8888))
        picture.scale(2.625f, 2.625f)
        for (scale in listOf(1.0, 2.9, 3.0, 9.0, 20.0)) {
            viewer.zoomTo(scale, 205.5 - scale * place.x, 420 - scale * place.y)
            val painter = LandPainter(landMask)
            val level = landMask.levelAt(viewer.drawnScale, level = 0).toFloat()
            val counter = Counter()
            time("calculate and hand over the land at zoom $scale") {
                LandPainter(landMask).draw(counter, viewer, sun, strip, Color.Blue, Color.White, level)
            }
            counter.dots = 0
            fun draw(canvas: Canvas, level: Float) = painter.draw(canvas, viewer, sun, strip, Color.Blue, Color.White, level)
            time("hand it over again") { draw(counter, level) }
            println("    ${counter.dots / 5} dots")
            time("rasterize it in software") { draw(picture, level) }
            if (level > 0) time("halfway split") { draw(counter, level - 0.5f) }
        }
    }
}
