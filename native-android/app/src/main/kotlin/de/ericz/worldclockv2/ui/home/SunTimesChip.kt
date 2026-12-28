package de.ericz.worldclockv2.ui.home

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import de.ericz.worldclockv2.time.SunTimes

@Composable
fun SunTimesChip(times: SunTimes, timeZone: String) {
    Text("SunTimesChip $times $timeZone")
}
