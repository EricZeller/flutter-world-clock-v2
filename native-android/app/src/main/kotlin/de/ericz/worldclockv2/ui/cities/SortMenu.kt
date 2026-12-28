package de.ericz.worldclockv2.ui.cities

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.components.MenuButton
import de.ericz.worldclockv2.ui.components.MenuItem
import de.ericz.worldclockv2.ui.components.Tooltip
import de.ericz.worldclockv2.ui.components.rememberHaptics
import de.ericz.worldclockv2.util.CitySort

/** The button in the app bar that puts all cities in another order. */
@Composable
fun SortMenu(onSelected: (CitySort) -> Unit) {
    val haptics = rememberHaptics()
    val label = stringResource(R.string.sort_list)
    val items = CitySort.entries.map { sort ->
        val (text, icon) = when (sort) {
            CitySort.City -> R.string.sort_by_city to R.drawable.ic_location_city_rounded
            CitySort.Country -> R.string.sort_by_country to R.drawable.ic_flag_rounded
            CitySort.Utc -> R.string.sort_by_utc to R.drawable.ic_access_time_filled
            CitySort.Continent -> R.string.sort_by_continent to R.drawable.ic_public
        }
        MenuItem(stringResource(text), icon) {
            haptics.lightImpact()
            onSelected(sort)
        }
    }
    Tooltip(label) {
        MenuButton(R.drawable.ic_sort, description = label, items, labelWeight = FontWeight.Bold)
    }
}
