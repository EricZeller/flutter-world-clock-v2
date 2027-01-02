package de.ericz.worldclockv2.model

import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.ThemeMode
import de.ericz.worldclockv2.data.WidgetLayout
import de.ericz.worldclockv2.data.isServerAddress
import de.ericz.worldclockv2.data.seedColors
import de.ericz.worldclockv2.util.DartDateTime
import de.ericz.worldclockv2.util.StrictJson
import de.ericz.worldclockv2.util.boolean
import de.ericz.worldclockv2.util.double
import de.ericz.worldclockv2.util.int
import de.ericz.worldclockv2.util.isAbsent
import de.ericz.worldclockv2.util.jsonNumber
import de.ericz.worldclockv2.util.string
import de.ericz.worldclockv2.util.toDartJson
import de.ericz.worldclockv2.util.toUtcIsoString
import java.time.Instant
import java.time.ZoneId
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Failure reasons when parsing or validating a backup file. */
enum class BackupError { InvalidJson, InvalidFormat, UnsupportedVersion }

class BackupException(
    val error: BackupError,
    details: String? = null,
    /** The version of the file if it is not supported. */
    val schemaVersion: Long? = null,
    cause: Throwable? = null,
) : Exception("$error, schema version $schemaVersion: $details", cause)

/**
 * Versioned, extensible backup envelope for World Clock v2, read and written
 * by the Flutter app as well.
 *
 * Format rules:
 * - `format` identifies the file as a World Clock v2 backup.
 * - `schemaVersion` is a monotonically increasing integer for breaking
 *   structural changes. Additive optional fields do not bump it; older
 *   versions ignore unknown keys and newer versions default missing ones.
 * - `exportedAt` is an RFC 3339 / ISO 8601 UTC timestamp.
 * - `data` holds modular domain sections (`favorites`, `customCities`,
 *   `settings`, and any future sections).
 */
