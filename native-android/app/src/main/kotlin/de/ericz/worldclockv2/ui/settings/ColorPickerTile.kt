package de.ericz.worldclockv2.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.seedColors
import de.ericz.worldclockv2.ui.components.DropdownButton
import de.ericz.worldclockv2.ui.components.ListTile
import de.ericz.worldclockv2.ui.theme.TextRole
import de.ericz.worldclockv2.ui.theme.textStyle

/** Selects one of the [seedColors] by its index. */
@Composable
internal fun ColorPickerTile(selectedIndex: Int, onSelected: (Int) -> Unit) = ListTile(
    title = { Text(stringResource(R.string.select_color)) },
    modifier = Modifier.semantics { role = Role.Button },
    leading = {
        Icon(
            painter = painterResource(R.drawable.ic_format_color_fill_rounded),
            contentDescription = null,
            tint = Color(seedColors[selectedIndex]),
        )
    },
    trailing = {
        DropdownButton(selectedIndex, seedColors.indices.toList(), onSelected) { index ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(20.dp).background(Color(seedColors[index]), CircleShape))
                Spacer(Modifier.width(5.dp))
                Text(seedColorNames[index], style = textStyle(TextRole.TitleMedium, fontSize = 13f))
            }
        }
    },
)
