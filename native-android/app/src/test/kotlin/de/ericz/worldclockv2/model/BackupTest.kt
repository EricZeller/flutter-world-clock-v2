package de.ericz.worldclockv2.model

import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.ThemeMode
import de.ericz.worldclockv2.data.WidgetLayout
import de.ericz.worldclockv2.testing.DataReference
import de.ericz.worldclockv2.testing.resourceText
import de.ericz.worldclockv2.testing.withDeviceZone
import de.ericz.worldclockv2.util.int
import de.ericz.worldclockv2.util.string
import de.ericz.worldclockv2.util.toDartJson
import java.io.File
import java.time.Instant
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.function.ThrowingRunnable

/** Port of test/models/backup_test.dart, and the exchange of files with the Flutter app. */
class BackupTest {
    private val tokyo = City(
        name = "Tokyo",
        country = "Japan",
        timeZone = "Asia/Tokyo",
        flag = "jp.webp",
        utc = "+09:00",
        weatherZone = "35.69,139.69",
        latitude = 35.6895,
        longitude = 139.0,
        population = 9_733_276,
        isCapital = true,
    )
    private val paris = City(
        name = "Paris",
        country = "France",
        timeZone = "Europe/Paris",
        flag = "fr.webp",
        utc = "+02:00",
        weatherZone = "48.86,2.35",
        latitude = 48.85341,
        longitude = 2.3488,
    )
    private val village = City(
        name = "Dörfchen / \"Süd\" \\ 1",
        country = "",
        timeZone = "Europe/London",
        flag = "",
        utc = "+01:00",
        weatherZone = "Dörfchen",
        latitude = 51.4778,
        longitude = -0.0005,
        isCustom = true,
    )

    /** The same values as in tools/reference/data_reference_test.dart, none of them a default. */
    private fun sampleBackup(appVersion: String) = AppBackup(
        appVersion = appVersion,
        exportedAt = Instant.parse("2026-12-14T10:30:05.006007Z"),
        favorites = listOf(City.Berlin, tokyo, paris.withLabel("Oma \"Lotti\"\n👵🏽"), village),
        currentCityIndex = 1,
        customCities = listOf(village),
        settings = Settings(
            themeMode = ThemeMode.Dark,
            use24Hour = false,
            showSeconds = false,
            showSecondsLocal = true,
            showMoreInfo = false,
            showSunTimes = false,
            showMoonPhase = false,
            showTimeDiff = false,
            showCalendarWeek = false,
            showUtcOffset = true,
            showIanaZone = true,
            showDayOfYear = true,
            showCoordinates = true,
            useFahrenheit = true,
            useCustomColor = true,
            colorIndex = 2,
            wttrServer = "https://weather.example.org",
            widgetOpacity = 0.35,
            widgetLayout = WidgetLayout.Compact,
            homeOverview = true,
        ),
    )

    // Exchange with the Flutter app

    @Test
    fun `writes the same file as the Flutter app`() {
        assertEquals(resourceText("/reference/data_backup_flutter.json"), sampleBackup("1.15.0").toJsonString())
    }

    @Test
    fun `writes the same file also without custom cities`() {
        val exportedAt = Instant.parse("2026-12-14T10:30:00Z")
        val backup = AppBackup("1.14.0", exportedAt, listOf(City.Berlin), 0, emptyList(), Settings())
        assertEquals(resourceText("/reference/data_backup_flutter_plain.json"), backup.toJsonString())
    }

    @Test
    fun `reads a file of the Flutter app without losing data`() {
        val source = resourceText("/reference/data_backup_flutter.json")
        val backup = AppBackup.fromJsonString(source)
        val expected = sampleBackup("1.15.0")
        assertEquals(expected.appVersion, backup.appVersion)
        assertEquals(expected.exportedAt, backup.exportedAt)
        assertEquals(expected.favorites, backup.favorites)
        assertEquals(expected.favorites.map { it.toJson() }, backup.favorites.map { it.toJson() })
        assertEquals(expected.currentCityIndex, backup.currentCityIndex)
        assertEquals(expected.customCities.map { it.toJson() }, backup.customCities.map { it.toJson() })
        assertEquals(expected.settings, backup.settings)
        assertEquals(source, backup.toJsonString())
    }

