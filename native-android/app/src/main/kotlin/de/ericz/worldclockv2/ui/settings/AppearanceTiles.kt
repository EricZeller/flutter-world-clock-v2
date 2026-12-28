package de.ericz.worldclockv2.ui.settings

import androidx.annotation.StringRes
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.ThemeMode
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.components.DropdownButton
import de.ericz.worldclockv2.ui.components.ListTile
import de.ericz.worldclockv2.ui.components.SwitchSettingTile
import de.ericz.worldclockv2.ui.components.rememberHaptics
import de.ericz.worldclockv2.ui.currentSettings

/** Light or dark, and the colors. */
@Composable
internal fun AppearanceTiles() {
    val store = LocalAppContainer.current.settings
    val settings = currentSettings()
    ThemeModeTile(settings.themeMode, store::setThemeMode)
    SwitchSettingTile(
        icon = R.drawable.ic_color_lens_outlined,
        title = stringResource(R.string.custom_material_color),
        value = settings.useCustomColor,
        onChange = store::setUseCustomColor,
    )
    val height by animateDpAsState(
        targetValue = if (settings.useCustomColor) 70.dp else 0.dp,
        animationSpec = tween(durationMillis = 750, easing = EaseInOut),
        label = "color row",
    )
    // Only the room for the tile unfolds and folds. The tile itself comes and goes at once.
    Box(Modifier.height(height), propagateMinConstraints = true) {
        if (settings.useCustomColor) ColorPickerTile(settings.colorIndex, store::setColorIndex)
    }
}

@Composable
private fun ThemeModeTile(selected: ThemeMode, onSelected: (ThemeMode) -> Unit) {
    val haptics = rememberHaptics()
    val title = stringResource(R.string.default_theme)
    ListTile(
        title = { Text(title) },
        modifier = Modifier.semantics { role = Role.Button },
        leading = { Icon(painterResource(R.drawable.ic_light_mode_outlined), title) },
        trailing = {
            DropdownButton(
                selected = selected,
                items = ThemeMode.entries,
                onSelected = {
                    haptics.lightImpact()
                    onSelected(it)
                },
            ) { Text(stringResource(it.label)) }
        },
    )
}

@get:StringRes
private val ThemeMode.label: Int
    get() = when (this) {
        ThemeMode.System -> R.string.theme_system
        ThemeMode.Light -> R.string.theme_light
        ThemeMode.Dark -> R.string.theme_dark
    }
