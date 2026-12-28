package de.ericz.worldclockv2.ui.cities

import androidx.compose.foundation.lazy.LazyListState

/**
 * Where a [list] stays when its rows change. On its own, a lazy list keeps the
 * first row in sight where it is, whatever comes or goes above it. In Flutter
 * the distance scrolled stays the same instead, so a new row at the top is
 * seen and the end of a search shows the favorites again. A lazy list does not
 * know the height of rows that are out of sight, so here the number of rows
 * scrolled away stays the same, which differs only if those are not as high.
 *
 * The exception is a row that was tapped: it keeps its place on screen
 * although others above it come or go, so it stays under the finger.
 */
class ListPosition(private val list: LazyListState) {
    private class Place(val key: String, val offset: Int)

    private var rows: List<CityRow>? = null
    private var kept: Place? = null

    /**
     * Keeps the row [key] where it is when the rows change next. Like scroll
     * anchoring in browsers, nothing is kept at the very top of the list:
     * there the new row is meant to push the rest down.
     */
    fun keep(key: String) {
        if (list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0) return
        list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.let { keepAt(key, it.offset) }
    }

    /** Has the row [key] start [offset] pixels below the top of the list when the rows change next. */
    fun keepAt(key: String, offset: Int) {
        kept = Place(key, offset)
    }

    /**
     * Sets the position for changed [rows]. To be called once they are
     * composed and before they are laid out, so the list never shows a
     * shifted position, not even for a single frame.
     */
    fun follow(rows: List<CityRow>) {
        val before = this.rows
        this.rows = rows
        if (before == null || before === rows) return
        val kept = kept.also { kept = null }
        val index = if (kept == null) -1 else rows.indexOfFirst { it.key == kept.key }
        if (kept == null || index < 0) {
            list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        } else {
            list.requestScrollToItem(index, -kept.offset)
        }
    }
}