class AppBackup(
    val appVersion: String,
    val exportedAt: Instant,
    val favorites: List<City>,
    val currentCityIndex: Int,
    val customCities: List<City>,
    val settings: Settings,
) {
    /** Suggested cross-platform file name (no colons or special characters). */
    val suggestedFileName: String
        get() = "world-clock-backup-${exportedAt.atZone(ZoneId.systemDefault()).toLocalDate()}.json"

    fun toJson(): JsonObject = buildJsonObject {
        put("format", FORMAT_ID)
        put("schemaVersion", SCHEMA_VERSION)
        put("appVersion", appVersion)
        put("exportedAt", exportedAt.toUtcIsoString())
        putJsonObject("data") {
            put("favorites", JsonArray(favorites.map(City::toJson)))
            put("currentCityIndex", currentCityIndex)
            put("customCities", JsonArray(customCities.map(City::toJson)))
            put("settings", settings.toBackupJson())
        }
    }

    fun toJsonString(): String = toJson().toDartJson(pretty = true) + "\n"

    companion object {
        const val FORMAT_ID = "de.ericz.worldclockv2.backup"
        const val SCHEMA_VERSION = 1L

        /** Throws a [BackupException] if [source] is no backup this version can read. */
        fun fromJsonString(source: String): AppBackup {
            val json = try {
                StrictJson.parseToJsonElement(source)
            } catch (e: IllegalArgumentException) {
                throw BackupException(BackupError.InvalidJson, e.message, cause = e)
            }
            if (json !is JsonObject) {
                throw BackupException(BackupError.InvalidJson, "Root JSON value must be an object.")
            }
            return fromJson(json)
        }

        fun fromJson(json: JsonObject): AppBackup {
            if (json["format"].string != FORMAT_ID) invalid("Missing or unknown backup format identifier.")
            val version = json["schemaVersion"].int
            if (version == null || version < 1) invalid("Missing or invalid schemaVersion.")
            if (version > SCHEMA_VERSION) {
                throw BackupException(BackupError.UnsupportedVersion, schemaVersion = version)
            }

            val data = json["data"] as? JsonObject ?: invalid("Missing data section.")
            if (data["favorites"].isAbsent) invalid("Missing city list.")
            val listed = parseCities(data["favorites"])
            if (listed.isEmpty()) invalid("Favorites list must not be empty.")
            val favorites = listed.distinct()
            // The favorites can hold custom cities that are missing in the list.
            val customCities = parseCities(data["customCities"]) + favorites
            val settings = data["settings"]
            if (!settings.isAbsent && settings !is JsonObject) invalid("Settings section must be an object.")

            return AppBackup(
                appVersion = json["appVersion"].string ?: "",
                exportedAt = parseTime(json["exportedAt"].string) ?: Instant.EPOCH,
                favorites = favorites,
                currentCityIndex = data["currentCityIndex"].int
                    ?.let { listed[it.coerceIn(0L, listed.lastIndex.toLong()).toInt()] }
                    ?.let(favorites::indexOf) ?: 0,
                customCities = customCities.filter { it.isCustom }.distinct(),
                settings = parseSettings(settings as? JsonObject ?: JsonObject(emptyMap())),
            )
        }

        private fun invalid(details: String): Nothing = throw BackupException(BackupError.InvalidFormat, details)

        private fun parseTime(text: String?): Instant? = try {
            text?.let { DartDateTime.parse(it).toInstant() }
        } catch (_: IllegalArgumentException) {
            null
        }

        /** The cities of a list; none if it is missing. */
        private fun parseCities(json: JsonElement?): List<City> {
            if (json.isAbsent) return emptyList()
            val cities = json as? JsonArray ?: invalid("City list must be an array.")
            if (cities.size > MAX_CITIES) invalid("City list is too long.")
            return cities.map { parseCity(it as? JsonObject ?: invalid("City entry must be an object.")) }
        }

        /** More than twice as many as the app has. */
        private const val MAX_CITIES = 2000

        /** Longer texts are no names, and could not be handed to a widget. */
        private const val MAX_TEXT_LENGTH = 300

        private fun parseCity(json: JsonObject): City {
            // Custom cities could be saved without a country or flag up to 1.10.
            for ((field, mustHaveText) in requiredTexts) {
                val value = json[field].string
                if (value == null || mustHaveText && value.isBlank() || value.length > MAX_TEXT_LENGTH) {
                    invalid("City has no valid string field \"$field\".")
                }
            }
            val label = json["label"].string
            if (!json["label"].isAbsent && (label == null || label.length > MAX_TEXT_LENGTH)) {
                invalid("Invalid name of the user.")
            }
            val flag = json["flag"].string!!
            if ('/' in flag || '\\' in flag || ".." in flag) invalid("Invalid flag path.")
            val city = try {
                City.fromJson(json)
            } catch (e: InvalidCityException) {
                throw BackupException(BackupError.InvalidFormat, "Invalid city entry", cause = e)
            }
            if (city.latitude != null && city.latitude !in -90.0..90.0 ||
                city.longitude != null && city.longitude !in -180.0..180.0
            ) {
                invalid("Invalid coordinates.")
            }
            return city
        }

        private val requiredTexts = mapOf(
            "name" to true,
            "country" to false,
            "timeZone" to true,
            "flag" to false,
            "utc" to true,
            "weatherZone" to true,
        )

        /**
         * Missing fields fall back to their app defaults so backups from older
         * versions import cleanly; unknown fields are ignored so backups from
         * newer minor versions remain readable.
         */
        private fun parseSettings(json: JsonObject): Settings {
            val default = Settings()
            fun flag(key: String, default: Boolean) = json[key].boolean ?: default
            val widget = json["widget"] as? JsonObject ?: JsonObject(emptyMap())
            val themeMode = json["themeMode"].string?.lowercase()
            return Settings(
                themeMode = ThemeMode.entries.firstOrNull { it.backupName == themeMode } ?: default.themeMode,
                use24Hour = flag("use24hr", default.use24Hour),
                showSeconds = flag("showSeconds", default.showSeconds),
                showSecondsLocal = flag("showSecondsLocal", default.showSecondsLocal),
                showMoreInfo = flag("showMoreInfo", default.showMoreInfo),
                showSunTimes = flag("showSunTimes", default.showSunTimes),
                showMoonPhase = flag("showMoonPhase", default.showMoonPhase),
                showTimeDiff = flag("showTimeDiff", default.showTimeDiff),
                showCalendarWeek = flag("showCalendarWeek", default.showCalendarWeek),
                showUtcOffset = flag("showUtcOffset", default.showUtcOffset),
                showIanaZone = flag("showIanaZone", default.showIanaZone),
                showDayOfYear = flag("showDayOfYear", default.showDayOfYear),
                showCoordinates = flag("showCoordinates", default.showCoordinates),
                useFahrenheit = flag("useFahrenheit", default.useFahrenheit),
                useCustomColor = flag("useCustomColor", default.useCustomColor),
                colorIndex = json["colorIndex"].int?.takeIf { it in seedColors.indices }?.toInt()
                    ?: default.colorIndex,
                // One with http:// is not asked, but stays as in the settings: wttr.in must not get the cities unasked.
                wttrServer = json["wttrServer"].string?.takeIf { isServerAddress(it, allowCleartext = true) }
                    ?: default.wttrServer,
                widgetOpacity = Settings.widgetOpacityOf(widget["opacity"].double),
                widgetLayout = WidgetLayout.of(widget["layout"].string),
                homeOverview = flag("homeOverview", default.homeOverview),
            )
        }

        private fun Settings.toBackupJson(): JsonObject = buildJsonObject {
            put("themeMode", themeMode.backupName)
            put("useCustomColor", useCustomColor)
            put("colorIndex", colorIndex)
            put("use24hr", use24Hour)
            put("showSeconds", showSeconds)
            put("showSecondsLocal", showSecondsLocal)
            put("showMoreInfo", showMoreInfo)
            put("showSunTimes", showSunTimes)
            put("showMoonPhase", showMoonPhase)
            put("showTimeDiff", showTimeDiff)
            put("showCalendarWeek", showCalendarWeek)
            put("showUtcOffset", showUtcOffset)
            put("showIanaZone", showIanaZone)
            put("showDayOfYear", showDayOfYear)
            put("showCoordinates", showCoordinates)
            put("useFahrenheit", useFahrenheit)
            put("homeOverview", homeOverview)
            put("wttrServer", wttrServer)
            putJsonObject("widget") {
                put("opacity", jsonNumber(widgetOpacity))
                put("layout", widgetLayout.storedName)
            }
        }
    }
}
