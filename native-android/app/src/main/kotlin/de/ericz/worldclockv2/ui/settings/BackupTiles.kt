package de.ericz.worldclockv2.ui.settings

import android.util.Log
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.AppBackup
import de.ericz.worldclockv2.model.BackupError
import de.ericz.worldclockv2.model.BackupException
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.components.AppDialog
import de.ericz.worldclockv2.ui.components.InfoDialog
import de.ericz.worldclockv2.ui.components.ListTile
import de.ericz.worldclockv2.ui.components.buttonPadding
import de.ericz.worldclockv2.ui.components.rememberHaptics
import de.ericz.worldclockv2.ui.components.textButtonPadding
import de.ericz.worldclockv2.ui.currentSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch

private const val TAG = "BackupTiles"

/** Saves the cities and settings to a file and restores them, with the file dialogs of the system. */
@Composable
internal fun BackupTiles(onNotice: (Notice) -> Unit, onExported: () -> Unit, onRestored: () -> Unit) {
    val container = LocalAppContainer.current
    val backups = container.backups
    val askWhereToSave = rememberFileDialog(CreateJsonFile)
    val askWhatToOpen = rememberFileDialog(OpenFile)
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    var isBusy by remember { mutableStateOf(false) }
    var question by remember { mutableStateOf<RestoreQuestion?>(null) }

    // The system opens only one file dialog, so a second one would fail and report that.
    fun start(transfer: suspend () -> Unit) {
        if (isBusy) return
        isBusy = true
        haptics.lightImpact()
        scope.launch {
            try {
                transfer()
            } finally {
                isBusy = false
            }
        }
    }

    suspend fun save() {
        val isSaved = try {
            backups.exportBackup(backups.createBackup()) { name, bytes ->
                val file = askWhereToSave(name)
                if (file != null) backups.write(file, bytes)
                file != null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not export the backup", e)
            onNotice(Notice(R.string.backup_export, R.string.backup_export_failed))
            return
        }
        if (isSaved) onExported()
    }

    suspend fun restore() {
        val backup = try {
            backups.readBackup(askWhatToOpen(Unit) ?: return)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not import the backup", e)
            onNotice(importFailure(e))
            return
        }
        val asked = RestoreQuestion(backup)
        question = asked
        try {
            if (!asked.answer.await()) return
            backups.restoreBackup(backup)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not restore the backup", e)
            onNotice(Notice(R.string.backup_import, R.string.backup_restore_failed))
            return
        } finally {
            // Not before: a city chosen while the backup is stored would bring the old list back.
            question = null
        }
        // The backup may have brought another server.
        container.weather.forgetServerFailures()
        onRestored()
    }

    ListTile(
        title = { Text(stringResource(R.string.backup_export)) },
        subtitle = { Text(stringResource(R.string.backup_export_subtitle)) },
        leading = { Icon(painterResource(R.drawable.ic_upload_file_outlined), contentDescription = null) },
        onClick = { start { save() } },
    )
    ListTile(
        title = { Text(stringResource(R.string.backup_import)) },
        subtitle = { Text(stringResource(R.string.backup_import_subtitle)) },
        leading = { Icon(painterResource(R.drawable.ic_download_outlined), contentDescription = null) },
        onClick = { start { restore() } },
    )
    question?.let { RestoreDialog(it.backup, onAnswer = it.answer::complete) }
}

private fun importFailure(cause: Exception): Notice {
    val title = R.string.backup_import
    return when {
        cause !is BackupException -> Notice(title, R.string.backup_import_failed)
        cause.error != BackupError.UnsupportedVersion -> Notice(title, R.string.backup_invalid_file)
        else -> Notice(title, R.string.backup_unsupported_version, cause.schemaVersion ?: 0)
    }
}

private class RestoreQuestion(val backup: AppBackup) {
    val answer = CompletableDeferred<Boolean>()
}

@Composable
private fun RestoreDialog(backup: AppBackup, onAnswer: (Boolean) -> Unit) {
    val server = backup.settings.wttrServer
    val contents =
        stringResource(R.string.backup_import_confirm_body, backup.favorites.size, backup.customCities.size)
    val currentServer = currentSettings().wttrServer
    // It gets the names of all cities, so it never changes unnoticed. Still said once it is stored.
    val newServer =
        if (remember(backup) { server == currentServer }) null
        else stringResource(R.string.backup_import_server, server)
    val widgets = stringResource(R.string.backup_import_widgets)
    val title = stringResource(R.string.backup_import_confirm_title)
    AppDialog(
        onDismiss = { onAnswer(false) },
        title = { Text(title) },
        content = {
            Text(
                listOfNotNull(contents, newServer, widgets).joinToString("\n\n"),
                Modifier.verticalScroll(rememberScrollState()),
            )
        },
        actions = {
            TextButton(onClick = { onAnswer(false) }, contentPadding = textButtonPadding()) {
                Text(stringResource(R.string.cancel))
            }
            Button(onClick = { onAnswer(true) }, contentPadding = buttonPadding()) {
                Text(stringResource(R.string.backup_restore_action))
            }
        },
        name = title,
    )
}

/**
 * Tells once that Android ended the app while the dialog of an export was open. The dialog had created
 * the file by then, but nothing was written to it. Belongs to the start of the app.
 */
@Composable
fun InterruptedExportReport() {
    val backups = LocalAppContainer.current.backups
    var isShown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(backups) { if (backups.takeInterruptedExport()) isShown = true }
    if (isShown) {
        InfoDialog(
            title = stringResource(R.string.backup_export),
            text = stringResource(R.string.backup_export_interrupted),
            onDismiss = { isShown = false },
        )
    }
}
