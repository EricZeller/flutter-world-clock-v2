package de.ericz.worldclockv2.ui.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.components.MenuButton
import de.ericz.worldclockv2.ui.components.MenuItem
import de.ericz.worldclockv2.ui.components.Tooltip
import de.ericz.worldclockv2.ui.components.rememberHaptics
import de.ericz.worldclockv2.ui.openInCustomTab

private const val REPOSITORY = "https://github.com/EricZeller/flutter-world-clock-v2"

/** The menu in the app bar of the clocks. */
@Composable
fun HomeMenu(onShowAbout: () -> Unit) {
    val context = LocalContext.current
    val label = stringResource(R.string.show_menu)
    val items = listOf(
        entry(R.string.about, R.drawable.ic_info, onShowAbout),
        entry(R.string.source_code, R.drawable.ic_code) { context.openInCustomTab(REPOSITORY) },
        entry(R.string.report_bug, R.drawable.ic_bug_report) { context.openInCustomTab("$REPOSITORY/issues") },
    )
    Tooltip(label) { MenuButton(R.drawable.ic_more_vert, label, items) }
}

@Composable
private fun entry(@StringRes label: Int, @DrawableRes icon: Int, open: () -> Unit): MenuItem {
    val haptics = rememberHaptics()
    return MenuItem(stringResource(label), icon) {
        haptics.lightImpact()
        open()
    }
}
