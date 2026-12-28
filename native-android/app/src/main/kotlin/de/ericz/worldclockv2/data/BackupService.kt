package de.ericz.worldclockv2.data

import android.content.ContentResolver
import android.net.Uri
import de.ericz.worldclockv2.model.AppBackup
import de.ericz.worldclockv2.model.BackupError
import de.ericz.worldclockv2.model.BackupException
import de.ericz.worldclockv2.util.decodeUtf8
import de.ericz.worldclockv2.widget.HomeWidgetService
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Creates, exports, imports and restores [AppBackup] files. */
class BackupService(
    private val prefs: FlutterPreferences,
    private val cities: CityRepository,
    private val settings: SettingsStore,
    private val widgets: HomeWidgetService,
    private val files: ContentResolver,
    private val appVersion: String,
    /** Where the preferences are written. */
    private val storage: CoroutineDispatcher,
    /** Where files are read and written, which can take long in a cloud. */
    private val io: CoroutineDispatcher,
    private val clock: () -> Instant = Instant::now,
) {
    /**
     * Collects the current favorites, custom cities and settings into a
     * versioned [AppBackup] snapshot.
     */
    suspend fun createBackup(): AppBackup {
        val favorites = cities.loadFavorites()
        return AppBackup(
            appVersion = appVersion,
            exportedAt = clock(),
            favorites = favorites,
            currentCityIndex = cities.loadCurrentIndex().coerceIn(0, favorites.lastIndex),
            customCities = cities.loadCustomCities(),
            settings = settings.settings.value,
        )
    }

    /**
     * Has [save] ask the user for a file and write [backup] to it, see
     * [write]. Returns what it returns: `false` if the user canceled.
     *
     * If the app or its activity ends meanwhile, [takeInterruptedExport]
     * reports that at the next start.
     */
    suspend fun exportBackup(
        backup: AppBackup,
        save: suspend (fileName: String, bytes: ByteArray) -> Boolean,
    ): Boolean {
        val bytes = backup.toJsonString().encodeToByteArray()
        withContext(storage) { prefs.setBoolean(EXPORT_PENDING, true) }
        val saved = try {
            save(backup.suggestedFileName, bytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            endExport()
            throw e
        }
        endExport()
        return saved
    }

    private suspend fun endExport() = withContext(NonCancellable + storage) { prefs.remove(EXPORT_PENDING) }

    /**
     * Whether the app was ended while the save dialog of an export was open,
     * as Android does when it needs the memory. The dialog has created the
     * file by then, but nothing is written to it. Reported only once.
     */
    suspend fun takeInterruptedExport(): Boolean = withContext(storage) {
        val isPending = prefs.getBoolean(EXPORT_PENDING) == true
        if (isPending) prefs.remove(EXPORT_PENDING)
        isPending
    }

    /** Replaces the content of the file at [uri]. Throws an exception if that is not possible. */
    suspend fun write(uri: Uri, bytes: ByteArray) = withContext(io) {
        openEmpty(uri).use { it.write(bytes) }
    }

    /** Not every provider of files can empty one while opening it. */
    private fun openEmpty(uri: Uri): OutputStream {
        try {
            files.openOutputStream(uri, "wt")?.let { return it }
        } catch (_: Exception) {
            // A real failure is thrown again below.
        }
        val stream = files.openOutputStream(uri, "w") ?: throw IOException("Cannot write to the file")
        try {
            (stream as? FileOutputStream)?.channel?.truncate(0)
        } catch (_: IOException) {
            // A pipe has nothing to empty.
        }
        return stream
    }

    /**
     * Reads the file at [uri] into an [AppBackup]. Throws a [BackupException]
     * if it is not a valid or supported backup, and another exception if it
     * cannot be read.
     */
    suspend fun readBackup(uri: Uri): AppBackup = withContext(io) {
        val stream = files.openInputStream(uri) ?: throw IOException("Cannot read the file")
        parseBackup(stream.use { it.readAtMost(MAX_BACKUP_BYTES + 1) })
    }

    /** Whatever size the provider of a file tells, not more than this is read. */
    private fun InputStream.readAtMost(limit: Int): ByteArray {
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (bytes.size() < limit) {
            val count = read(buffer, 0, minOf(buffer.size, limit - bytes.size()))
            if (count < 0) break
            bytes.write(buffer, 0, count)
        }
        return bytes.toByteArray()
    }

    /** Throws a [BackupException] if [bytes] are not a valid or supported backup. */
    fun parseBackup(bytes: ByteArray): AppBackup {
        if (bytes.size > MAX_BACKUP_BYTES) {
            throw BackupException(BackupError.InvalidFormat, "Backup file is too large.")
        }
        val source = try {
            bytes.decodeUtf8()
        } catch (e: IllegalArgumentException) {
            throw BackupException(BackupError.InvalidJson, e.message, cause = e)
        }
        return AppBackup.fromJsonString(source)
    }

    /**
     * Stores all data from [backup] and updates the home screen widgets; once
     * begun, to the end. If something could not be stored everything stays as
     * it was, and an [IOException] is thrown.
     */
    suspend fun restoreBackup(backup: AppBackup) = withContext(NonCancellable) {
        val favorites = cities.resolveCities(backup.favorites)
        // Two cities of the backup can become the same bundled one, which moves
        // those behind them.
        val current = cities.resolveCities(listOf(backup.favorites[backup.currentCityIndex])).single()

        val previousFavorites = cities.loadFavorites()
        val previousCustomCities = cities.loadCustomCities()
        val previousIndex = cities.loadCurrentIndex()
        val isStored = cities.saveFavorites(favorites) &&
            cities.saveCustomCities(backup.customCities) &&
            cities.saveCurrentIndex(favorites.indexOf(current)) &&
            settings.replaceAll(backup.settings)
        if (!isStored) {
            // Android keeps in memory what it could not store and would store it
            // along with the next change.
            cities.saveFavorites(previousFavorites)
            cities.saveCustomCities(previousCustomCities)
            cities.saveCurrentIndex(previousIndex)
            throw IOException("The backup could not be stored.")
        }

        // Widgets let go of a custom city that is gone, as when it is deleted.
        for (city in previousCustomCities) {
            if (city !in backup.customCities) cities.replaceWidgetCity(city, null)
        }
        widgets.updateTimeFormat(backup.settings.use24Hour)
        widgets.updateAppearance(backup.settings.widgetOpacity, backup.settings.widgetLayout)
        Unit
    }

    companion object {
        const val MAX_BACKUP_BYTES = 5 * 1024 * 1024

        /** Stored while the save dialog is open. */
        const val EXPORT_PENDING = "backupExportPending"
    }
}
