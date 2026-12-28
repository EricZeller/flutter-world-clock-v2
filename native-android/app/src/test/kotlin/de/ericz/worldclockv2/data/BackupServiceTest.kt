package de.ericz.worldclockv2.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.res.AssetFileDescriptor
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.AppBackup
import de.ericz.worldclockv2.model.BackupError
import de.ericz.worldclockv2.model.BackupException
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.FakePreferences
import de.ericz.worldclockv2.testing.resourceText
import de.ericz.worldclockv2.util.StrictJson
import de.ericz.worldclockv2.util.boolean
import de.ericz.worldclockv2.util.string
import de.ericz.worldclockv2.widget.HomeWidgetService
import de.ericz.worldclockv2.widget.WidgetPreferences
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/** Port of test/services/backup_service_test.dart, with files behind the addresses the system hands out. */
@RunWith(AndroidJUnit4::class)
class BackupServiceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store = FakePreferences()
    /** On the clocks of the device, whose date the file is named after. */
    private var now = LocalDateTime.of(2026, 12, 14, 12, 0).atZone(ZoneId.systemDefault()).toInstant()

    /** The app with [store] on the disk, as after a start. */
    private inner class App {
        private val prefs = FlutterPreferences(store)
        private val scope = CoroutineScope(Dispatchers.Unconfined)
        val settings = SettingsStore(prefs, scope, Dispatchers.Unconfined)
        val cities = CityRepository(prefs, Dispatchers.Unconfined) { path -> File("../../assets/$path").readText() }
        val backups = BackupService(
            prefs, cities, settings, HomeWidgetService(context, scope, Dispatchers.Unconfined),
            context.contentResolver, "2.0.0", Dispatchers.Unconfined, Dispatchers.Unconfined,
        ) { now }
    }

    private val custom = City(
        name = "Testville",
        country = "Germany",
        timeZone = "Europe/Berlin",
        flag = "de.webp",
        utc = "+01:00",
        weatherZone = "Testville",
        isCustom = true,
    )

    private fun backup(
        favorites: List<City> = listOf(City.Berlin),
        currentCityIndex: Int = 0,
        settings: Settings = Settings(),
    ) = AppBackup("1.14.0", now, favorites, currentCityIndex, emptyList(), settings)

    // Files

    private fun fileProvider() = Robolectric.setupContentProvider(FileProvider::class.java, "files")

    private val file = Uri.parse("content://files/backup.json")

    @Test
    fun `exports and restores favorites, custom cities and settings`() = runBlocking {
        fileProvider()
        val app = App()
        app.settings.setThemeMode(ThemeMode.Dark)
        app.settings.setUseFahrenheit(true)
        app.settings.setUse24Hour(false)
        app.settings.setColorIndex(1)
        app.settings.setUseCustomColor(true)
        app.settings.setWttrServer("https://custom.example.org")
        app.settings.setWidgetOpacity(0.5)
        app.settings.setWidgetLayout(WidgetLayout.Compact)
        app.settings.setHomeOverview(true)
        app.cities.saveCustomCities(listOf(custom))
        app.cities.saveFavorites(listOf(City.Berlin, custom))
        app.cities.saveCurrentIndex(1)
        val exported = app.settings.settings.value

        var name: String? = null
        val saved = app.backups.exportBackup(app.backups.createBackup()) { fileName, bytes ->
            name = fileName
            app.backups.write(file, bytes)
            true
        }
        assertTrue(saved)
        assertEquals("world-clock-backup-2026-12-14.json", name)

        // Wipe storage to simulate a fresh device.
        store.values.clear()
        val fresh = App()
        assertEquals(Settings(), fresh.settings.settings.value)
        fresh.backups.restoreBackup(fresh.backups.readBackup(file))
        for (restored in listOf(fresh, App())) {
            assertEquals(exported, restored.settings.settings.value)
            assertEquals(listOf(custom), restored.cities.loadCustomCities())
            assertEquals(listOf(City.Berlin, custom), restored.cities.loadFavorites())
            assertEquals(1, restored.cities.loadCurrentIndex())
        }
    }

    @Test
    fun `reads a file of the Flutter app, also with a byte order mark`() = runBlocking {
        val written = resourceText("/reference/data_backup_flutter.json")
        val provider = fileProvider()
        for (mark in listOf("", "\uFEFF")) {
            provider.content = (mark + written).encodeToByteArray()
            assertEquals(written, App().backups.readBackup(file).toJsonString())
        }
    }

    @Test
    fun `replaces a longer file completely`() = runBlocking {
        val provider = fileProvider()
        for (canTruncate in listOf(true, false)) {
            provider.canTruncate = canTruncate
            provider.content = ByteArray(5_000) { 'x'.code.toByte() }
            App().backups.write(file, "{}".encodeToByteArray())
            assertArrayEquals("{}".encodeToByteArray(), provider.content)
        }
    }

    @Test
    fun `a file that is gone is an error of its own`() {
        fileProvider().isGone = true
        for (action in listOf<suspend BackupService.() -> Unit>({ readBackup(file) }, { write(file, ByteArray(1)) })) {
            assertThrows(FileNotFoundException::class.java) { runBlocking { App().backups.action() } }
        }
    }

    @Test
    fun `keeps a file that cannot be read apart from one that is no backup`() {
        shadowOf(context.contentResolver).registerInputStream(
            file,
            object : InputStream() {
                override fun read(): Int = throw IOException("connection lost")
            },
        )
        assertThrows(IOException::class.java) { runBlocking { App().backups.readBackup(file) } }
    }

    @Test
    fun `reports invalidJson on non-UTF-8 file bytes`() {
        val e = assertThrows(BackupException::class.java) {
            App().backups.parseBackup(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0))
        }
        assertEquals(BackupError.InvalidJson, e.error)
    }

    @Test
    fun `rejects oversized backups without reading them to the end`() {
        var read = 0L
        shadowOf(context.contentResolver).registerInputStream(
            file,
            object : InputStream() {
                override fun read(): Int = 32.also { read++ }

                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    buffer.fill(32, offset, offset + length)
                    read += length
                    return length
                }
            },
        )
        val e = assertThrows(BackupException::class.java) { runBlocking { App().backups.readBackup(file) } }
        assertEquals(BackupError.InvalidFormat, e.error)
        assertEquals(5_242_880, BackupService.MAX_BACKUP_BYTES)
        assertEquals(BackupService.MAX_BACKUP_BYTES + 1L, read)

        val largest = ByteArray(BackupService.MAX_BACKUP_BYTES) { 32 }
        "{}".encodeToByteArray().copyInto(largest)
        val small = assertThrows(BackupException::class.java) { App().backups.parseBackup(largest) }
        assertTrue("not too large: ${small.message}", "format identifier" in small.message!!)
    }

    // Restore

    @Test
    fun `restores the names the user gave cities`() = runBlocking {
        val app = App()
        app.cities.saveFavorites(listOf(City.Berlin.withLabel("Oma")))
        val file = app.backups.createBackup().toJsonString()
        store.values.clear()
        val fresh = App()
        fresh.backups.restoreBackup(AppBackup.fromJsonString(file))
        assertEquals("Oma", fresh.cities.loadFavorites().single().label)
    }

    @Test
    fun `resolves outdated bundled city metadata on restore`() = runBlocking {
        val outdated = City("Berlin", "Germany", "Europe/Berlin", "de.png", "+99:00", "Berlin")
        val app = App()
        app.backups.restoreBackup(app.backups.parseBackup(backup(listOf(outdated)).toJsonString().encodeToByteArray()))
        val restored = app.cities.loadFavorites().single()
        assertEquals("Berlin", restored.name)
        assertEquals("de.webp", restored.flag)
        assertNotEquals("+99:00", restored.utc)
    }

    @Test
    fun `an http server of a backup becomes the default one, since the app only loads over https`() = runBlocking {
        val app = App()
        val file = backup(settings = Settings(wttrServer = "http://weather.example.org")).toJsonString()
        assertTrue("the export keeps what is stored", "http://weather.example.org" in file)
        app.backups.restoreBackup(AppBackup.fromJsonString(file))
        assertEquals(Settings.DEFAULT_WTTR_SERVER, app.settings.settings.value.wttrServer)
    }

    @Test
    fun `the restored settings survive a restart and reach the widgets`() = runBlocking {
        val restored = AppBackup.fromJsonString(resourceText("/reference/data_backup_flutter.json"))
        App().backups.restoreBackup(restored)
        assertEquals(restored.settings.copy(customColor = seedColors[2]), App().settings.settings.value)

        val widgets = WidgetPreferences.of(context)
        assertEquals(false, widgets.all["use24hr"])
        assertEquals("0.35", widgets.all["widgetOpacity"])
        assertEquals("compact", widgets.all["widgetLayout"])
    }

    @Test
    fun `a widget lets go of a custom city the backup does not have`() = runBlocking {
        val app = App()
        app.cities.saveCustomCities(listOf(custom))
        app.cities.saveWidgetCity(7, custom)
        app.cities.saveWidgetCity(8, City.Berlin)
        app.backups.restoreBackup(backup())
        assertEquals(setOf(8), app.cities.loadWidgetCities().keys)
    }

    @Test
    fun `opens the city that was shown when cities before it become one`() = runBlocking {
        // Berlin twice, which only a backup made by hand can have.
        val newYork = City("New York", "United States", "America/New_York", "us.webp", "-04:00", "New York")
        val paris = City("Paris", "France", "Europe/Paris", "fr.webp", "+02:00", "Paris")
        val app = App()
        app.backups.restoreBackup(
            backup(listOf(City.Berlin, City.Berlin.withLabel("Oma"), newYork, paris), currentCityIndex = 2),
        )
        assertEquals(listOf(City.Berlin, newYork, paris), app.cities.loadFavorites())
        assertEquals(1, app.cities.loadCurrentIndex())
    }

    @Test
    fun `on a full disk fails and leaves the cities as they were`() = runBlocking {
        val app = App()
        app.cities.saveCustomCities(listOf(custom))
        app.cities.saveFavorites(listOf(custom, City.Berlin))
        app.cities.saveCurrentIndex(1)
        for (failing in listOf(CityRepository.FAVORITES, CityRepository.CUSTOM_CITIES, CityRepository.SELECTED_CITY)) {
            store.failing = "flutter.$failing"
            assertThrows(failing, IOException::class.java) { runBlocking { app.backups.restoreBackup(backup()) } }
            assertEquals(listOf(custom, City.Berlin), app.cities.loadFavorites())
            assertEquals(custom, app.cities.loadSelectedCity())
            assertEquals(listOf(custom), app.cities.loadCustomCities())
            assertEquals(1, app.cities.loadCurrentIndex())
        }
    }

    @Test
    fun `fails when a setting could not be stored and leaves everything as it was`() = runBlocking {
        val app = App()
        app.settings.setThemeMode(ThemeMode.Light)
        app.settings.setUseFahrenheit(true)
        app.settings.setWidgetLayout(WidgetLayout.Compact)
        app.cities.saveCustomCities(listOf(custom))
        app.cities.saveFavorites(listOf(custom, City.Berlin))
        app.cities.saveCurrentIndex(1)
        app.cities.saveWidgetCity(7, custom)
        val before = app.settings.settings.value
        val file = backup(settings = Settings(themeMode = ThemeMode.Dark, use24Hour = false))
        for (failing in listOf(
            CityRepository.CURRENT_INDEX, PrefKeys.THEME_MODE, PrefKeys.USE_FAHRENHEIT, PrefKeys.WIDGET_LAYOUT,
        )) {
            store.failing = "flutter.$failing"
            assertThrows(failing, IOException::class.java) { runBlocking { app.backups.restoreBackup(file) } }
            for (shown in listOf(app, App())) {
                assertEquals(failing, before, shown.settings.settings.value)
                assertEquals(failing, listOf(custom, City.Berlin), shown.cities.loadFavorites())
                assertEquals(failing, listOf(custom), shown.cities.loadCustomCities())
                assertEquals(failing, 1, shown.cities.loadCurrentIndex())
                assertEquals(failing, mapOf(7 to custom), shown.cities.loadWidgetCities())
            }
        }
        assertTrue("the widgets are not told of anything", WidgetPreferences.of(context).all.isEmpty())
    }

    @Test
    fun `a restore goes on to its end when its page is closed`() = runBlocking {
        val app = App()
        app.cities.saveCustomCities(listOf(custom))
        val page = launch {
            coroutineContext.cancel()
            app.backups.restoreBackup(backup(settings = Settings(themeMode = ThemeMode.Light)))
        }
        page.join()
        assertTrue(app.cities.loadCustomCities().isEmpty())
        assertEquals(ThemeMode.Light, App().settings.settings.value.themeMode)
    }

    // An export that never finished

    @Test
    fun `an export that never finished is reported once`() = runBlocking {
        // The app is ended while the dialog is open: the call never returns.
        val app = App()
        val export = launch { app.backups.exportBackup(backup()) { _, _ -> awaitCancellation() } }
        yield()
        assertEquals(true, store.values["flutter.backupExportPending"])
        val next = App()
        assertTrue(next.backups.takeInterruptedExport())
        assertFalse(next.backups.takeInterruptedExport())
        export.cancelAndJoin()
    }

    @Test
    fun `an export whose page is closed is reported as well, since its file stays empty`() = runBlocking {
        val app = App()
        val export = launch { app.backups.exportBackup(backup()) { _, _ -> awaitCancellation() } }
        yield()
        export.cancelAndJoin()
        assertTrue(app.backups.takeInterruptedExport())
    }

    @Test
    fun `nothing is reported after a finished, canceled or failed export`() = runBlocking {
        val app = App()
        suspend fun export(save: suspend () -> Boolean) = app.backups.exportBackup(backup()) { _, _ -> save() }
        assertTrue(export { true })
        assertFalse(app.backups.takeInterruptedExport())
        assertFalse(export { false })
        assertFalse(app.backups.takeInterruptedExport())
        assertThrows(IOException::class.java) { runBlocking { export { throw IOException("full") } } }
        assertFalse(app.backups.takeInterruptedExport())
        assertNull(store.values["flutter.backupExportPending"])
    }

    @Test
    fun `a mark of another type is none`() = runBlocking {
        for (mark in listOf<Any>("true", 1L)) {
            store.values["flutter.backupExportPending"] = mark
            assertFalse("$mark", App().backups.takeInterruptedExport())
        }
    }

    // What is exported

    @Test
    fun `exports what is stored, with the shown city within the favorites`() = runBlocking {
        val app = App()
        app.cities.saveFavorites(listOf(City.Berlin))
        app.cities.saveCurrentIndex(7)
        val backup = app.backups.createBackup()
        assertEquals(0, backup.currentCityIndex)
        assertEquals("2.0.0", backup.appVersion)
        assertEquals(now, backup.exportedAt)
        val data = StrictJson.parseToJsonElement(backup.toJsonString()).jsonObject.getValue("data").jsonObject
        assertEquals("Berlin", data.getValue("favorites").jsonArray.single().jsonObject["name"].string)
        assertEquals(JsonArray(emptyList()), data["customCities"])
        assertEquals(true, data.getValue("settings").jsonObject["use24hr"].boolean)
    }

    /** One file of another app, such as the one that shows the system dialog. */
    class FileProvider : ContentProvider() {
        private val file by lazy { File.createTempFile("backup", ".json", context!!.cacheDir) }
        var canTruncate = true
        var isGone = false
        var content: ByteArray
            get() = file.readBytes()
            set(value) = file.writeBytes(value)

        override fun onCreate() = true

        override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor {
            if (isGone) throw FileNotFoundException("$uri")
            if (mode == "wt" && !canTruncate) throw IllegalArgumentException("Bad mode: wt")
            // Without the t, files keep what is behind the new content.
            val flags = if (mode == "w") ParcelFileDescriptor.MODE_WRITE_ONLY else ParcelFileDescriptor.parseMode(mode)
            return AssetFileDescriptor(ParcelFileDescriptor.open(file, flags), 0, AssetFileDescriptor.UNKNOWN_LENGTH)
        }

        override fun query(uri: Uri, columns: Array<String>?, where: String?, args: Array<String>?, order: String?) =
            null

        override fun getType(uri: Uri) = "application/json"

        override fun insert(uri: Uri, values: ContentValues?) = null

        override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0

        override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
    }
}
