import Foundation

nonisolated struct BingoItem: Codable, Sendable, Hashable {
    let icon: String
    let label: String
}

nonisolated struct BingoCard: Codable, Sendable, Identifiable, Hashable {
    let id: String
    let title: String
    let flag: String
    let items: [BingoItem]
    let countryIds: [String]?
}

nonisolated struct QuizQuestion: Codable, Sendable, Identifiable, Hashable {
    let id: String
    let q: String
    let options: [String]
    let answer: Int
    let fact: String
    let countryIds: [String]?
}

nonisolated struct QuizCategory: Codable, Sendable, Identifiable, Hashable {
    let id: String
    let title: String
    let flag: String
    let questions: [QuizQuestion]
    let countryIds: [String]?
}

nonisolated struct Mission: Codable, Sendable, Identifiable, Hashable {
    let id: String
    let icon: String
    let title: String
    let desc: String
}

nonisolated struct Plate: Codable, Sendable, Identifiable, Hashable {
    let code: String
    let country: String
    let flag: String
    let onRoute: Bool
    var id: String { code }
}

nonisolated struct Country: Codable, Sendable, Identifiable, Hashable {
    let id: String
    let name: String
    let flag: String
    let capital: String
    let language: String
    let hello: String
    let helloTip: String
    let currency: String
    let eat: String
    let plate: String
    let facts: [String]
    let speechLang: String
    let speechPhrase: String
    let latMin: Double
    let latMax: Double
    let lonMin: Double
    let lonMax: Double
    var centerLat: Double { (latMin + latMax) / 2 }
    var centerLon: Double { (lonMin + lonMax) / 2 }
}

nonisolated struct Place: Codable, Sendable, Hashable {
    var name: String
    var lat: Double
    var lon: Double
}

nonisolated enum TravelMode: String, Codable, Sendable, CaseIterable, Identifiable {
    case car, train, plane, bus, boat, foot
    var id: String { rawValue }
    var label: String {
        switch self { case .car: return t("Bil", "Car"); case .train: return t("Tog", "Train"); case .plane: return t("Fly", "Plane"); case .bus: return t("Buss", "Bus"); case .boat: return t("Båt", "Boat"); case .foot: return t("Til fots", "On foot") }
    }
    var emoji: String {
        switch self { case .car: return "🚗"; case .train: return "🚆"; case .plane: return "✈️"; case .bus: return "🚌"; case .boat: return "⛴️"; case .foot: return "🥾" }
    }
    var isCar: Bool { self == .car }
    /// Ways to spot things that fit this way of travelling (for the plates tile).
    var findListName: String { isCar ? t("Skiltjakt", "Sign hunt") : t("Finn-lista", "Spot list") }
    var findListHint: String { isCar ? t("Bilskilt fra Europa", "European number plates") : t("Ting å finne på veien", "Things to spot on the way") }
}

nonisolated struct Trip: Codable, Sendable, Identifiable, Hashable {
    var id: String
    var name: String
    var emoji: String
    var from: Place
    var to: Place
    var countryIds: [String]
    var goalStars: Int
    var builtIn: Bool?
    var mode: TravelMode?
    var displayMode: TravelMode { mode ?? .car }
}

nonisolated struct JournalEntry: Codable, Sendable, Identifiable, Hashable {
    var id: String
    var date: String
    var country: String
    var mood: String
    var text: String
}

nonisolated struct PhotoEntry: Codable, Sendable, Identifiable, Hashable {
    var id: String
    var taskId: String
    var caption: String
    var date: String
    var memberId: String
    var fileName: String { "\(id).jpg" }
}

/// Who earned one star item, on which day, and how many stars it was worth.
nonisolated struct Credit: Codable, Sendable, Hashable {
    let memberId: String
    let day: String
    let stars: Int
}

nonisolated struct Progress: Codable, Sendable {
    var bingo: [String: [String]] = [:]
    var quiz: [String: Bool] = [:]
    var countries: [String] = []
    var missions: [String] = []
    var plates: [String] = []
    var journal: [JournalEntry] = []
    var flags: [String] = []
    var achievements: [String] = []
    var taste: [String: Int] = [:]
    var photos: [PhotoEntry] = []
    var pauses: [String] = []

    init() {}
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        bingo = try c.decodeIfPresent([String: [String]].self, forKey: .bingo) ?? [:]
        quiz = try c.decodeIfPresent([String: Bool].self, forKey: .quiz) ?? [:]
        countries = try c.decodeIfPresent([String].self, forKey: .countries) ?? []
        missions = try c.decodeIfPresent([String].self, forKey: .missions) ?? []
        plates = try c.decodeIfPresent([String].self, forKey: .plates) ?? []
        journal = try c.decodeIfPresent([JournalEntry].self, forKey: .journal) ?? []
        flags = try c.decodeIfPresent([String].self, forKey: .flags) ?? []
        achievements = try c.decodeIfPresent([String].self, forKey: .achievements) ?? []
        taste = try c.decodeIfPresent([String: Int].self, forKey: .taste) ?? [:]
        photos = try c.decodeIfPresent([PhotoEntry].self, forKey: .photos) ?? []
        pauses = try c.decodeIfPresent([String].self, forKey: .pauses) ?? []
    }
}

// MARK: - Bundled content

enum AppData {
    private static func load<T: Decodable>(_ name: String) -> [T] {
        guard let url = Bundle.main.url(forResource: name, withExtension: "json"),
              let data = try? Data(contentsOf: url),
              let items = try? JSONDecoder().decode([T].self, from: data) else { return [] }
        return items
    }
    private static func loadLang<T: Decodable>(_ name: String) -> [T] {
        if Lang.isEnglish {
            let en: [T] = load("\(name)_en")
            if !en.isEmpty { return en }
        }
        return load(name)
    }
    static var bingo: [BingoCard] { loadLang("bingo") }
    static var quiz: [QuizCategory] { loadLang("quiz") }
    static var missions: [Mission] { loadLang("missions") }
    static var plates: [Plate] { loadLang("plates") }
    static var countries: [Country] { loadLang("countries") }
    static let trips: [Trip] = load("trips")
    static let regions: [MapRegion] = load("europe")
    static func country(_ id: String) -> Country? { countries.first { $0.id == id } }
}

// MARK: - Bingo scoring

struct BingoScore {
    var rows = 0, cols = 0, diagonals = 0
    var fullBoard = false
    var bonus = 0
    var lineCells: Set<Int> = []
}

enum Bingo {
    static let rows = (0..<4).map { r in (0..<4).map { r * 4 + $0 } }
    static let cols = (0..<4).map { c in (0..<4).map { $0 * 4 + c } }
    static let diagonals = [[0, 5, 10, 15], [3, 6, 9, 12]]

    static func score(cardId: String, marked: Set<String>) -> BingoScore {
        func has(_ i: Int) -> Bool { marked.contains("\(cardId)-\(i)") }
        var s = BingoScore()
        func count(_ lines: [[Int]]) -> Int {
            var n = 0
            for line in lines where line.allSatisfy(has) {
                n += 1
                line.forEach { s.lineCells.insert($0) }
            }
            return n
        }
        s.rows = count(rows); s.cols = count(cols); s.diagonals = count(diagonals)
        s.fullBoard = (0..<16).allSatisfy(has)
        s.bonus = s.rows * 3 + s.cols * 3 + s.diagonals * 5 + (s.fullBoard ? 15 : 0)
        return s
    }
}
