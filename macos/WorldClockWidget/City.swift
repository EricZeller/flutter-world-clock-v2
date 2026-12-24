import Foundation

/// A city of the app's list. The extension bundles `assets/data/cities.json`
/// itself (copied at build time), so it needs no data from the app.
struct City: Decodable, Hashable, Sendable {
    let name: String
    let country: String
    let timeZone: String
    let weatherZone: String
    /// The flag file, named by the ISO code of the country: `de.webp`.
    let flag: String?

    /// Shown until a city is chosen, like in the app.
    static let berlin = City(
        name: "Berlin",
        country: "Germany",
        timeZone: "Europe/Berlin",
        weatherZone: "Berlin",
        flag: "de.webp"
    )

    /// The country in the widget's language, like the app shows it:
    /// "Deutschland" in German. English keeps the names of cities.json, and
    /// Hong Kong is listed as China. The language is the one the widget's
    /// texts are shown in, like that of the weather.
    var localizedCountry: String {
        guard let code = flag?.split(separator: ".").first?.lowercased(),
              let language = Bundle.main.preferredLocalizations.first
        else { return country }
        return CountryNames.byLanguage[language]?[code] ?? country
    }

    /// The name in the widget's language, like the app shows it: "München" in
    /// German.
    var localizedName: String {
        guard let code = flag?.split(separator: ".").first?.lowercased(),
              let language = Bundle.main.preferredLocalizations.first
        else { return name }
        return CityNames.byLanguage[language]?["\(name)|\(code)"] ?? name
    }

    /// All cities, sorted by name.
    static let all: [City] = {
        guard let url = Bundle.main.url(forResource: "cities", withExtension: "json"),
              let data = try? Data(contentsOf: url),
              let cities = try? JSONDecoder().decode([City].self, from: data),
              !cities.isEmpty
        else { return [berlin] }
        return cities.sorted {
            $0.localizedName.localizedStandardCompare($1.localizedName) == .orderedAscending
        }
    }()

    /// The first city of the name; cities of different countries can share
    /// one (Hyderabad), so prefer `labeled`.
    static func named(_ name: String) -> City? {
        all.first { $0.name == name }
    }

    /// The value a widget stores for the city, e.g. "Berlin, Germany".
    var label: String { "\(name), \(country)" }

    /// Finds the city of a widget by its `label`. A city whose country was
    /// renamed is still found by its name (names can contain a comma, e.g.
    /// "Washington, D.C.", so the longest matching name wins). Widgets set up
    /// with an older version may still hold an ID like "Berlin|Europe/Berlin".
    static func labeled(_ label: String) -> City? {
        if let city = all.first(where: { $0.label == label }) { return city }
        let parts = label.split(separator: "|", maxSplits: 1).map(String.init)
        let name = parts.first ?? label
        if parts.count == 2,
           let city = all.first(where: { $0.name == name && $0.timeZone == parts[1] }) {
            return city
        }
        if let city = named(name) { return city }
        return all
            .filter { label.hasPrefix("\($0.name), ") }
            .max { $0.name.count < $1.name.count }
    }

    /// An unknown zone falls back to UTC instead of breaking the widget.
    var zone: TimeZone {
        TimeZone(identifier: timeZone) ?? TimeZone(secondsFromGMT: 0)!
    }
}