    /**
     * The Dart test in tools/reference reads this file. If the format changes
     * on purpose, copy it from app/build/reference.
     */
    @Test
    fun `writes the file that the Flutter app is tested with`() {
        val written = sampleBackup("2.0.0").toJsonString()
        File("build/reference/data_backup_native.json").apply { parentFile!!.mkdirs() }.writeText(written)
        assertEquals(resourceText("/reference/data_backup_native.json"), written)
    }

    @Test
    fun `accepts and rejects the same files as the Flutter app`() {
        val cases = DataReference.load("data_backup").getValue("cases").jsonArray.map { it.jsonObject }
        assertTrue(cases.size > 100)
        for (case in cases) {
            val name = case["name"].string!!
            // The owner's decision for the native app: servers are only asked
            // over https, so a backup with another one gets the default server.
            val expected = case["backup"].string
                ?.replace(Regex("\"wttrServer\":\"http://[^\"]*\""), "\"wttrServer\":\"https://wttr.in\"")
            try {
                val backup = AppBackup.fromJsonString(case["source"].string!!)
                assertEquals(name, expected, backup.toJson().toDartJson())
            } catch (e: BackupException) {
                assertEquals(name, case["error"].string, e.error.name.replaceFirstChar(Char::lowercase))
                assertEquals(name, case["schemaVersion"].int, e.schemaVersion)
            }
        }
    }

    @Test
    fun `half an emoji in a name survives the file`() {
        val city = City.Berlin.withLabel("Oma \ud83d")
        val backup = AppBackup("", Instant.EPOCH, listOf(city), 0, emptyList(), Settings())
        val file = backup.toJsonString().encodeToByteArray()
        assertEquals("Oma \ud83d", AppBackup.fromJsonString(file.decodeToString()).favorites.single().label)
    }

    // Port of the Dart tests

    private fun backup(edit: MutableMap<String, JsonElement>.() -> Unit): AppBackup {
        val json = buildJsonObject {
            put("format", AppBackup.FORMAT_ID)
            put("schemaVersion", 1)
            putJsonObject("data") { put("favorites", JsonArray(listOf(City.Berlin.toJson()))) }
        }
        return AppBackup.fromJson(JsonObject(json.toMutableMap().apply(edit)))
    }

    /** A backup whose data section is [data]. */
    private fun backupOf(vararg data: Pair<String, JsonElement>) = backup { this["data"] = JsonObject(mapOf(*data)) }

    private fun berlin(vararg changes: Pair<String, JsonElement>) = JsonObject(City.Berlin.toJson() + mapOf(*changes))

    private fun list(vararg entries: JsonElement) = JsonArray(entries.toList())

    private fun assertInvalid(reason: String, read: ThrowingRunnable) {
        val e = assertThrows(reason, BackupException::class.java, read)
        assertEquals(reason, BackupError.InvalidFormat, e.error)
    }

    @Test
    fun `ignores unknown keys for forward compatibility`() {
        val json = sampleBackup("1.14.0").toJson()
        val data = json.getValue("data").jsonObject
        val settings = data.getValue("settings").jsonObject
        val widget = settings.getValue("widget").jsonObject + ("font" to JsonPrimitive("Pacifico"))
        val changedSettings =
            settings + ("analogClock" to JsonPrimitive(true)) + ("widget" to JsonObject(widget))
        val changed = json + ("futureRootField" to JsonObject(emptyMap())) +
            ("data" to JsonObject(
                data + ("groups" to list(JsonPrimitive("Work"))) + ("settings" to JsonObject(changedSettings)),
            ))
        val backup = AppBackup.fromJsonString(JsonObject(changed).toString())
        assertEquals(4, backup.favorites.size)
        assertEquals(AppBackup.fromJson(json).settings, backup.settings)
        assertEquals(ThemeMode.Dark, backup.settings.themeMode)
        assertEquals(WidgetLayout.Compact, backup.settings.widgetLayout)
    }

    @Test
    fun `fills missing optional fields with defaults`() {
        val backup = backup {}
        assertEquals(listOf(City.Berlin), backup.favorites)
        assertEquals(0, backup.currentCityIndex)
        assertTrue(backup.customCities.isEmpty())
        assertEquals(Settings(), backup.settings)
        assertEquals("", backup.appVersion)
        assertEquals(Instant.EPOCH, backup.exportedAt)
    }

