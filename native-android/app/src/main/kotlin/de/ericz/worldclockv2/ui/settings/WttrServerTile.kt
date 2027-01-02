package de.ericz.worldclockv2.ui.settings

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.components.AppIconButton
import de.ericz.worldclockv2.ui.components.AppTextField
import de.ericz.worldclockv2.ui.components.ListTile
import de.ericz.worldclockv2.ui.components.Tooltip
import de.ericz.worldclockv2.ui.components.rememberHaptics
import de.ericz.worldclockv2.ui.currentSettings

/** The field for a wttr.in server of one's own, with buttons to save it and to return to the public one. */
@Composable
internal fun WttrServerTile(state: SettingsPageState, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val save = {
        haptics.lightImpact()
        state.saveServer()
    }
    val reset = {
        haptics.mediumImpact()
        state.resetServer()
    }
    ListTile(
        title = {
            AppTextField(
                state = state.server,
                label = stringResource(R.string.set_wttr_server),
                hint = currentSettings().wttrServer,
                error = if (state.isValidServer) null else stringResource(R.string.invalid_url),
                trailingIcon = {
                    val resetServer = stringResource(R.string.reset_server)
                    AppIconButton(R.drawable.ic_restart_alt_rounded, resetServer, reset)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                focusedErrorWidth = 1.dp,
                onDone = save,
            )
        },
        modifier = modifier,
        leading = { Icon(painterResource(R.drawable.ic_link), contentDescription = null) },
        trailing = { SaveButton(save) },
    )
}

/** In Flutter a list tile gives all icon buttons in it the color of its icons, even a filled one. */
@Composable
private fun SaveButton(onClick: () -> Unit) {
    val name = stringResource(R.string.save_server)
    val colors = IconButtonDefaults.filledIconButtonColors(
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Tooltip(name) {
        FilledIconButton(onClick, colors = colors) {
            Icon(painterResource(R.drawable.ic_save_outlined), name)
        }
    }
}
