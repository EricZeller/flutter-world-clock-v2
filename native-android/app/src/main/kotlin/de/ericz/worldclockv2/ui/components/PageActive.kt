package de.ericz.worldclockv2.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.Instant
import kotlinx.coroutines.delay

/**
 * Whether the page around is shown. A page that is kept but not shown, such as the one of another tab, stands
 * still: its clocks, animations and weather requests wait. The counterpart of Flutter's `TickerMode`.
 */
val LocalPageActive: ProvidableCompositionLocal<Boolean> = compositionLocalOf { true }

/**
 * The current time, updated at the start of every second, so clocks change in sync with the device clock.
 * Read it where the time is shown, as only that is drawn again.
 *
 * It pauses while the page is not shown or the app is in the background, and is current at once afterwards.
 */
@Composable
fun rememberSecondTick(clock: () -> Instant = Instant::now): State<Instant> {
    val isActive = LocalPageActive.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentClock by rememberUpdatedState(clock)
    // Anew with each change, so the first frame of a page that is shown again has the current time.
    val now = remember(isActive) { mutableStateOf(clock()) }
    LaunchedEffect(now, lifecycle) {
        if (!isActive) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val time = currentClock()
                now.value = time
                delay(MILLIS_PER_SECOND - time.toEpochMilli().mod(MILLIS_PER_SECOND))
            }
        }
    }
    return now
}

private const val MILLIS_PER_SECOND = 1000L
