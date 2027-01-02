package de.ericz.worldclockv2.ui.cities

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.CountryZone
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.LocalPlaceNames
import de.ericz.worldclockv2.ui.components.AppDialog
import de.ericz.worldclockv2.ui.components.AppTextField
import de.ericz.worldclockv2.ui.components.FieldBorder
import de.ericz.worldclockv2.ui.components.Flag
import de.ericz.worldclockv2.ui.components.Flags
import de.ericz.worldclockv2.ui.components.SearchableDropdown
import de.ericz.worldclockv2.ui.components.buttonPadding
import de.ericz.worldclockv2.ui.components.textButtonPadding
import de.ericz.worldclockv2.ui.theme.ThemeExtras

/**
 * A dialog to create a custom city, or to edit [editing] if given. The available countries and flags are
 * taken from the bundled cities among [cities]. A country offers the time zones of its cities and those
 * of [countryZones] for its flag. [onSave] gets the city and has to close the dialog as well.
 */
@Composable
fun CustomCityDialog(
    cities: List<City>,
    countryZones: Map<String, List<CountryZone>>,
    editing: City?,
    onSave: (City) -> Unit,
    onDismiss: () -> Unit,
) {
    val names = LocalPlaceNames.current
    val clock = LocalAppContainer.current.clock
    val state = remember { CustomCityState(cities, countryZones, names, editing) }
    LaunchedEffect(state, names) { state.relabel(names) }
    AppDialog(
        onDismiss = onDismiss,
        title = {
            if (editing == null) Title(R.drawable.ic_add_location_alt_outlined, R.string.add_custom_city)
            else Title(R.drawable.ic_edit_location_alt_outlined, R.string.edit_custom_city)
        },
        content = {
            val scroll = rememberScrollState()
            Column(Modifier.verticalScroll(scroll)) {
                AppTextField(
                    state = state.name,
                    border = FieldBorder.Underline,
                    label = stringResource(R.string.city_name),
                    leadingIcon = { Icon(painterResource(R.drawable.ic_location_city_rounded), null) },
                )
                Spacer(Modifier.height(8.dp))
                CountryField(state, scroll)
                Spacer(Modifier.height(8.dp))
                TimeZoneField(state, scroll)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.custom_city_offline_hint))
            }
        },
        actions = {
            TextButton(onClick = onDismiss, contentPadding = textButtonPadding()) {
                Text(stringResource(R.string.cancel))
            }
            Button(
                onClick = { onSave(state.save(clock())) },
                enabled = state.canSave,
                colors = ButtonDefaults.buttonColors(
                    disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                    disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                ),
                contentPadding = buttonPadding(),
            ) { Text(stringResource(if (editing == null) R.string.add else R.string.save)) }
        },
        name = stringResource(R.string.alert),
        isEntry = true,
    )
}

@Composable
private fun Title(@DrawableRes icon: Int, @StringRes text: Int) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, tint = ThemeExtras.iconColor)
        Spacer(Modifier.width(12.dp))
        Text(stringResource(text))
    }

@Composable
private fun CountryField(state: CustomCityState, scroll: ScrollState) {
    val country = state.country
    SearchableDropdown(
        state = state.countryMenu,
        label = stringResource(R.string.country),
        scroll = scroll,
        maxMenuHeight = maxMenuHeight(),
        leadingIcon = {
            if (country != null) FlagIcon(country.flag)
            else Icon(painterResource(R.drawable.ic_public_rounded), null)
        },
        error = if (state.unknownCountry == null) null else stringResource(R.string.pick_country_from_list),
        entryIcon = { Flag(it.value, width = 28.dp) },
    )
}

@Composable
private fun TimeZoneField(state: CustomCityState, scroll: ScrollState) = SearchableDropdown(
    state = state.zoneMenu,
    label = stringResource(R.string.iana_time_zone),
    scroll = scroll,
    maxMenuHeight = maxMenuHeight(),
    leadingIcon = { Icon(painterResource(R.drawable.ic_schedule_rounded), null) },
    enabled = state.country != null,
    // Where a picked zone applies, so a preselected one is easy to check.
    helper =
        if (state.country == null) stringResource(R.string.pick_country_first)
        else state.zone?.comment?.ifEmpty { null },
    helperMaxLines = 2,
    error = if (state.isZoneForeign) stringResource(R.string.time_zone_not_in_country) else null,
)

/** A flag in the space of an icon, which it fills as far as its shape allows. */
@Composable
private fun FlagIcon(flag: String) {
    val assets = LocalContext.current.assets
    val picture = remember(assets, flag) { Flags.load(assets, flag) } ?: return
    Image(picture, contentDescription = null, Modifier.size(24.dp), contentScale = ContentScale.Fit)
}

/**
 * The height of the country and time zone menus: 30 % of the screen left above the keyboard, between 120
 * and 300. A menu that does not fit below its field is moved up over the fields, hiding what is typed.
 */
@Composable
private fun maxMenuHeight(): () -> Dp {
    val window = LocalWindowInfo.current
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    return {
        val height = window.containerSize.height - keyboard.getBottom(density)
        with(density) { (height * 0.3f).toDp() }.coerceIn(120.dp, 300.dp)
    }
}
