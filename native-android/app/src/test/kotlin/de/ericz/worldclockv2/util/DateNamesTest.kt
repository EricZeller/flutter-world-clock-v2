package de.ericz.worldclockv2.util

import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.LogicReference
import de.ericz.worldclockv2.testing.texts
import de.ericz.worldclockv2.ui.designReference
import java.time.LocalDate
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class DateNamesTest {
    @Test
    fun `days are named like in the Flutter app`() {
        val reference = LogicReference.load("logic_dates")
        for (language in LogicData.languages) {
            val names = DateNames.of(language)
            for ((day, expected) in reference[language].jsonObject) {
                val date = LocalDate.parse(day)
                assertEquals(
                    "$day in $language",
                    expected.texts,
                    listOf(names.weekday(date), names.monthAndDay(date), names.widgetDate(date)),
                )
            }
        }
    }

    @Test
    fun `a German date has its dots`() {
        val christmas = LocalDate.of(2026, 12, 24)
        val german = DateNames.of("de")

        assertEquals("Donnerstag", german.weekday(christmas))
        assertEquals("24. Dez.", german.monthAndDay(christmas))
        assertEquals("Do., 24. Dez.", german.widgetDate(christmas))
        assertEquals("Thu, 24. Dec", DateNames.of("en").widgetDate(christmas))
    }

    @Test
    fun `weekday, month and day are in the order of the language`() {
        val reference = designReference("calmer_design").getValue("dates").jsonObject
        assertEquals(LogicData.languages, reference.keys.toList())
        for ((language, days) in reference) {
            val names = DateNames.of(language)
            val actual = (1..12).map { names.weekdayMonthAndDay(LocalDate.of(2026, it, 1)) }
            assertEquals(language, days.texts, actual)
        }
    }
}
