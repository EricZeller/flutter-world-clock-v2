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
        override val key get() = "favorite ${city.rowId}"
    }

    data object CitiesHeading : CityRow {
        override val key get() = "cities"
    }

    class Listed(val city: City) : CityRow {
        override val key get() = "city ${city.rowId}"
    }

    /** Room to scroll the last cities out from under what is at the bottom of the screen. */
    data object End : CityRow {
        override val key get() = "end"
    }
}

/** With the lengths, as a name or country of a backup can contain the separator. */
private val City.rowId get() = "${name.length} ${country.length} $id"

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
    cities.mapTo(this) { CityRow.Listed(it) }
    add(CityRow.End)
}
