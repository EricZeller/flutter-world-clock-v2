package de.ericz.worldclockv2.util

/**
 * Maps WorldWeatherOnline condition codes (as returned by wttr.in) to the same
 * emoji wttr.in uses for its `%c` format. At [night] no symbol shows the sun:
 * a clear sky shows the moon instead.
 */
fun weatherSymbol(code: Int, night: Boolean = false): String {
    val symbol = daySymbol(code)
    return if (night) nightSymbols[symbol] ?: symbol else symbol
}

private val nightSymbols = mapOf("☀️" to "🌙", "⛅️" to "☁️", "🌦" to "🌧")

private fun daySymbol(code: Int): String = when (code) {
    // Sunny
    113 -> "☀️"
    // Partly cloudy
    116 -> "⛅️"
    // Cloudy and very cloudy
    119, 122 -> "☁️"
    // Fog, and haze, dust, sand, smoke and smog, for which wttr.in has no emoji
    125, 128, 131, 134, 137, 140, 143, 146, 149, 152, 155, 158, 161, 248, 260 -> "🌫"
    // Light showers and light rain
    176, 263, 266, 293, 296, 353 -> "🌦"
    // Heavy showers and heavy rain
    299, 302, 305, 308, 356, 359 -> "🌧"
    // Light sleet, also in showers
    179, 182, 185, 281, 284, 311, 314, 317, 350, 362, 365, 374, 377 -> "🌧"
    // Light snow, also in showers
    227, 320, 323, 326, 368 -> "🌨"
    // Heavy snow, also in showers
    230, 329, 332, 335, 338, 371, 395 -> "❄️"
    // Thunder with showers of rain or snow
    200, 386, 392 -> "⛈"
    // Thunder with heavy rain
    389 -> "🌩"
    else -> "✨"
}
