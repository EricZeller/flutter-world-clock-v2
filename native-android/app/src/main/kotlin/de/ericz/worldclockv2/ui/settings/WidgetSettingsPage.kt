package de.ericz.worldclockv2.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.components.BackButton
import de.ericz.worldclockv2.ui.components.PageAppBar
import de.ericz.worldclockv2.ui.currentSettings
import de.ericz.worldclockv2.ui.pageInsets

/** How the home screen widgets look: their opacity and layout, with a preview. */
@Composable
fun WidgetSettingsPage(onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val store = container.settings
    val settings = currentSettings()
    // Like the widgets, the preview shows the first favorite.
    var city by remember { mutableStateOf(City.Berlin, referentialEqualityPolicy()) }
    LaunchedEffect(container) { city = container.cities.loadFavorites().first() }
    val scroll = rememberScrollState()
    val isScrolled by remember { derivedStateOf { scroll.value > 0 } }
    val edges = pageInsets().only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    fun updateWidgets() {
        val changed = store.settings.value
        container.homeWidgets.updateAppearance(changed.widgetOpacity, changed.widgetLayout)
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        PageAppBar(
            title = stringResource(R.string.widget_settings),
            isScrolledUnder = isScrolled,
            navigationIcon = { BackButton(onBack) },
        )
        Column(
            modifier = Modifier.weight(1f).windowInsetsPadding(edges).verticalScroll(scroll),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WidgetPreview(city, settings)
            Column(Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(16.dp)) {
                Heading(stringResource(R.string.widget_transparency))
                OpacitySlider(
                    opacity = settings.widgetOpacity,
                    onChange = store::setWidgetOpacity,
                    // Redrawing the widgets is expensive, so they wait until the slider is let go.
                    onChanged = ::updateWidgets,
                )
                Spacer(Modifier.height(24.dp))
                Heading(stringResource(R.string.widget_layout))
                Spacer(Modifier.height(12.dp))
                LayoutButtons(
                    selected = settings.widgetLayout,
                    onSelected = {
                        store.setWidgetLayout(it)
                        updateWidgets()
                    },
                )
            }
        }
    }
}

@Composable
private fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleMedium)
