package de.ericz.worldclockv2.ui.cities

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.components.LocalPageActive
import de.ericz.worldclockv2.ui.pageInsets
import de.ericz.worldclockv2.ui.theme.TextRole
import de.ericz.worldclockv2.ui.theme.textStyle
import kotlinx.coroutines.launch

/**
 * The favorites and below them all cities, or only what the search finds.
 * [onScroll] tells whether part of the list is above its top whenever it was
 * scrolled.
 */
@Composable
internal fun CityList(
    state: CitiesState,
    position: ListPosition,
    onScroll: (isScrolledUnder: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val list = position.list
    val currentOnScroll by rememberUpdatedState(onScroll)
    val order = rememberFavoritesOrder(state, list, position) { currentOnScroll(list.canScrollBackward) }
    val rows = state.rows
    SideEffect { position.follow(rows) }

    val scrolling = remember(list) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y != 0f) currentOnScroll(list.canScrollBackward)
                return Offset.Zero
            }
        }
    }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val end = pageInsets().exclude(WindowInsets.ime).asPaddingValues().calculateBottomPadding()
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .nestedScroll(scrolling)
            .onPlaced { origin = it.positionInRoot() },
        state = list,
    ) {
        items(rows.size, key = { rows[it].key }, contentType = { rows[it].javaClass }) { index ->
            when (val row = rows[index]) {
                is CityRow.Suggestion -> DeviceCityTile(
                    name = state.names.name(row.city),
                    flag = row.city.flag,
                    onAdd = { state.toggleFavorite(row.city) },
                )
                CityRow.FavoritesHeading -> Heading(stringResource(R.string.favorites))
                is CityRow.Favorite -> FavoriteRow(state, row, order)
                CityRow.CitiesHeading -> Heading(stringResource(R.string.all_cities))
                is CityRow.Listed -> ListedRow(state, row, position)
                CityRow.End -> Spacer(Modifier.height(end + 24.dp))
            }
        }
    }
    DraggedFavorite(order) { origin }
}

@Composable
private fun rememberFavoritesOrder(
    state: CitiesState,
    list: LazyListState,
    position: ListPosition,
    onScrolled: () -> Unit,
): FavoritesOrder {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val picture = rememberGraphicsLayer()
    val order = remember(state, list, position, density, picture) {
        FavoritesOrder(
            list, position, scope, density, picture,
            rows = { state.rows },
            count = { state.favorites.size },
            onScrolled = onScrolled,
            onMove = state::moveFavorite,
        )
    }
    // With another number of favorites, another one could be moved instead.
    LaunchedEffect(order, state.favorites.size) { order.cancel() }
    return order
}

@Composable
private fun Heading(text: String) = Text(
    text,
    Modifier.fillMaxWidth().padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp),
    color = MaterialTheme.colorScheme.primary,
    style = textStyle(TextRole.TitleSmall, weight = FontWeight.Bold),
)

@Composable
private fun FavoriteRow(state: CitiesState, row: CityRow.Favorite, order: FavoritesOrder) {
    val scope = rememberCoroutineScope()
    val isPageActive by rememberUpdatedState(LocalPageActive.current)
    val moves = moveActions(row.index, state.favorites.size) { to -> state.moveFavorite(row.index, to) }
    FavoriteTile(
        name = state.names.name(row.city),
        details = state.names.details(row.city, state.now),
        flag = row.city.flag,
        onEdit = { scope.launch { state.editFavorite(row.city) { isPageActive } } },
        onRemove = { state.toggleFavorite(row.city) },
        handle = Modifier.dragHandle(order, row.index),
        modifier = Modifier.placedBy(order, row.index).semantics { customActions = moves },
    )
}

/** What a screen reader offers instead of dragging: the ways the favorite [index] of [count] can go. */
@Composable
private fun moveActions(index: Int, count: Int, onMove: (to: Int) -> Unit): List<CustomAccessibilityAction> {
    fun action(label: String, to: Int) = CustomAccessibilityAction(label) {
        onMove(to)
        true
    }
    val last = count - 1
    return buildList {
        if (index > 0) {
            add(action(stringResource(R.string.reorder_to_start), 0))
            add(action(stringResource(R.string.reorder_up), index - 1))
        }
        if (index < last) {
            add(action(stringResource(R.string.reorder_down), index + 1))
            add(action(stringResource(R.string.reorder_to_end), last))
        }
    }
}

@Composable
private fun ListedRow(state: CitiesState, row: CityRow.Listed, position: ListPosition) {
    val scope = rememberCoroutineScope()
    val isPageActive by rememberUpdatedState(LocalPageActive.current)
    val city = row.city
    CityTile(
        name = state.names.name(city),
        details = state.names.details(city, state.now),
        timeZone = city.timeZone,
        flag = city.flag,
        isCustom = city.isCustom,
        isFavorite = city in state.favorites,
        onToggleFavorite = {
            val before = state.favorites
            state.toggleFavorite(city)
            // While searching, the favorites are hidden and nothing moves.
            if (state.favorites !== before && !state.isSearching) position.keep(row.key)
        },
        onEdit = { scope.launch { state.editCustomCity(city) { isPageActive } } },
        onDelete = { state.deleteCustomCity(city) },
    )
}
