package de.ericz.worldclockv2.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.components.AppIconButton
import de.ericz.worldclockv2.ui.components.AppTextField
import de.ericz.worldclockv2.ui.components.ListTile
import de.ericz.worldclockv2.ui.components.rememberHaptics
import de.ericz.worldclockv2.ui.currentSettings

/** The field for a wttr.in server of one's own, with buttons to save it and to return to the public one. */
@Composable
internal fun WttrServerTile(state: SettingsPageState, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val label = stringResource(R.string.set_wttr_server)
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
                label = label,
                hint = currentSettings().wttrServer,
                error = if (state.isValidServer) null else stringResource(R.string.invalid_url),
                trailingIcon = {
                    AppIconButton(R.drawable.ic_restart_alt_rounded, label = null, onClick = reset)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                focusedErrorWidth = 1.dp,
                onDone = save,
            )
        },
        modifier = modifier,
        leading = { Icon(painterResource(R.drawable.ic_link), label) },
        trailing = { SaveButton(save) },
    )
}

@Composable
private fun SaveButton(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(colors.primary)
            .clickable(
                interactionSource = null,
                indication = ripple(color = colors.onPrimary),
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_save_outlined),
            contentDescription = stringResource(R.string.url_saved),
            tint = colors.onPrimary,
        )
    }
}
