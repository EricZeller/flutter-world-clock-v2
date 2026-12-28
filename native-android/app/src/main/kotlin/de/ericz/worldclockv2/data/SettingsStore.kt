package de.ericz.worldclockv2.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Keys in [FlutterPreferences]. They stay as they are, so an update keeps the settings. */
object PrefKeys {
    const val THEME_MODE = "themeMode"
    const val USE_24_HOUR = "use24hr"
    const val SHOW_SECONDS = "showSeconds"
    const val SHOW_SECONDS_LOCAL = "showSecondsLocal"
    const val SHOW_MORE_INFO = "spMoreInfo"
    const val SHOW_SUN_TIMES = "showSunTimes"
    const val SHOW_MOON_PHASE = "showMoonPhase"
    const val SHOW_TIME_DIFF = "showTimeDiff"
    const val SHOW_CALENDAR_WEEK = "showCalendarWeek"
    const val SHOW_UTC_OFFSET = "showUtcOffset"
    const val SHOW_IANA_ZONE = "showIanaZone"
    const val SHOW_DAY_OF_YEAR = "showDayOfYear"
    const val SHOW_COORDINATES = "showCoordinates"
    const val USE_FAHRENHEIT = "useFahrenheit"
    const val USE_CUSTOM_COLOR = "useCustomColor"
    const val CUSTOM_COLOR = "customColor"
    const val COLOR_INDEX = "colorIndex"
    const val WTTR_SERVER = "wttrServer"
    const val WIDGET_OPACITY = "widgetOpacity"
    const val WIDGET_LAYOUT = "widgetLayout"
    const val HOME_OVERVIEW = "homeOverview"
}

/**
 * The settings, kept in [FlutterPreferences]. Changes show at once in
 * [settings] and are written one after another on [io].
 */
