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
            listOf(lagos, berlin, tripoli, sofia),
            sorted("2026-07-01T00:00:00Z"),
        )
        assertEquals(
            "and with Lagos in winter",
            listOf(berlin, lagos, sofia, tripoli),
            sorted("2026-12-24T00:00:00Z"),
        )
    }

    @Test
    fun `sorts cities of the same offset or time zone by name`() {
        val bonn = city("Bonn", "Germany", "Europe/Berlin", "+02:00")
        val aachen = city("Aachen", "Germany", "Europe/Berlin", "+02:00")
        for (sort in listOf(CitySort.Utc, CitySort.Continent)) {
            assertEquals(
                "$sort",
                listOf(aachen, berlin, bonn),
                sortCities(listOf(bonn, berlin, aachen), sort, english, summer),
            )
        }
    }

    @Test
    fun `sorts by the name of the city, not by the one the user gave it`() {
        val named = tokyo.withLabel("Aunt")
        for (sort in CitySort.entries) {
            assertEquals("$sort", sorted(sort), sortCities(cities - tokyo + named, sort, english, summer))
        }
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
    fun `finds the UTC offset of the season however it is written`() {
        val kolkata = city("Kolkata", "India", "Asia/Kolkata", "+05:30")
        val lagos = city("Lagos", "Nigeria", "Africa/Lagos", "+01:00")
        val london = city("London", "United Kingdom", "Europe/London", "+01:00")
        val auckland = city("Auckland", "New Zealand", "Pacific/Auckland", "+12:00")
        val all = cities + listOf(kolkata, lagos, london, auckland)
        fun find(query: String, month: Int = 12) =
            filterCities(all, query, english, Instant.parse("2026-%02d-24T00:00:00Z".format(month)))

        for (query in listOf("+1", "UTC+1", "utc +01:00", "GMT+01", "+0100")) {
            assertEquals(query, listOf(berlin, home, lagos), find(query))
        }
        assertEquals(listOf(lagos, london), find("+1", month = 7))
        for (query in listOf("-4", "utc-4", "−4", "UTC-04:00")) {
            assertEquals(query, listOf(caracas), find(query))
        }
        assertEquals(listOf(kolkata), find("+5:30"))
        assertEquals(listOf(stJohns), find("-3:30"))
        assertEquals(listOf(london), find("gmt"))
        assertEquals(listOf(berlin), find("+1 germany"))
        assertEquals(listOf(auckland), find("+13"))
        for (query in listOf("UTC+1, Germany", "Germany, UTC+1", "UTC + 1, Germany")) {
            assertEquals(query, listOf(berlin), find(query))
        }
        assertEquals(listOf(london), find("GMT, London"))
        assertEquals(listOf(caracas), find("UTC - 4"))
        assertEquals(listOf(caracas), find("UTC \u2212 4"))
        for (query in listOf("UTC -", "UTC +", "+0:60", "+1:99", "UTC+0:60", "+0060")) {
            assertEquals(query, emptyList<City>(), find(query))
        }
    }

    @Test
    fun `ignores punctuation and knows common abbreviations`() {
        val washington = city("Washington, D.C.", "United States", "America/New_York", "-04:00")
        val jerusalem = city("Jerusalem", "Israel", "Asia/Jerusalem", "+03:00")
        val petersburg = city("Saint Petersburg", "Russia", "Europe/Moscow", "+03:00")
        val bukavu = city("Bukavu", "DR Congo", "Africa/Lubumbashi", "+02:00")
        val stockholm = city("Stockholm", "Sweden", "Europe/Stockholm", "+02:00")
        val kingston = city("Kingston", "Jamaica", "America/Jamaica", "-05:00")
        val istanbul = city("Istanbul", "Turkey", "Europe/Istanbul", "+03:00")
        val kyiv = city("Kyiv", "Ukraine", "Europe/Kyiv", "+03:00")
        val tashkent = city("Tashkent", "Uzbekistan", "Asia/Tashkent", "+05:00", flag = "uz.webp")
        val sydney = city("Sydney", "Australia", "Australia/Sydney", "+10:00")
        val all = cities + listOf(
            washington, jerusalem, petersburg, bukavu, stockholm, kingston, istanbul, kyiv, tashkent, sydney,
        )
        fun find(query: String, names: PlaceNames = english) = filterCities(all, query, names, summer)

        assertEquals(listOf(washington), find("Washington DC"))
        assertEquals(listOf(washington), find("New-York"))
        assertEquals(listOf(berlin), find("Berlin, Germany"))
        assertEquals(listOf(petersburg), find("st petersburg"))
        assertEquals(listOf(stJohns), find("St. John's"))
        assertEquals(listOf(stJohns), find("st johns"))
        assertEquals(listOf(stJohns, washington, petersburg, stockholm), find("st"))
        assertEquals(listOf(washington), find("USA"))
        assertEquals(listOf(washington), find("(USA)"))
        assertEquals(listOf(stJohns), find("(St.) Johns"))
        assertEquals(listOf(kyiv), find("UK"))
        assertEquals(listOf(kyiv), find("(UK)"))
        assertEquals("Usbekistan as well", listOf(washington, tashkent), find("us", german))
    }

    @Test
    fun `finds a city by the name the user gave it and still by its own`() {
        val named = tokyo.withLabel("Tante Yuki")
        fun find(query: String) = filterCities(cities - tokyo + named, query, english, summer)
        assertEquals(listOf(named), find("yuki"))
        assertEquals(listOf(named), find("tokyo tante"))
        assertEquals("only this one", emptyList<City>(), found("yuki"))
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
