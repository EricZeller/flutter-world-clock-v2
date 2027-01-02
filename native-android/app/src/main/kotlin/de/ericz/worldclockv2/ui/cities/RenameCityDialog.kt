package de.ericz.worldclockv2.ui.cities

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.ui.LocalPlaceNames
import de.ericz.worldclockv2.ui.components.AppDialog
import de.ericz.worldclockv2.ui.components.AppTextField
import de.ericz.worldclockv2.ui.components.buttonPadding
import de.ericz.worldclockv2.ui.components.textButtonPadding

private const val MAX_LENGTH = 40

/**
 * Asks for a name of the user's own for [city]. [onSave] gets the name, which is empty to show the city's
 * name again; it has to close the dialog as well.
 */
@Composable
fun RenameCityDialog(city: City, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    // Not saved: after the app was ended it would come back in the dialog of another city.
    val name = remember { TextFieldState(city.label.orEmpty()) }
    val cityName = LocalPlaceNames.current.cityName(city)
    val save = { onSave(name.text.trim().toString()) }
    AppDialog(
        onDismiss = onDismiss,
        title = { Text(stringResource(R.string.own_name)) },
        content = {
            val focus = remember { FocusRequester() }
            LaunchedEffect(focus) { focus.requestFocus() }
            AppTextField(
                state = name,
                modifier = Modifier.focusRequester(focus),
                hint = cityName,
                helper = stringResource(R.string.own_name_help, cityName),
                helperMaxLines = 3,
                maxLength = MAX_LENGTH,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                onDone = save,
            )
        },
        actions = {
            TextButton(onClick = onDismiss, contentPadding = textButtonPadding()) {
                Text(stringResource(R.string.cancel))
            }
            Button(onClick = save, contentPadding = buttonPadding()) { Text(stringResource(R.string.ok)) }
        },
        name = stringResource(R.string.alert),
        isEntry = true,
    )
}
