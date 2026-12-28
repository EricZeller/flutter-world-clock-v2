package de.ericz.worldclockv2.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics

/**
 * List tile with a leading icon and a [SettingsSwitch] at its end. Tapping anywhere on the tile
 * toggles the switch.
 */
@Composable
fun SwitchSettingTile(
    @DrawableRes icon: Int,
    title: String,
    value: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val haptics = rememberHaptics()
    ListTile(
        title = { Text(title) },
        // No label: the tile already reads out the title.
        leading = { Icon(painterResource(icon), contentDescription = null) },
        trailing = { SettingsSwitch(value, onChange, Modifier.clearAndSetSemantics {}) },
        modifier = modifier.toggleable(value, role = Role.Switch) {
            view.playClickSound()
            haptics.lightImpact()
            onChange(it)
        },
    )
}
