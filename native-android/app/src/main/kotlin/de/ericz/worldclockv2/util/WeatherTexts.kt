package de.ericz.worldclockv2.util

import android.content.res.Resources
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.WeatherFailure
import de.ericz.worldclockv2.model.MoonPhase
import de.ericz.worldclockv2.model.UvRisk

/** UV index with its WHO risk level, e.g. `UV 6 · high`. */
fun uvIndexText(resources: Resources, uvIndex: Int): String {
    val risk = when (UvRisk.of(uvIndex)) {
        UvRisk.Low -> R.string.uv_risk_low
        UvRisk.Moderate -> R.string.uv_risk_moderate
        UvRisk.High -> R.string.uv_risk_high
        UvRisk.VeryHigh -> R.string.uv_risk_very_high
        UvRisk.Extreme -> R.string.uv_risk_extreme
    }
    return resources.getString(R.string.uv_index_value, "$uvIndex", resources.getString(risk))
}

/** Moon phase with its illumination, e.g. `Full moon · 98%`. */
fun moonPhaseText(resources: Resources, phase: MoonPhase, illumination: Int? = null): String {
    val name = resources.getString(
        when (phase) {
            MoonPhase.NewMoon -> R.string.moon_new
            MoonPhase.WaxingCrescent -> R.string.moon_waxing_crescent
            MoonPhase.FirstQuarter -> R.string.moon_first_quarter
            MoonPhase.WaxingGibbous -> R.string.moon_waxing_gibbous
            MoonPhase.FullMoon -> R.string.moon_full
            MoonPhase.WaningGibbous -> R.string.moon_waning_gibbous
            MoonPhase.LastQuarter -> R.string.moon_last_quarter
            MoonPhase.WaningCrescent -> R.string.moon_waning_crescent
        },
    )
    return if (illumination == null) name else "$name · $illumination%"
}

/** Text shown instead of the weather while there is no report. */
fun weatherStatusText(resources: Resources, failure: WeatherFailure?, isLoading: Boolean): String =
    resources.getString(
        when {
            isLoading -> R.string.weather_loading
            failure == WeatherFailure.Server -> R.string.api_error
            else -> R.string.connection_error
        },
    )
