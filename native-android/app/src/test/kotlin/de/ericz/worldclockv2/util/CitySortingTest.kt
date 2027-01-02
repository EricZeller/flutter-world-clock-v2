package de.ericz.worldclockv2.util

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.LogicData
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class CitySortingTest {
    private val english = LogicData.placeNames("en")
    private val summer = Instant.parse("2026-07-01T00:00:00Z")

    private val tokyo = city("Tokyo", "Japan", "Asia/Tokyo", "+09:00")
    private val berlin = city("Berlin", "Germany", "Europe/Berlin", "+02:00")
    private val caracas = city("Caracas", "Venezuela", "America/Caracas", "-04:00")
    private val stJohns = city("St. John's", "Canada", "America/St_Johns", "-02:30")
    private val home = city("Zuhause", "", "Europe/Berlin", "+02:00", isCustom = true)
    private val cities = listOf(tokyo, berlin, caracas, stJohns, home)

    private fun city(
        name: String,
        country: String,
        timeZone: String,
        utc: String,
        isCustom: Boolean = false,
        flag: String = "",
    ) = City(
        name = name,
        country = country,
        timeZone = timeZone,
        flag = flag,
        utc = utc,
        weatherZone = name,
        isCustom = isCustom,
    )

    private fun sorted(sort: CitySort) = sortCities(cities, sort, english, summer)

    private fun found(query: String) = filterCities(cities, query, english, summer)

    // sortCities

    @Test
    fun `sorts by name with custom cities first`() {
        assertEquals(listOf(home, berlin, caracas, stJohns, tokyo), sorted(CitySort.City))
    }

    @Test
    fun `sorts by country`() {
        assertEquals(listOf(home, stJohns, berlin, tokyo, caracas), sorted(CitySort.Country))
    }

    @Test
    fun `sorts by UTC offset from west to east`() {
        assertEquals(listOf(home, caracas, stJohns, berlin, tokyo), sorted(CitySort.Utc))
    }

    @Test
    fun `sorts by the UTC offset of the season`() {
        val lagos = city("Lagos", "Nigeria", "Africa/Lagos", "+01:00")
        val sofia = city("Sofia", "Bulgaria", "Europe/Sofia", "+03:00")
        val tripoli = city("Tripoli", "Libya", "Africa/Tripoli", "+02:00")
        fun sorted(now: String) =
            sortCities(listOf(tripoli, sofia, berlin, lagos), CitySort.Utc, english, Instant.parse(now))

        assertEquals(
            "Berlin is level with Tripoli in summer",
            listOf(lagos, tripoli, berlin, sofia),
            sorted("2026-07-01T00:00:00Z"),
        )
        assertEquals(
            "and with Lagos in winter",
            listOf(berlin, lagos, tripoli, sofia),
            sorted("2026-12-24T00:00:00Z"),
        )
    }

    @Test
    fun `sorts by time zone region`() {
        assertEquals(listOf(home, caracas, stJohns, tokyo, berlin), sorted(CitySort.Continent))
    }

    @Test
    fun `does not modify the input list`() {
        val input = mutableListOf(tokyo, berlin)
        sortCities(input, CitySort.City, english, summer)
        assertEquals(listOf(tokyo, berlin), input)
    }

    // filterCities

    @Test
    fun `matches name, country, time zone and UTC case-insensitively`() {
        assertEquals(listOf(tokyo), found("tok"))
        assertEquals(listOf(berlin), found("GERMANY"))
        assertEquals(listOf(caracas, stJohns), found("america/"))
        assertEquals(listOf(caracas), found("-04:00"))
    }

    @Test
    fun `returns everything for an empty query`() {
        assertEquals(cities, found("  "))
    }

    // in German

    private val german = LogicData.placeNames("de")
    private val vienna = city("Vienna", "Austria", "Europe/Vienna", "+02:00", flag = "at.webp")
    private val warsaw = city("Warsaw", "Poland", "Europe/Warsaw", "+02:00", flag = "pl.webp")
    private val munich = city("Munich", "Germany", "Europe/Berlin", "+02:00", flag = "de.webp")
    private val berlinWithFlag = city("Berlin", "Germany", "Europe/Berlin", "+02:00", flag = "de.webp")
    private val beijing = city("Beijing", "China", "Asia/Shanghai", "+08:00", flag = "cn.webp")
    private val saoTome =
        city("São Tomé", "Sao Tome and Principe", "Africa/Sao_Tome", "+00:00", flag = "st.webp")
    private val withFlags = listOf(vienna, warsaw, munich, berlinWithFlag, beijing, saoTome)

    private fun foundIn(names: PlaceNames, query: String) = filterCities(withFlags, query, names, summer)

    @Test
    fun `cities are found by their German and English names`() {
        assertEquals(listOf(munich, berlinWithFlag), foundIn(german, "deutschland"))
        assertEquals(listOf(munich, berlinWithFlag), foundIn(german, "germany"))
        assertEquals(listOf(munich), foundIn(german, "München"))
        assertEquals(listOf(munich), foundIn(german, "muenchen"))
        assertEquals(listOf(beijing), foundIn(german, "Peking"))
        assertEquals(listOf(warsaw), foundIn(german, "warschau"))
        assertEquals(listOf(vienna), foundIn(german, "österreich"))
        assertEquals(listOf(vienna), foundIn(german, "oesterreich"))
    }

    @Test
    fun `diacritics do not matter`() {
        assertEquals(listOf(saoTome), foundIn(german, "sao tome"))
        assertEquals(listOf(saoTome), foundIn(german, "SÃO TOMÉ"))
        assertEquals(listOf(saoTome), foundIn(english, "sao tome"))
    }

    @Test
    fun `English finds no German names`() {
        assertEquals(emptyList<City>(), foundIn(english, "deutschland"))
        assertEquals(emptyList<City>(), foundIn(english, "peking"))
    }

    @Test
    fun `sorting by country uses the German names`() {
        fun sortedIn(names: PlaceNames) =
            sortCities(withFlags, CitySort.Country, names, summer).map { it.name }

        assertEquals(
            listOf(
                "Beijing", // China
                "Berlin", // Deutschland, by city within the country
                "Munich",
                "Vienna", // Österreich, sorted as O
                "Warsaw", // Polen
                "São Tomé", // São Tomé und Príncipe
            ),
            sortedIn(german),
        )
        assertEquals(
            listOf(
                "Vienna", // Austria
                "Beijing", // China
                "Berlin", // Germany
                "Munich",
                "Warsaw", // Poland
                "São Tomé", // Sao Tome and Principe
            ),
            sortedIn(english),
        )
    }
}