    @Test
    fun `sanitizes out-of-range values and deduplicates favorites`() {
        val backup = backupOf(
            "favorites" to list(berlin("flag" to JsonPrimitive("de.png")), berlin()),
            "currentCityIndex" to JsonPrimitive(99),
            "settings" to buildJsonObject {
                put("themeMode", "unknown")
                put("colorIndex", 999)
                put("wttrServer", "not-a-valid-url")
                putJsonObject("widget") {
                    put("opacity", 5.0)
                    put("layout", "huge")
                }
            },
        )
        assertEquals("de.webp", backup.favorites.single().flag)
        assertEquals(0, backup.currentCityIndex)
        assertEquals(Settings(widgetOpacity = 1.0), backup.settings)
    }

    // Port of "accepts local, LAN and IPv6 wttrServer URLs and rejects invalid ones". By the
    // owner's decision the native app only takes encrypted ones.
    @Test
    fun `takes servers in the network at home and refuses what is no address`() {
        fun server(url: String) = backupOf(
            "favorites" to list(berlin()), "settings" to buildJsonObject { put("wttrServer", url) },
        ).settings.wttrServer
        for (host in listOf("localhost:8002", "wttr:8002", "[::1]:8002", "example.org:65535")) {
            assertEquals("https://$host", server("https://$host"))
            assertEquals(host, Settings.DEFAULT_WTTR_SERVER, server("http://$host"))
        }
        for (url in listOf(
            "https://${"a".repeat(2048)}.org", "https://example.org:0", "https://example.org:65536",
            "https://example.org:99999", "ftp://wttr.in", "https://", "https://a b", "wttr.in",
            "https://user:pass@example.org", "https://wttr.in/",
        )) {
            assertEquals(url, Settings.DEFAULT_WTTR_SERVER, server(url))
        }
    }

    @Test
    fun `an opacity that is no real number gives the default one`() {
        for (opacity in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            val widget = JsonObject(mapOf("opacity" to JsonPrimitive(opacity)))
            val settings = JsonObject(mapOf("widget" to widget))
            assertEquals(Settings(), backupOf("favorites" to list(berlin()), "settings" to settings).settings)
        }
    }

    @Test
    fun `rejects invalid JSON and non-object roots`() {
        for (source in listOf("{broken", "[1, 2, 3]")) {
            val e = assertThrows(BackupException::class.java) { AppBackup.fromJsonString(source) }
            assertEquals(source, BackupError.InvalidJson, e.error)
        }
    }

    @Test
    fun `rejects wrong format or empty favorites`() {
        assertInvalid("format") { backup { this["format"] = JsonPrimitive("other.app") } }
        assertInvalid("empty") { backupOf("favorites" to list()) }
    }

    @Test
    fun `rejects newer unsupported schema versions with version number`() {
        val e = assertThrows(BackupException::class.java) {
            backup { this["schemaVersion"] = JsonPrimitive(AppBackup.SCHEMA_VERSION + 1) }
        }
        assertEquals(BackupError.UnsupportedVersion, e.error)
        assertEquals(AppBackup.SCHEMA_VERSION + 1, e.schemaVersion)
    }

    @Test
    fun `names the file after the date on the device`() {
        val backup = AppBackup("", Instant.parse("2026-03-04T23:30:00Z"), listOf(tokyo), 0, emptyList(), Settings())
        withDeviceZone("UTC") { assertEquals("world-clock-backup-2026-03-04.json", backup.suggestedFileName) }
        withDeviceZone("Asia/Tokyo") { assertEquals("world-clock-backup-2026-03-05.json", backup.suggestedFileName) }
    }

    // The app keeps such cities as well and shows them in UTC, so one of them
    // must not make the export of everything else unreadable.
    @Test
    fun `keeps a city in an unknown time zone`() {
        val backup = backupOf("favorites" to list(berlin(), berlin("timeZone" to JsonPrimitive("Europe/Kyiv"))))
        assertEquals(listOf("Europe/Berlin", "Europe/Kyiv"), backup.favorites.map { it.timeZone })
    }

