package de.ericz.worldclockv2.ui.cities

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.components.MenuButton
import de.ericz.worldclockv2.ui.components.MenuItem
import de.ericz.worldclockv2.ui.components.rememberHaptics
import de.ericz.worldclockv2.util.CitySort

/** The button in the app bar that puts all cities in another order than the one [selected]. */
@Composable
fun SortMenu(selected: CitySort, onSelected: (CitySort) -> Unit) {
    val haptics = rememberHaptics()
    val title = stringResource(R.string.sort_list)
    val orders = CitySort.entries.map { sort ->
        val label = when (sort) {
            CitySort.City -> R.string.sort_by_city
            CitySort.Country -> R.string.sort_by_country
            CitySort.Utc -> R.string.sort_by_utc
            CitySort.Continent -> R.string.sort_by_continent
        }
        MenuItem(stringResource(label), isChecked = sort == selected) {
            haptics.lightImpact()
            onSelected(sort)
        }
    }
    MenuButton(R.drawable.ic_sort, title, listOf(MenuItem(title, isEnabled = false)) + orders)
}
