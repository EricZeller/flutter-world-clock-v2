package de.ericz.worldclockv2.ui.components

import de.ericz.worldclockv2.R

/** The tabs of the calmer design, with icons that the app has already. */
fun fourTabs(names: List<String> = listOf("Clocks", "Map", "Cities", "Settings")): List<TabItem> = listOf(
    TabItem(R.drawable.ic_schedule_outlined, R.drawable.ic_schedule, names[0]),
    TabItem(R.drawable.ic_public_outlined, R.drawable.ic_public, names[1]),
    TabItem(R.drawable.ic_location_on, R.drawable.ic_location_on, names[2]),
    TabItem(R.drawable.ic_settings_outlined, R.drawable.ic_settings, names[3]),
)
