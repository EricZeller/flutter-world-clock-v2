package de.ericz.worldclockv2.util

import java.time.LocalDate

/**
 * Weekdays and months in a language and the order dates are written in, as the
 * Dart package `intl` has them. Those of Android differ between its versions:
 * `Okt.` is also `Okt`, and `sept` also `sep`.
 */
class DateNames(
    /** From Monday on. */
    private val weekdays: List<String>,
    private val shortWeekdays: List<String>,
    private val shortMonths: List<String>,
    private val monthAndDay: (day: Int, month: String) -> String,
    private val weekdayMonthAndDay: (weekday: String, day: Int, month: String) -> String,
) {
    /** `Thursday`, Dart's `DateFormat.EEEE`. */
    fun weekday(date: LocalDate): String = weekdays[date.dayOfWeek.value - 1]

    /** `Dec 24` in English and `24. Dez.` in German, Dart's `DateFormat.MMMd`. */
    fun monthAndDay(date: LocalDate): String = monthAndDay(date.dayOfMonth, shortMonth(date))

    /** `Thu, Dec 24` in English and `Do., 24. Dez.` in German, Dart's `DateFormat.MMMEd`. */
    fun weekdayMonthAndDay(date: LocalDate): String =
        weekdayMonthAndDay(shortWeekday(date), date.dayOfMonth, shortMonth(date))

    /**
     * `Thu, 24. Dec`, the pattern `EEE, d. MMM` of the home screen widget, which
     * has the same order in every language.
     */
    fun widgetDate(date: LocalDate): String =
        "${shortWeekday(date)}, ${date.dayOfMonth}. ${shortMonth(date)}"

    private fun shortWeekday(date: LocalDate) = shortWeekdays[date.dayOfWeek.value - 1]

    private fun shortMonth(date: LocalDate) = shortMonths[date.monthValue - 1]

    companion object {
        /** The names in the [language] of the app's texts, `R.string.language`. */
        fun of(language: String): DateNames = dateNames.getValue(language)
    }
}
