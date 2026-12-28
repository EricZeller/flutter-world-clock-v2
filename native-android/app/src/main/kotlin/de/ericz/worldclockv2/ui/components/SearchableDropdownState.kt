package de.ericz.worldclockv2.ui.components

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * An entry of a [SearchableDropdown], found by its [searchText]. The [comment] is a second line below
 * the [label].
 */
class DropdownEntry(
    val value: String,
    val label: String,
    val searchText: String,
    val comment: String = "",
)

/**
 * What a [SearchableDropdown] shows and does: the rules of Flutter's `DropdownMenu` with
 * `enableFilter`, including those that look odd.
 *
 * - Typing opens the menu and lists only the entries that match.
 * - The first entry whose label contains the text as it is typed is highlighted. That can be none,
 *   since entries are found by more than their label, and another one than was picked: for Sudan it is
 *   South Sudan.
 * - Enter picks the highlighted entry, even if the menu is closed.
 * - The arrow keys go through the entries and write their labels into the field, but pick none.
 *
 * @param onTextChange called with every other text, whoever changed it
 * @param onPick called with the value of the picked entry, or `null` for Enter in an open menu in
 *   which nothing is highlighted
 */
class SearchableDropdownState(
    private val matches: (searchText: String, query: String) -> Boolean,
    private val onTextChange: (String) -> Unit,
    private val onPick: (String?) -> Unit,
) {
    val field = TextFieldState()

    var isOpen: Boolean by mutableStateOf(false)
        private set

    /** The entries that are listed. */
    var shown: List<DropdownEntry> by mutableStateOf(emptyList())
        private set

    /** The index in [shown] of the entry that Enter picks. */
    var highlighted: Int? by mutableStateOf(null)
        private set

    /** The index of the entry the menu has to scroll to. The arrow keys do not scroll it. */
    var scrollTarget: Int? by mutableStateOf(null)
        private set

    private var entries: List<DropdownEntry> = emptyList()
    private var isFiltering = false
    private var isSearching = true

    /** The text that was dealt with last. */
    private var text = ""

    /**
     * Offers [entries] from now on. It is also called with the same ones when something else in the
     * dialog has changed, which takes the highlight away from an entry reached with the arrow keys.
     */
    fun offer(entries: List<DropdownEntry>) {
        this.entries = entries
        shown = entries
        highlighted = null
        update()
    }

    /** Writes [text] into the field without looking for it. */
    fun setText(text: String) {
        field.setTextAndPlaceCursorAtEnd(text)
        this.text = text
        onTextChange(text)
    }

    /** Has to be called after each change of the [field]. What was typed opens the menu and is looked for. */
    fun onFieldChange() {
        val typed = field.text.toString()
        if (typed == text) return
        text = typed
        isFiltering = true
        isSearching = true
        onTextChange(typed)
        isOpen = true
        shown = entries
        update()
    }

    /** A tap on the field or its arrow. */
    fun toggle() {
        onFieldChange()
        if (isOpen) {
            highlighted = null
            isOpen = false
        } else {
            shown = entries
            if (text.isNotEmpty()) isFiltering = false
            isOpen = true
        }
        update()
    }

    fun open() {
        isOpen = true
    }

    fun close() {
        isOpen = false
    }

    fun pick(index: Int) {
        val entry = shown[index]
        isOpen = false
        isFiltering = false
        setText(entry.label)
        highlighted = index
        onPick(entry.value)
        update()
    }

    /** Enter, or "done" on the keyboard. */
    fun submit() {
        onFieldChange()
        val entry = highlighted?.let(shown::get)
        if (entry != null) {
            setText(entry.label)
            onPick(entry.value)
        } else if (isOpen) {
            onPick(null)
        }
        isOpen = false
    }

    /** The arrow keys: goes to the entry [by] below the highlighted one, from the last one to the first. */
    fun move(by: Int) {
        onFieldChange()
        if (!isOpen || shown.isEmpty()) return
        isFiltering = false
        isSearching = false
        scrollTarget = null
        val start = highlighted ?: if (by > 0) -1 else 0
        val index = (start + by).mod(shown.size)
        highlighted = index
        setText(shown[index].label)
    }

    /** Filters what is [shown] and looks for the entry to highlight, unless the arrow keys chose one. */
    private fun update() {
        if (isFiltering) shown = shown.filter { matches(it.searchText, text) }
        if (!isSearching) return
        val isStillRight = highlighted?.let { index ->
            text.isNotEmpty() && index < shown.size && shown[index].contains(text)
        }
        if (isStillRight != true) {
            highlighted =
                if (text.isEmpty()) null
                else shown.indexOfFirst { it.contains(text) }.takeIf { it >= 0 }
        }
        scrollTarget = highlighted
    }

    private fun DropdownEntry.contains(text: String) = text.lowercase() in label.lowercase()
}