class SettingsStore(
    private val prefs: FlutterPreferences,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
) {
    private val state = MutableStateFlow(read())
    val settings: StateFlow<Settings> = state.asStateFlow()

    private fun read(): Settings {
        val default = Settings()
        fun flag(key: String, default: Boolean) = prefs.getBoolean(key) ?: default
        return Settings(
            themeMode = prefs.getString(PrefKeys.THEME_MODE).let { stored ->
                ThemeMode.entries.firstOrNull { it.storedName == stored } ?: default.themeMode
            },
            use24Hour = flag(PrefKeys.USE_24_HOUR, default.use24Hour),
            showSeconds = flag(PrefKeys.SHOW_SECONDS, default.showSeconds),
            showSecondsLocal = flag(PrefKeys.SHOW_SECONDS_LOCAL, default.showSecondsLocal),
            showMoreInfo = flag(PrefKeys.SHOW_MORE_INFO, default.showMoreInfo),
            showSunTimes = flag(PrefKeys.SHOW_SUN_TIMES, default.showSunTimes),
            showMoonPhase = flag(PrefKeys.SHOW_MOON_PHASE, default.showMoonPhase),
            showTimeDiff = flag(PrefKeys.SHOW_TIME_DIFF, default.showTimeDiff),
            showCalendarWeek = flag(PrefKeys.SHOW_CALENDAR_WEEK, default.showCalendarWeek),
            showUtcOffset = flag(PrefKeys.SHOW_UTC_OFFSET, default.showUtcOffset),
            showIanaZone = flag(PrefKeys.SHOW_IANA_ZONE, default.showIanaZone),
            showDayOfYear = flag(PrefKeys.SHOW_DAY_OF_YEAR, default.showDayOfYear),
            showCoordinates = flag(PrefKeys.SHOW_COORDINATES, default.showCoordinates),
            useFahrenheit = flag(PrefKeys.USE_FAHRENHEIT, default.useFahrenheit),
            useCustomColor = flag(PrefKeys.USE_CUSTOM_COLOR, default.useCustomColor),
            customColor = prefs.getInt(PrefKeys.CUSTOM_COLOR)?.toInt() ?: default.customColor,
            colorIndex = prefs.getInt(PrefKeys.COLOR_INDEX)
                ?.takeIf { it in seedColors.indices }?.toInt() ?: default.colorIndex,
            // One without encryption stays, although it is not asked any more: the
            // default server would get to know the cities instead, unasked.
            wttrServer = prefs.getString(PrefKeys.WTTR_SERVER)
                ?.takeIf { isServerAddress(it, allowCleartext = true) } ?: default.wttrServer,
            widgetOpacity = Settings.widgetOpacityOf(prefs.getDouble(PrefKeys.WIDGET_OPACITY)),
            widgetLayout = WidgetLayout.of(prefs.getString(PrefKeys.WIDGET_LAYOUT)),
            homeOverview = flag(PrefKeys.HOME_OVERVIEW, default.homeOverview),
        )
    }

    fun setThemeMode(value: ThemeMode) = change({ copy(themeMode = value) }) {
        setString(PrefKeys.THEME_MODE, value.storedName)
    }

    fun setUse24Hour(value: Boolean) = setFlag(PrefKeys.USE_24_HOUR, value) { copy(use24Hour = value) }

    fun setShowSeconds(value: Boolean) = setFlag(PrefKeys.SHOW_SECONDS, value) { copy(showSeconds = value) }

    fun setShowSecondsLocal(value: Boolean) =
        setFlag(PrefKeys.SHOW_SECONDS_LOCAL, value) { copy(showSecondsLocal = value) }

    fun setShowMoreInfo(value: Boolean) = setFlag(PrefKeys.SHOW_MORE_INFO, value) { copy(showMoreInfo = value) }

    fun setShowSunTimes(value: Boolean) = setFlag(PrefKeys.SHOW_SUN_TIMES, value) { copy(showSunTimes = value) }

    fun setShowMoonPhase(value: Boolean) = setFlag(PrefKeys.SHOW_MOON_PHASE, value) { copy(showMoonPhase = value) }

    fun setShowTimeDiff(value: Boolean) = setFlag(PrefKeys.SHOW_TIME_DIFF, value) { copy(showTimeDiff = value) }

    fun setShowCalendarWeek(value: Boolean) =
        setFlag(PrefKeys.SHOW_CALENDAR_WEEK, value) { copy(showCalendarWeek = value) }

    fun setShowUtcOffset(value: Boolean) = setFlag(PrefKeys.SHOW_UTC_OFFSET, value) { copy(showUtcOffset = value) }

    fun setShowIanaZone(value: Boolean) = setFlag(PrefKeys.SHOW_IANA_ZONE, value) { copy(showIanaZone = value) }

    fun setShowDayOfYear(value: Boolean) = setFlag(PrefKeys.SHOW_DAY_OF_YEAR, value) { copy(showDayOfYear = value) }

    fun setShowCoordinates(value: Boolean) =
        setFlag(PrefKeys.SHOW_COORDINATES, value) { copy(showCoordinates = value) }

    fun setUseFahrenheit(value: Boolean) = setFlag(PrefKeys.USE_FAHRENHEIT, value) { copy(useFahrenheit = value) }

    fun setUseCustomColor(value: Boolean) = setFlag(PrefKeys.USE_CUSTOM_COLOR, value) { copy(useCustomColor = value) }

    fun setHomeOverview(value: Boolean) = setFlag(PrefKeys.HOME_OVERVIEW, value) { copy(homeOverview = value) }

    /** Selects one of [seedColors] for the custom theme. */
    fun setColorIndex(index: Int) =
        change({ copy(colorIndex = index, customColor = seedColors[index]) }) {
            setInt(PrefKeys.COLOR_INDEX, index.toLong())
            setInt(PrefKeys.CUSTOM_COLOR, seedColors[index].toUnsignedLong())
        }

    fun setWttrServer(value: String) = change({ copy(wttrServer = value) }) {
        setString(PrefKeys.WTTR_SERVER, value)
    }

    private var opacityWrite: Job? = null

    /** A slider sets it many times a second; only what is still valid when its turn comes is stored. */
    fun setWidgetOpacity(value: Double): Job {
        opacityWrite?.cancel()
        val write = change({ copy(widgetOpacity = value) }) { setDouble(PrefKeys.WIDGET_OPACITY, value) }
        opacityWrite = write
        return write
    }

    fun setWidgetLayout(value: WidgetLayout) = change({ copy(widgetLayout = value) }) {
        setString(PrefKeys.WIDGET_LAYOUT, value.storedName)
    }

    /**
     * Stores all settings of a restored backup and only then shows them. If
     * they could not be stored everything stays as it was, and the result is
     * `false`.
     */
    suspend fun replaceAll(settings: Settings): Boolean {
        val previous = state.value
        val restored = settings.copy(customColor = seedColors[settings.colorIndex])
        return withContext(io) {
            val isStored = prefs.setAll(restored.toPreferences())
            // Android keeps in memory what it could not store and would store it
            // along with the next change.
            if (!isStored) prefs.setAll(previous.toPreferences())
            isStored
        }.also { isStored -> if (isStored) state.value = restored }
    }

    private fun Settings.toPreferences(): Map<String, Any> = mapOf(
        PrefKeys.THEME_MODE to themeMode.storedName,
        PrefKeys.USE_CUSTOM_COLOR to useCustomColor,
        PrefKeys.COLOR_INDEX to colorIndex.toLong(),
        PrefKeys.CUSTOM_COLOR to customColor.toUnsignedLong(),
        PrefKeys.USE_24_HOUR to use24Hour,
        PrefKeys.SHOW_SECONDS to showSeconds,
        PrefKeys.SHOW_SECONDS_LOCAL to showSecondsLocal,
        PrefKeys.SHOW_MORE_INFO to showMoreInfo,
        PrefKeys.SHOW_SUN_TIMES to showSunTimes,
        PrefKeys.SHOW_MOON_PHASE to showMoonPhase,
        PrefKeys.SHOW_TIME_DIFF to showTimeDiff,
        PrefKeys.SHOW_CALENDAR_WEEK to showCalendarWeek,
        PrefKeys.SHOW_UTC_OFFSET to showUtcOffset,
        PrefKeys.SHOW_IANA_ZONE to showIanaZone,
        PrefKeys.SHOW_DAY_OF_YEAR to showDayOfYear,
        PrefKeys.SHOW_COORDINATES to showCoordinates,
        PrefKeys.USE_FAHRENHEIT to useFahrenheit,
        PrefKeys.HOME_OVERVIEW to homeOverview,
        PrefKeys.WTTR_SERVER to wttrServer,
        PrefKeys.WIDGET_OPACITY to widgetOpacity,
        PrefKeys.WIDGET_LAYOUT to widgetLayout.storedName,
    )

    private fun setFlag(key: String, value: Boolean, update: Settings.() -> Settings): Job =
        change(update) { setBoolean(key, value) }

    private fun change(update: Settings.() -> Settings, write: FlutterPreferences.() -> Unit): Job {
        state.value = state.value.update()
        return scope.launch(io) { prefs.write() }
    }

    /** Dart keeps the color as a positive number. */
    private fun Int.toUnsignedLong(): Long = toLong() and 0xffffffffL
}
