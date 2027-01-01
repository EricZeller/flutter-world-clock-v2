// Search and sorting that ignore case and diacritics, shared by all search
// fields of the app. Pure Dart, so tool/generate_place_names.dart can use it
// too.

/// Latin letters with diacritics and the letters they are found by: those
/// of Latin-1 and Latin Extended-A, then those of Vietnamese and pinyin
/// (Đà Nẵng).
const _foldings = {
  'a': 'àáâãäåāăą' 'ǎạảấầẩẫậắằẳẵặ',
  'c': 'çćĉċč',
  'd': 'ďđð',
  'e': 'èéêëēĕėęě' 'ẹẻẽếềểễệ',
  'g': 'ĝğġģ',
  'h': 'ĥħ',
  'i': 'ìíîïĩīĭįı' 'ǐỉị',
  'j': 'ĵ',
  'k': 'ķ',
  'l': 'ĺļľŀł',
  'n': 'ñńņňŉ',
  'o': 'òóôõöøōŏő' 'ơǒọỏốồổỗộớờởỡợ',
  'r': 'ŕŗř',
  's': 'śŝşšș',
  't': 'ţťŧț',
  'u': 'ùúûüũūŭůűų' 'ưǔǖǘǚǜụủứừửữự',
  'w': 'ŵ',
  'y': 'ýÿŷ' 'ỳỵỷỹ',
  'z': 'źżž',
  'ae': 'æ',
  'oe': 'œ',
  'ss': 'ß',
  'th': 'þ',
  // `America/New_York` is found as `new york`; `N'Djamena` as `ndjamena`.
  ' ': '_',
  '': '\'’ʻ­',
};

final _folding = {
  for (final MapEntry(key: base, value: letters) in _foldings.entries)
    for (final letter in letters.split('')) letter: base,
};

/// German umlauts as they are written without them: `Muenchen`.
const _germanFolding = {'ä': 'ae', 'ö': 'oe', 'ü': 'ue'};

/// [text] in lower case without diacritics, as it is searched and sorted:
/// `São Tomé` becomes `sao tome`, `Zürich` `zurich`. With [german], umlauts
/// are spelled out instead: `zuerich`.
String foldForSearch(String text, {bool german = false}) {
  final buffer = StringBuffer();
  for (final rune in text.toLowerCase().runes) {
    // Combining marks, such as those of decomposed letters.
    if (rune >= 0x300 && rune <= 0x36f) continue;
    final letter = String.fromCharCode(rune);
    buffer.write(
      (german ? _germanFolding[letter] : null) ?? _folding[letter] ?? letter,
    );
  }
  return buffer.toString();
}

/// Everything in [parts] in the form [matchesSearch] expects. Words with
/// umlauts are added a second time spelled out, so `Muenchen` finds
/// `München` just like `Munchen` and `münchen` do.
String searchTextOf(Iterable<String> parts) {
  final text =
      _withoutPunctuation(parts.where((part) => part.isNotEmpty).join(' '));
  final folded = foldForSearch(text);
  final german = foldForSearch(text, german: true);
  return german == folded ? folded : '$folded $german';
}

/// `New-York`, `Berlin, Germany`, `Washington, D.C.` and `(USA)` are searched
/// as they are spoken. Sorting does not leave these out.
String _withoutPunctuation(String text) =>
    text.replaceAll(RegExp('[,()-]'), ' ').replaceAll('.', '');

/// What is typed instead of a name, and the name it stands for. Such a short
/// word only counts at the start of a word: `usa` is in Jerusalem and `uk` in
/// Bukavu, while `st` still finds Stockholm and `uk` finds Ukraine.
const _abbreviations = {
  'usa': 'united states',
  'us': 'united states',
  'uk': 'united kingdom',
  'uae': 'united arab emirates',
  'st': 'saint',
};

/// Whether [searchText] of [searchTextOf] contains every word of [query],
/// ignoring case and diacritics. An empty query matches everything.
bool matchesSearch(String searchText, String query) =>
    foldForSearch(_withoutPunctuation(query))
    .split(' ')
    .where((word) => word.isNotEmpty)
    .every((word) => switch (_abbreviations[word]) {
          null => searchText.contains(word),
          final name =>
            searchText.contains(name) || ' $searchText '.contains(' $word'),
        });

/// Orders names alphabetically, ignoring case and diacritics, so that
/// `Österreich` comes before `Polen` rather than after `Zypern`.
int compareNames(String a, String b) {
  final result = foldForSearch(a).compareTo(foldForSearch(b));
  return result != 0 ? result : a.compareTo(b);
}
