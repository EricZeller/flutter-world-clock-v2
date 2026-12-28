package de.ericz.worldclockv2.ui.cities

import de.ericz.worldclockv2.model.City

/** One row of the list of cities. */
sealed interface CityRow {
    /** Tells the row from all others, however many come and go around it. */
    val key: String

    class Suggestion(val city: City) : CityRow {
        override val key get() = "suggestion"
    }

    data object FavoritesHeading : CityRow {
        override val key get() = "favorites"
    }

    class Favorite(val city: City, val index: Int) : CityRow {
        override val key get() = "favorite ${city.identity}"
    }

    data object CitiesHeading : CityRow {
        override val key get() = "cities"
    }

    /** Nothing keeps the user from adding the same custom city twice, so equal ones are counted by [copy]. */
    class Listed(val city: City, private val copy: Int) : CityRow {
        override val key get() = "city $copy ${city.identity}"
    }

    /** Room to scroll the last cities out from under the buttons. */
    data object End : CityRow {
        override val key get() = "end"
    }
}

/** With the lengths, as a name or country of a backup can contain the separator. */
private val City.identity get() = "${name.length} ${country.length} $name|$country|$timeZone|$isCustom"

/** The rows of a search, which finds only [cities]. */
fun cityRows(cities: List<City>): List<CityRow> = buildList(cities.size + 1) { addListed(cities) }

/** The rows from top to bottom: all [cities] are below the [favorites], which are among them as well. */
fun cityRows(cities: List<City>, favorites: List<City>, suggestion: City?): List<CityRow> =
    buildList(cities.size + favorites.size + 4) {
        if (suggestion != null) add(CityRow.Suggestion(suggestion))
        add(CityRow.FavoritesHeading)
        favorites.mapIndexedTo(this) { index, city -> CityRow.Favorite(city, index) }
        add(CityRow.CitiesHeading)
        addListed(cities)
    }

private fun MutableList<CityRow>.addListed(cities: List<City>) {
    val copies = HashMap<City, Int>()
    cities.mapTo(this) { city ->
        CityRow.Listed(city, copy = if (city.isCustom) copies.merge(city, 1, Int::plus) ?: 1 else 1)
    }
    add(CityRow.End)
}
