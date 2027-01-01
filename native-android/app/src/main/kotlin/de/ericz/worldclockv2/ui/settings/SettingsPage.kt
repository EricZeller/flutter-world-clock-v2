package de.ericz.worldclockv2.ui.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.components.ListTile
import de.ericz.worldclockv2.ui.components.MoreMenu
import de.ericz.worldclockv2.ui.components.PageAppBar
import de.ericz.worldclockv2.ui.components.SettingsCard
import de.ericz.worldclockv2.ui.components.SnackBarHost
import de.ericz.worldclockv2.ui.components.rememberHaptics
import de.ericz.worldclockv2.ui.components.rememberSnackBars
import de.ericz.worldclockv2.ui.isKeyboardOpen
import de.ericz.worldclockv2.ui.pageInsets

/** The tab with the settings. [onRestored] is called after a backup replaced the cities and settings. */
@Composable
fun SettingsPage(
    state: SettingsPageState,
    onShowAbout: () -> Unit,
    onShowWidgetSettings: () -> Unit,
    onRestored: () -> Unit,
) {
    val scroll = rememberScrollState()
    val isScrolled by remember { derivedStateOf { scroll.value > 0 } }
    val snackBars = rememberSnackBars()
    val resources = LocalResources.current
    val exported = stringResource(R.string.backup_exported)
    val restored = stringResource(R.string.backup_restored)
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) {
        Column {
            PageAppBar(
                title = stringResource(R.string.settings),
                isScrolledUnder = isScrolled,
                actions = {
                    MoreMenu(onShowAbout, onLinkFailed = { snackBars.show(resources.getString(R.string.link_failed, it)) })
                },
            )
            Cards(scroll, Modifier.weight(1f)) {
                SettingsCard { AppearanceTiles() }
                SettingsCard { WidgetSettingsTile(onShowWidgetSettings) }
                SettingsCard { DisplayTiles() }
                SettingsCard { WttrServerTile(state, Modifier.padding(vertical = 8.dp)) }
                SettingsCard {
                    BackupTiles(
                        onNotice = { state.notice = it },
                        onExported = { snackBars.show(exported) },
                        onRestored = {
                            onRestored()
                            state.showStoredServer()
                            snackBars.show(restored)
                        },
                    )
                }
            }
        }
        SnackBarHost(snackBars, Modifier.align(Alignment.BottomCenter))
    }
    state.notice?.let { NoticeDialog(it, onDismiss = { state.notice = null }) }
}

/** The [cards] below each other, in the middle of a wide screen. */
@Composable
private fun Cards(scroll: ScrollState, modifier: Modifier, cards: @Composable () -> Unit) {
    val bottom = pageInsets().only(WindowInsetsSides.Bottom)
    val isKeyboardOpen = isKeyboardOpen()
    Column(
        modifier
            .fillMaxWidth()
            // They end above the keyboard, but are drawn behind the bar at the bottom.
            .then(if (isKeyboardOpen) Modifier.windowInsetsPadding(bottom) else Modifier)
            .verticalScroll(scroll)
            .wrapContentWidth()
            .widthIn(max = 680.dp)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        cards()
        Spacer(if (isKeyboardOpen) Modifier else Modifier.windowInsetsBottomHeight(bottom))
    }
}

@Composable
private fun WidgetSettingsTile(onClick: () -> Unit) {
    val haptics = rememberHaptics()
    ListTile(
        title = { Text(stringResource(R.string.widget_settings)) },
        leading = { Icon(painterResource(R.drawable.ic_widgets_outlined), contentDescription = null) },
        trailing = {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_forward_ios),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
        },
        onClick = {
            haptics.lightImpact()
            onClick()
        },
    )
}
