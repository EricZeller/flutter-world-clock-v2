package de.ericz.worldclockv2.data

enum class ThemeMode(
    /** Stored in the preferences. */
    val storedName: String,
    /** Written to backups. */
    val backupName: String,
) {
    System("System", "system"),
    Light("Light", "light"),
    Dark("Dark", "dark"),
}

enum class WidgetLayout(val storedName: String) {
    Detailed("detailed"),
    Compact("compact"),
    ;

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.storedName == name } ?: Detailed
    }
}

/** The settings of the app with their defaults. */
data class Settings(
    val themeMode: ThemeMode = ThemeMode.System,
    val use24Hour: Boolean = true,
    val showSeconds: Boolean = true,
    val showSecondsLocal: Boolean = false,
    val showMoreInfo: Boolean = true,
    val showSunTimes: Boolean = true,
    val showMoonPhase: Boolean = true,
    val showTimeDiff: Boolean = true,
    val showCalendarWeek: Boolean = true,
    val showUtcOffset: Boolean = false,
    val showIanaZone: Boolean = false,
    val showDayOfYear: Boolean = false,
    val showCoordinates: Boolean = false,
    val useFahrenheit: Boolean = false,
    val useCustomColor: Boolean = false,
    /** Seed of the custom theme as ARGB. */
    val customColor: Int = seedColors[DEFAULT_COLOR_INDEX],
    val colorIndex: Int = DEFAULT_COLOR_INDEX,
    val wttrServer: String = DEFAULT_WTTR_SERVER,
    val widgetOpacity: Double = DEFAULT_WIDGET_OPACITY,
    val widgetLayout: WidgetLayout = WidgetLayout.Detailed,
    /** Whether the home screen lists all cities instead of one per page. */
    val homeOverview: Boolean = false,
) {
    companion object {
        const val DEFAULT_WTTR_SERVER = "https://wttr.in"
        const val DEFAULT_COLOR_INDEX = 4
        const val DEFAULT_WIDGET_OPACITY = 0.8

        /** Below this the widgets could not be seen. */
        const val MIN_WIDGET_OPACITY = 0.1

        /** The opacity for a stored or imported [value], which can be any number. */
        fun widgetOpacityOf(value: Double?): Double =
            value?.takeIf { it.isFinite() }?.coerceIn(MIN_WIDGET_OPACITY, 1.0) ?: DEFAULT_WIDGET_OPACITY
    }
}

/** Seed colors the user can choose from for the custom theme (Material's 500 shades). */
val seedColors: List<Int> = listOf(
    0xFFF44336, // red
    0xFFE91E63, // pink
    0xFF9C27B0, // purple
    0xFF673AB7, // deep purple
    0xFF3F51B5, // indigo
    0xFF2196F3, // blue
    0xFF03A9F4, // light blue
    0xFF00BCD4, // cyan
    0xFF009688, // teal
    0xFF4CAF50, // green
    0xFF8BC34A, // light green
    0xFFCDDC39, // lime
    0xFFFFEB3B, // yellow
    0xFFFFC107, // amber
    0xFFFF9800, // orange
    0xFFFF5722, // deep orange
    0xFF795548, // brown
    0xFF9E9E9E, // grey
    0xFF607D8B, // blue grey
).map { it.toInt() }
