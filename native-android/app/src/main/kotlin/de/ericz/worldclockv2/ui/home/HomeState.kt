package de.ericz.worldclockv2.ui.home

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.SettingsStore
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.widget.HomeWidgetService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** The favorites on the home screen and which of them is shown. */
class HomeState(
    private val cities: CityRepository,
    private val settings: SettingsStore,
    private val homeWidgets: HomeWidgetService,
    /** What a tapped home screen widget opens, until it is taken from here. */
    private val taps: MutableStateFlow<Uri?>,
    /** Outlives the page, so the shown city is stored in any case. */
    private val scope: CoroutineScope,
) {
    /** `null` until they are known. Compared by instance, as cities are equal whatever the user calls them. */
    var favorites by mutableStateOf<List<City>?>(null, referentialEqualityPolicy())
        private set
    var index by mutableIntStateOf(0)
        private set

    /** Incremented to show the pages anew at [index]. */
    var pagerRevision by mutableIntStateOf(0)
        private set

    /**
     * Reads the favorites. The shown city stays if it is still one of them,
     * unless a widget was tapped: then its city is shown. Returns that city
     * if it is no favorite.
     */
    suspend fun load(): City? {
        val loaded = cities.loadFavorites()
        val savedIndex = cities.loadCurrentIndex()
        val tap = taps.value
        taps.value = null
        val tapped = tap?.let { homeWidgets.cityOfTap(it, cities) }
        val isFavorite = tapped in loaded
        val shown = if (isFavorite) tapped else favorites?.get(index)
        val shownIndex = loaded.indexOf(shown)
        val newIndex = (if (shownIndex >= 0) shownIndex else savedIndex).coerceIn(loaded.indices)
        if (newIndex != index) pagerRevision++
        favorites = loaded
        index = newIndex
        if (newIndex != savedIndex) saveIndex()
        if (isFavorite) settings.setHomeOverview(false)
        return tapped.takeUnless { isFavorite }
    }

    /** The city at [index] was swiped to. */
    fun onPageChanged(index: Int) {
        this.index = index
        saveIndex()
    }

    /** Shows the city at [index], which was not reached by swiping. */
    fun jumpTo(index: Int) {
        if (index == this.index) return
        pagerRevision++
        onPageChanged(index)
    }

    private fun saveIndex() {
        val index = index
        scope.launch { cities.saveCurrentIndex(index) }
    }
}