    @Test
    fun `reads its own export of a custom city without a country or flag`() {
        // As the dialog of version 1.10 and older could save it.
        val city = City("Home", "", "Europe/Berlin", "", "+02:00", "Home", isCustom = true)
        val backup = AppBackup("1.14.0", Instant.EPOCH, listOf(city), 0, listOf(city), Settings())
        val restored = AppBackup.fromJsonString(backup.toJsonString())
        assertEquals(listOf(city), restored.favorites)
        assertEquals(listOf(city), restored.customCities)
    }

    @Test
    fun `rejects a city without a name, time zone or weather place`() {
        for (field in listOf("name", "timeZone", "utc", "weatherZone")) {
            assertInvalid(field) { backupOf("favorites" to list(berlin(field to JsonPrimitive("")))) }
        }
    }

    @Test
    fun `rejects endless names and lists`() {
        val endless = JsonPrimitive("x".repeat(1000))
        for ((field, value) in listOf(
            "name" to endless, "name" to JsonPrimitive(" "), "label" to endless, "label" to JsonPrimitive(7),
        )) {
            assertInvalid("$field $value") { backupOf("favorites" to list(berlin(field to value))) }
        }
        fun cities(count: Int) = JsonArray(List(count) { berlin() })
        assertInvalid("favorites") { backupOf("favorites" to cities(20_000)) }
        assertInvalid("custom cities") { backupOf("favorites" to cities(1), "customCities" to cities(2001)) }
        assertEquals(1, backupOf("favorites" to cities(2000), "customCities" to cities(2000)).favorites.size)
    }

    @Test
    fun `a blank name of the user is none`() {
        val backup = backupOf("favorites" to list(berlin("label" to JsonPrimitive(" "))))
        assertNull(backup.favorites.single().label)
    }

    @Test
    fun `only custom cities become custom cities`() {
        val custom = berlin("isCustom" to JsonPrimitive(true))
        val backup = backupOf("favorites" to list(berlin()), "customCities" to list(berlin(), custom))
        assertEquals(listOf(City.fromJson(custom)), backup.customCities)
    }

    @Test
    fun `opens the same city although doubles before it are dropped`() {
        val names = listOf("A", "A", "B", "C")
        val cities = JsonArray(names.map { berlin("name" to JsonPrimitive(it)) })
        for ((index, name) in names.withIndex()) {
            val backup = backupOf("favorites" to cities, "currentCityIndex" to JsonPrimitive(index))
            assertEquals(3, backup.favorites.size)
            assertEquals(name, backup.favorites[backup.currentCityIndex].name)
        }
    }

    @Test
    fun `rejects flag paths with path traversal or separators`() {
        for (flag in listOf("../secret.webp", "sub/de.webp", "sub\\de.webp")) {
            assertInvalid(flag) { backupOf("favorites" to list(berlin("flag" to JsonPrimitive(flag)))) }
        }
    }

    @Test
    fun `rejects out-of-range or non-finite coordinates`() {
        for ((latitude, longitude) in listOf(
            95.0 to 13.4, -91.0 to 13.4, 52.5 to 185.0, 52.5 to -185.0, Double.NaN to 13.4, 52.5 to Double.NaN,
        )) {
            val city = berlin("latitude" to JsonPrimitive(latitude), "longitude" to JsonPrimitive(longitude))
            assertInvalid("$latitude, $longitude") { backupOf("favorites" to list(city)) }
        }
        val half = berlin("latitude" to JsonPrimitive(52.5), "longitude" to JsonNull)
        assertNull(backupOf("favorites" to list(half)).favorites.single().longitude)
    }

    @Test
    fun `adds favorite custom cities missing from customCities without duplicates`() {
        fun custom(name: String) = City(name, "Germany", "Europe/Berlin", "de.webp", "+01:00", name, isCustom = true)
        val first = custom("My Village")
        val second = custom("Second Village")
        val backup = backupOf(
            "favorites" to list(berlin(), first.toJson(), second.toJson()),
            "customCities" to list(second.toJson()),
        )
        assertEquals(listOf(second, first), backup.customCities)
        assertEquals(listOf(first), backupOf("favorites" to list(first.toJson())).customCities)
    }
}
