package de.ericz.worldclockv2.ui.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.components.MenuButton
import de.ericz.worldclockv2.ui.components.MenuItem
import de.ericz.worldclockv2.ui.components.rememberHaptics
import de.ericz.worldclockv2.ui.openInCustomTab

private const val REPOSITORY = "https://github.com/EricZeller/flutter-world-clock-v2"

/** The menu in the app bar of the clocks. [onLinkFailed] gets the address of a link that no app can open. */
@Composable
fun HomeMenu(onShowAbout: () -> Unit, onLinkFailed: (String) -> Unit) {
    val context = LocalContext.current
    fun open(url: String) {
        if (!context.openInCustomTab(url)) onLinkFailed(url)
    }
    MenuButton(
        icon = R.drawable.ic_more_vert,
        description = stringResource(R.string.show_menu),
        items = listOf(
            entry(R.string.about, R.drawable.ic_info, onShowAbout),
            entry(R.string.source_code, R.drawable.ic_code) { open(REPOSITORY) },
            entry(R.string.report_bug, R.drawable.ic_bug_report) { open("$REPOSITORY/issues") },
        ),
    )
}

@Composable
private fun entry(@StringRes label: Int, @DrawableRes icon: Int, open: () -> Unit): MenuItem {
    val haptics = rememberHaptics()
    return MenuItem(stringResource(label), icon) {
        haptics.lightImpact()
        open()
    }
}
