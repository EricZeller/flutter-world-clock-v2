package de.ericz.worldclockv2.ui.components

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.theme.AppFont

/**
 * The header all pages of the app share. A [title] that is too long for it is drawn smaller.
 *
 * @param isScrolledUnder see [AppBar], as for the other parts
 */
@Composable
fun PageAppBar(
    title: String,
    modifier: Modifier = Modifier,
    isScrolledUnder: Boolean = false,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    bottom: @Composable () -> Unit = {},
) = AppBar(
    title = { FitScaleDown { AppBarTitle(title, fontSize = 24f, font = AppFont.Pacifico) } },
    modifier = modifier,
    containerColor = MaterialTheme.colorScheme.primaryContainer,
    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    isScrolledUnder = isScrolledUnder,
    navigationIcon = navigationIcon,
    actions = actions,
    bottom = bottom,
)

/** Flutter's `BackButton`, the [PageAppBar]'s navigation icon on the pages above the tabs. */
@Composable
fun BackButton(onBack: () -> Unit) =
    AppIconButton(R.drawable.ic_arrow_back, stringResource(R.string.back), onBack)
