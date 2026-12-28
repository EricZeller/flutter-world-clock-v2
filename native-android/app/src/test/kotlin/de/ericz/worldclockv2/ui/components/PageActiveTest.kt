package de.ericz.worldclockv2.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PageActiveTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var isShown by mutableStateOf(true)
    private var isActive by mutableStateOf(true)

    /** What the clock showed, one entry for each time it was drawn. */
    private val shown = mutableListOf<String>()

    /** The device clock runs along with the virtual time of the test. */
    private var start = Instant.parse("2026-12-28T06:33:00Z")
    private var offset = Duration.ZERO

    private fun now(): Instant = start.plusMillis(compose.mainClock.currentTime).plus(offset)

    @Before
    fun startAtFullSecond() {
        compose.mainClock.autoAdvance = false
        start = start.minusMillis(compose.mainClock.currentTime)
    }

    private fun show() {
        compose.setContent {
            CompositionLocalProvider(LocalPageActive provides isActive) {
                if (isShown) {
                    val time by rememberSecondTick(::now)
                    Text("$time")
                    SideEffect { shown += "$time".substringAfter("06:").removeSuffix("Z") }
                }
            }
        }
        // Compositions happen with the next frame.
        compose.mainClock.advanceTimeByFrame()
        shown.clear()
    }

    private fun advance(millis: Long) = compose.mainClock.advanceTimeBy(millis, ignoreFrameDuration = true)

    private fun change(action: () -> Unit) {
        compose.runOnUiThread {
            action()
            Snapshot.sendApplyNotifications()
        }
        compose.mainClock.advanceTimeByFrame()
    }

    /** Seconds that the clock showed, without the milliseconds it was late by. */
    private fun shownSeconds() = shown.map { it.substringBefore('.') }

    @Test
    fun `updates once per second until disposed`() {
        show()
        advance(3000)
        assertEquals(listOf("33:01", "33:02", "33:03"), shownSeconds())

        change { isShown = false }
        advance(3000)
        assertEquals(3, shown.size)
    }

    @Test
    fun `updates at the start of a second`() {
        offset = Duration.ofMillis(700)
        show()
        advance(250)
        assertEquals(emptyList<String>(), shown)
        advance(100)
        assertEquals(listOf("33:01"), shown)
        advance(1000)
        assertEquals(listOf("33:01", "33:02"), shown)
    }

    @Test
    fun `follows a device clock that is set to another time`() {
        show()
        offset = Duration.ofMinutes(10).plusMillis(400)
        advance(1000)
        assertEquals(listOf("43:01"), shownSeconds())
        advance(600)
        assertEquals("43:02", shown.last())
    }

    @Test
    fun `pauses while the page is not shown and has the time afterwards`() {
        isActive = false
        show()
        advance(3000)
        assertEquals(emptyList<String>(), shown)

        change { isActive = true }
        assertEquals("the current time at once", listOf("33:03"), shownSeconds())
        advance(1000)
        assertEquals(listOf("33:03", "33:04"), shownSeconds())

        change { isActive = false }
        val paused = shown.size
        advance(3000)
        assertEquals(paused, shown.size)
    }

    @Test
    fun `pauses while the app is in the background and has the time afterwards`() {
        show()
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        advance(5000)
        assertEquals(emptyList<String>(), shown)

        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.mainClock.advanceTimeByFrame()
        assertEquals(listOf("33:05"), shownSeconds())
        advance(1000)
        assertEquals(listOf("33:05", "33:06"), shownSeconds())
    }
}
