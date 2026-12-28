package de.ericz.worldclockv2.ui.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import de.ericz.worldclockv2.ui.components.InfoDialog

/** Something the settings tell in a dialog, with [arguments] for the placeholders of the [text]. */
internal class Notice(
    @StringRes val title: Int,
    @StringRes val text: Int? = null,
    vararg val arguments: Any,
)

@Composable
internal fun NoticeDialog(notice: Notice, onDismiss: () -> Unit) = InfoDialog(
    title = stringResource(notice.title),
    text = notice.text?.let { stringResource(it, *notice.arguments) }.orEmpty(),
    onDismiss = onDismiss,
)
