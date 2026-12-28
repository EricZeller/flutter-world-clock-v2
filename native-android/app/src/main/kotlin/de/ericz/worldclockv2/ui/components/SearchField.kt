package de.ericz.worldclockv2.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R

/** The field above a list of cities. While something is searched it tells how many [results] there are. */
@Composable
fun SearchField(search: TextFieldState, results: Int) = AppTextField(
    state = search,
    modifier = Modifier.padding(start = 8.dp, top = 8.dp, end = 8.dp),
    label = stringResource(R.string.search_city),
    suffix =
        if (search.text.isBlank()) null
        // In French and Portuguese Android would take the singular for 0 as well.
        else pluralStringResource(R.plurals.search_hint, if (results == 1) 1 else 2, "$results"),
    leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
)
