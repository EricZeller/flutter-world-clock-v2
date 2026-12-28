package de.ericz.worldclockv2.ui.cities

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.components.AppIconButton
import de.ericz.worldclockv2.ui.components.CheckboxTile
import de.ericz.worldclockv2.ui.components.Flag
import de.ericz.worldclockv2.ui.components.ListTile
import de.ericz.worldclockv2.ui.components.MenuButton
import de.ericz.worldclockv2.ui.components.MenuItem
import de.ericz.worldclockv2.ui.components.breakableAtHyphens
import de.ericz.worldclockv2.ui.components.flutterShadow
import de.ericz.worldclockv2.ui.theme.TextRole
import de.ericz.worldclockv2.ui.theme.textStyle

// The tiles take what they show instead of a city: cities are equal although
// their names or flags differ, so Compose would leave an edited one as it was.

/** The [flag] of a city, or a star for a custom city without one. */
@Composable
private fun CityFlag(flag: String) {
    if (flag.isEmpty()) {
        Box(Modifier.width(40.dp), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_star_rounded), contentDescription = null)
        }
    } else {
        Flag(flag)
    }
}

@Composable
private fun CityName(name: String, modifier: Modifier = Modifier) = Text(
    breakableAtHyphens(name),
    // Screen readers get the name as it is.
    modifier.semantics { text = AnnotatedString(name) },
    style = textStyle(TextRole.BodyLarge, fontSize = 20f, weight = FontWeight.Bold),
)

/** List entry of the city list; the check box adds it to the favorites. */
@Composable
fun CityTile(
    name: String,
    details: String,
    timeZone: String,
    flag: String,
    isCustom: Boolean,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) = CheckboxTile(
    value = isFavorite,
    onChange = { onToggleFavorite() },
    title = { CityName(name) },
    modifier = modifier,
    subtitle = { Text("$details \n$timeZone") },
    secondary = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CityFlag(flag)
            if (isCustom) CustomCityMenu(onEdit, onDelete)
        }
    },
    isCheckboxFirst = true,
    isThreeLine = true,
)

@Composable
private fun CustomCityMenu(onEdit: () -> Unit, onDelete: () -> Unit) = MenuButton(
    icon = R.drawable.ic_more_vert,
    description = stringResource(R.string.show_menu),
    items = listOf(
        MenuItem(stringResource(R.string.edit), onClick = onEdit),
        MenuItem(stringResource(R.string.delete), onClick = onDelete),
    ),
)

/** Suggests the city of the device's time zone as a favorite. */
@Composable
fun DeviceCityTile(name: String, flag: String, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .padding(start = 8.dp, top = 8.dp, end = 8.dp)
            .flutterShadow(1.dp, shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, shape),
    ) {
        ListTile(
            title = { CityName(name) },
            subtitle = { Text(stringResource(R.string.device_time_zone)) },
            leading = { CityFlag(flag) },
            trailing = { AppIconButton(R.drawable.ic_add_circle_outline, stringResource(R.string.add), onAdd) },
        )
    }
}

/** Entry of the favorites. A tap edits the name, the [handle] moves it to another place. */
@Composable
fun FavoriteTile(
    name: String,
    details: String,
    flag: String,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    handle: Modifier = Modifier,
) = ListTile(
    title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CityName(name, Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(8.dp))
            Icon(
                painterResource(R.drawable.ic_edit_outlined),
                contentDescription = stringResource(R.string.edit),
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    },
    modifier = modifier,
    subtitle = { Text(details) },
    leading = { CityFlag(flag) },
    trailing = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIconButton(
                R.drawable.ic_remove_circle_outline,
                stringResource(R.string.remove_from_favorites),
                onRemove,
            )
            Icon(
                painterResource(R.drawable.ic_drag_handle),
                contentDescription = stringResource(R.string.reorder_city),
                modifier = handle.padding(8.dp),
            )
        }
    },
    onClick = onEdit,
)
