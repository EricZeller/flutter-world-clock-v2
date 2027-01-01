package de.ericz.worldclockv2.ui.cities

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.components.AppIconButton
import de.ericz.worldclockv2.ui.components.CheckboxTile
import de.ericz.worldclockv2.ui.components.CityFlag
import de.ericz.worldclockv2.ui.components.ListTile
import de.ericz.worldclockv2.ui.components.MenuButton
import de.ericz.worldclockv2.ui.components.MenuItem
import de.ericz.worldclockv2.ui.components.Tooltip
import de.ericz.worldclockv2.ui.components.flutterShadow
import de.ericz.worldclockv2.ui.theme.TextRole
import de.ericz.worldclockv2.ui.theme.textStyle

// The tiles take what they show instead of a city: cities are equal although
// their names or flags differ, so Compose would leave an edited one as it was.

@Composable
private fun CityName(name: String, modifier: Modifier = Modifier) = Text(
    name,
    modifier,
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
        Row {
            CityFlag(flag)
            // The flag is as high up as that of any other city, and the icon of the menu beside it.
            if (isCustom) CustomCityMenu(onEdit, onDelete, Modifier.offset(y = (-8).dp))
        }
    },
    isCheckboxFirst = true,
    isThreeLine = true,
)

@Composable
private fun CustomCityMenu(onEdit: () -> Unit, onDelete: () -> Unit, modifier: Modifier) = MenuButton(
    icon = R.drawable.ic_more_vert,
    description = stringResource(R.string.show_menu),
    items = listOf(
        MenuItem(stringResource(R.string.edit), onClick = onEdit),
        MenuItem(stringResource(R.string.delete), onClick = onDelete),
    ),
    modifier = modifier,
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
) {
    val edit = stringResource(R.string.edit)
    ListTile(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CityName(name, Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(8.dp))
                Icon(
                    painterResource(R.drawable.ic_edit_outlined),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        // Screen readers say what a tap does where others see the pencil.
        modifier = modifier.semantics { onClick(label = edit, action = null) },
        subtitle = { Text(details) },
        leading = { CityFlag(flag) },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconButton(
                    R.drawable.ic_remove_circle_outline,
                    stringResource(R.string.remove_from_favorites),
                    onRemove,
                )
                Handle(handle)
            }
        },
        onClick = onEdit,
    )
}

/** Tells what it is for if it is held without being moved. */
@Composable
private fun Handle(modifier: Modifier) {
    val label = stringResource(R.string.reorder_city)
    Tooltip(label) {
        Icon(painterResource(R.drawable.ic_drag_handle), contentDescription = label, modifier.padding(12.dp))
    }
}
