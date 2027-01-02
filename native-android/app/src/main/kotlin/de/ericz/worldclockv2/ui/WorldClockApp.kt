package de.ericz.worldclockv2.ui

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import de.ericz.worldclockv2.AppContainer
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.ui.about.AboutPage
import de.ericz.worldclockv2.ui.components.LocalPageActive
import de.ericz.worldclockv2.ui.home.WidgetCityPage
import de.ericz.worldclockv2.ui.settings.WidgetSettingsPage
import de.ericz.worldclockv2.ui.settings.rememberSettingsPageState
import de.ericz.worldclockv2.ui.shell.AppShell
import de.ericz.worldclockv2.ui.shell.LocalModals
import de.ericz.worldclockv2.ui.shell.Modals
import de.ericz.worldclockv2.ui.shell.ShellState
import de.ericz.worldclockv2.ui.theme.SplashColors
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import de.ericz.worldclockv2.ui.widgetcity.WidgetCityPickerPage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.getAndUpdate

/**
 * The whole app. With a [configuredWidgetId], Android opened it to choose the
 * city of a home screen widget, and it only shows that choice. [taps] holds
 * what a tapped widget opens until it is shown.
 */
@Composable
fun WorldClockApp(
    container: AppContainer,
    taps: MutableStateFlow<Uri?>,
    configuredWidgetId: Int?,
    onWidgetConfigured: () -> Unit,
) {
    val language = stringResource(R.string.language)
    CompositionLocalProvider(
        LocalAppContainer provides container,
        LocalPlaceNames provides remember(container, language) { container.placeNames(language) },
        // All languages of the app are written from left to right, also on a
        // device in Arabic or Hebrew, where the app is in English.
        LocalLayoutDirection provides LayoutDirection.Ltr,
    ) {
        val settings = currentSettings()
        SplashColors(settings)
        WorldClockTheme(settings) {
            if (configuredWidgetId != null) {
                WidgetCityPickerPage(configuredWidgetId, onDone = onWidgetConfigured)
            } else {
                Navigation(taps)
            }
        }
    }
}

/** What can be shown above the tabs, one at a time. A screen reader says its [title] when it opens. */
private sealed class Page(@param:StringRes val title: Int) {
    data object About : Page(R.string.about_this_app)
    data object WidgetSettings : Page(R.string.widget_settings)
    data class WidgetCity(val city: City) : Page(R.string.nav_clocks)
}

@Composable
private fun Navigation(taps: MutableStateFlow<Uri?>) {
    var page by remember { mutableStateOf<Page?>(null) }
    val modals = remember { Modals() }
    val settingsState = rememberSettingsPageState()
    val shell = remember { ShellState(settingsState::confirmLeave) }

    // The taps the clocks are to show. The one that started the app is there
    // before they load, so they open with its city.
    val acceptedTaps = remember { MutableStateFlow(taps.getAndUpdate { null }) }
    LaunchedEffect(taps) {
        taps.filterNotNull().collect { uri ->
            taps.value = null
            val isAccepted = shell.openForTap(modals.isEntryOpen) {
                modals.dismissAll()
                page = null
            }
            if (isAccepted) acceptedTaps.value = uri
        }
    }
    CompositionLocalProvider(LocalModals provides modals) {
        PageHost(
            page = page,
            onBack = { page = null },
            base = { isCovered ->
                CompositionLocalProvider(LocalPageActive provides !isCovered) {
                    AppShell(
                        state = shell,
                        settingsState = settingsState,
                        taps = acceptedTaps,
                        onShowAbout = { page = Page.About },
                        onShowWidgetSettings = { page = Page.WidgetSettings },
                        onShowWidgetCity = { page = Page.WidgetCity(it) },
                    )
                }
            },
        ) { shown ->
            val onBack = { page = null }
            val title = stringResource(shown.title)
            Box(Modifier.semantics { paneTitle = title }) {
                when (shown) {
                    Page.About -> AboutPage(onBack)
                    Page.WidgetSettings -> WidgetSettingsPage(onBack)
                    is Page.WidgetCity -> WidgetCityPage(shown.city, onBack)
                }
            }
        }
    }
}
