package de.ericz.worldclockv2.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.SettingsStore
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.components.CheckboxTile
import de.ericz.worldclockv2.ui.components.ListTile
import de.ericz.worldclockv2.ui.components.SettingsSwitch
import de.ericz.worldclockv2.ui.components.SwitchSettingTile
import de.ericz.worldclockv2.ui.components.rememberHaptics
import de.ericz.worldclockv2.ui.currentSettings

/** How times and temperatures are written, and what the home page shows besides them. */
@Composable
internal fun DisplayTiles() {
    val container = LocalAppContainer.current
    val store = container.settings
    val settings = currentSettings()
    SecondsTile(settings, store)
    SwitchSettingTile(
        icon = R.drawable.ic_travel_explore,
        title = stringResource(R.string.use24hr_format),
        value = settings.use24Hour,
        onChange = {
            store.setUse24Hour(it)
            container.homeWidgets.updateTimeFormat(it)
        },
    )
    SwitchSettingTile(
        icon = R.drawable.ic_thermostat,
        title = stringResource(R.string.use_fahrenheit),
        value = settings.useFahrenheit,
        onChange = store::setUseFahrenheit,
    )
    SwitchSettingTile(
        icon = R.drawable.ic_info_outline,
        title = stringResource(R.string.display_more_info),
        value = settings.showMoreInfo,
        onChange = store::setShowMoreInfo,
    )
    if (settings.showMoreInfo) InfoTiles(settings, store)
}

@Composable
private fun SecondsTile(settings: Settings, store: SettingsStore) {
    val title = stringResource(R.string.show_seconds)
    ListTile(
        title = { Text(title) },
        subtitle = {
            SpreadRow {
                Text(stringResource(R.string.world_clock))
                SettingsSwitch(
                    value = settings.showSeconds,
                    onChange = store::setShowSeconds,
                    onIcon = R.drawable.ic_public,
                    offIcon = R.drawable.ic_public_off,
                )
                Text(stringResource(R.string.local))
                SettingsSwitch(
                    value = settings.showSecondsLocal,
                    onChange = store::setShowSecondsLocal,
                    onIcon = R.drawable.ic_location_on,
                    offIcon = R.drawable.ic_location_off,
                )
            }
        },
        leading = { Icon(painterResource(R.drawable.ic_schedule), title) },
    )
}

/**
 * Spreads its [content] over the width. On a narrow screen it goes on beyond that at the end like a
 * `Row` in Flutter, where the one of Compose would squeeze the last switch.
 */
@Composable
private fun SpreadRow(content: @Composable () -> Unit) = Layout(content) { measurables, constraints ->
    val placeables = measurables.map { it.measure(Constraints()) }
    val width = constraints.maxWidth
    val height = placeables.maxOf { it.height }
    val gap = (width - placeables.sumOf { it.width }).coerceAtLeast(0) / (placeables.size - 1f)
    layout(width, height) {
        var x = 0f
        for (placeable in placeables) {
            placeable.placeRelative(x.toInt(), Alignment.CenterVertically.align(placeable.height, height))
            x += placeable.width + gap
        }
    }
}

private class Info(
    @StringRes val label: Int,
    val isShown: (Settings) -> Boolean,
    val setShown: (SettingsStore, Boolean) -> Unit,
)

/** In the order the home page shows them. */
private val infos = listOf(
    Info(R.string.chip_sun_times, Settings::showSunTimes, SettingsStore::setShowSunTimes),
    Info(R.string.chip_moon_phase, Settings::showMoonPhase, SettingsStore::setShowMoonPhase),
    Info(R.string.chip_time_diff, Settings::showTimeDiff, SettingsStore::setShowTimeDiff),
    Info(R.string.chip_calendar_week, Settings::showCalendarWeek, SettingsStore::setShowCalendarWeek),
    Info(R.string.chip_day_of_year, Settings::showDayOfYear, SettingsStore::setShowDayOfYear),
    Info(R.string.chip_utc_offset, Settings::showUtcOffset, SettingsStore::setShowUtcOffset),
    Info(R.string.chip_iana_zone, Settings::showIanaZone, SettingsStore::setShowIanaZone),
    Info(R.string.chip_coordinates, Settings::showCoordinates, SettingsStore::setShowCoordinates),
)

@Composable
private fun InfoTiles(settings: Settings, store: SettingsStore) {
    val haptics = rememberHaptics()
    for (info in infos) {
        CheckboxTile(
            value = info.isShown(settings),
            onChange = {
                haptics.lightImpact()
                info.setShown(store, it)
            },
            title = { Text(stringResource(info.label)) },
            isCompact = true,
            // Below the title of the switch above.
            contentPadding = PaddingValues(start = 56.dp, end = 17.dp),
        )
    }
}
