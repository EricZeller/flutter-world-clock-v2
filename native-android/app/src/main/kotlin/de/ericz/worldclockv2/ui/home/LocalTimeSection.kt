package de.ericz.worldclockv2.ui.home

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.time.deviceTimeZoneOffset
import java.time.Duration
import java.time.Instant

@Composable
fun LocalTimeSection(
    city: City,
    clock: () -> Instant = Instant::now,
    deviceOffset: (Instant) -> Duration = ::deviceTimeZoneOffset,
) {
    Text("LocalTimeSection $city ${clock()} ${deviceOffset(clock())}")
}
