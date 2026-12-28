package de.ericz.worldclockv2.util

/**
 * Latin letters with diacritics and the letters they are found by: those of
 * Latin-1 and Latin Extended-A, then those of Vietnamese and pinyin (Đà Nẵng).
 */
private val foldings: Map<Int, String> = buildMap {
    fun fold(letters: String, base: String) = letters.forEach { put(it.code, base) }
    fold("àáâãäåāăą" + "ǎạảấầẩẫậắằẳẵặ", "a")
    fold("çćĉċč", "c")
    fold("ďđð", "d")
    fold("èéêëēĕėęě" + "ẹẻẽếềểễệ", "e")
    fold("ĝğġģ", "g")
    fold("ĥħ", "h")
    fold("ìíîïĩīĭįı" + "ǐỉị", "i")
    fold("ĵ", "j")
    fold("ķ", "k")
    fold("ĺļľŀł", "l")
    fold("ñńņňŉ", "n")
    fold("òóôõöøōŏő" + "ơǒọỏốồổỗộớờởỡợ", "o")
    fold("ŕŗř", "r")
    fold("śŝşšș", "s")
    fold("ţťŧț", "t")
    fold("ùúûüũūŭůűų" + "ưǔǖǘǚǜụủứừửữự", "u")
    fold("ŵ", "w")
    fold("ýÿŷ" + "ỳỵỷỹ", "y")
    fold("źżž", "z")
    fold("æ", "ae")
    fold("œ", "oe")
    fold("ß", "ss")
    fold("þ", "th")
    // `America/New_York` is found as `new york`; `N'Djamena` as `ndjamena`.
    fold("_", " ")
    // Apostrophes, the ʻokina of Nukuʻalofa and the soft hyphen.
    fold("'\u2019\u02bb\u00ad", "")
}

/** German umlauts as they are written without them: `Muenchen`. */
private val germanFoldings = mapOf('ä'.code to "ae", 'ö'.code to "oe", 'ü'.code to "ue")

/** Marks that follow their letter, such as those of decomposed letters. */
private val combiningMarks = 0x300..0x36f

/**
 * [text] in lower case without diacritics, as it is searched and sorted:
 * `São Tomé` becomes `sao tome`, `Zürich` `zurich`. With [german], umlauts are
 * spelled out instead: `zuerich`.
 */
fun foldForSearch(text: String, german: Boolean = false): String = buildString(text.length) {
    var at = 0
    while (at < text.length) {
        val character = text.codePointAt(at)
        at += Character.charCount(character)
        // One by one like Dart. In a whole text, a word would end in another σ.
        val letter = Character.toLowerCase(character)
        if (letter in combiningMarks) continue
        val folded = (if (german) germanFoldings[letter] else null) ?: foldings[letter]
        if (folded == null) appendCodePoint(letter) else append(folded)
    }
}

/**
 * Everything in [parts] in the form [matchesSearch] expects. Words with
 * umlauts are added a second time spelled out, so `Muenchen` finds `München`
 * just like `Munchen` and `münchen` do.
 */
fun searchTextOf(parts: Iterable<String>): String {
    val text = withoutPunctuation(parts.filter { it.isNotEmpty() }.joinToString(" "))
    val folded = foldForSearch(text)
    val german = foldForSearch(text, german = true)
    return if (german == folded) folded else "$folded $german"
}

private val betweenWords = Regex("[,()-]")

/**
 * `New-York`, `Berlin, Germany`, `Washington, D.C.` and `(USA)` are searched as
 * they are spoken. Sorting does not leave these out.
 */
private fun withoutPunctuation(text: String): String = text.replace(betweenWords, " ").replace(".", "")

/**
 * What is typed instead of a name, and the name it stands for. Such a short
 * word only counts at the start of a word: `usa` is in Jerusalem and `uk` in
 * Bukavu, while `st` still finds Stockholm and `uk` finds Ukraine.
 */
private val abbreviations = mapOf(
    "usa" to "united states",
    "us" to "united states",
    "uk" to "united kingdom",
    "uae" to "united arab emirates",
    "st" to "saint",
)

/** What was typed into a search field, folded once for all texts it is compared with. */
class SearchQuery(text: String) {
    private val words = foldForSearch(withoutPunctuation(text)).split(' ').filter { it.isNotEmpty() }

    /**
     * Whether [searchText] of [searchTextOf] contains every word, ignoring case
     * and diacritics. An empty query matches everything.
     */
    fun matches(searchText: String): Boolean = words.all { word ->
        val name = abbreviations[word]
        if (name == null) word in searchText
        else name in searchText || searchText.startsWith(word) || " $word" in searchText
    }
}

fun matchesSearch(searchText: String, query: String): Boolean = SearchQuery(query).matches(searchText)

/**
 * A name in alphabetical order, ignoring case and diacritics, so that
 * `Österreich` comes before `Polen` rather than after `Zypern`.
 */
class SortableName(private val name: String) : Comparable<SortableName> {
    private val folded = foldForSearch(name)

    override fun compareTo(other: SortableName): Int {
        val result = folded.compareTo(other.folded)
        return if (result != 0) result else name.compareTo(other.name)
    }
}

fun compareNames(a: String, b: String): Int = SortableName(a).compareTo(SortableName(b))
