import SwiftUI
import Observation

@Observable
final class GameStore {
    var language: AppLanguage {
        didSet {
            defaults.set(language.rawValue, forKey: "appLanguage")
            // Default rewards follow the language until a parent has saved their own.
            if defaults.data(forKey: "rewards") == nil { rewards = Reward.samples }
        }
    }
    var hasSeenWelcome: Bool { didSet { defaults.set(hasSeenWelcome, forKey: "seenWelcome") } }
    var playerName: String { didSet { defaults.set(playerName, forKey: "player") } }
    var activeTripId: String
    var userTrips: [Trip] { didSet { save(userTrips, key: "userTrips") } }
    var progress: Progress {
        didSet {
            save(progress, key: "progress.\(activeTripId)")
            if !suppress { onProgressChanged() }
        }
    }
    var members: [FamilyMember] { didSet { save(members, key: "members") } }
    var activeMemberId: String { didSet { defaults.set(activeMemberId, forKey: "activeMember") } }
    /// day -> member id -> raw stars earned
    var ledger: [String: [String: Int]] { didSet { save(ledger, key: "ledger") } }
    var rewards: [Reward] { didSet { save(rewards, key: "rewards") } }
    var redemptions: [Redemption] { didSet { save(redemptions, key: "redemptions") } }
    var pin: String { didSet { defaults.set(pin, forKey: "parentPin") } }
    var requireApproval: Bool { didSet { defaults.set(requireApproval, forKey: "requireApproval") } }
    var celebrateToken = 0
    var toast: Toast?
    private var lastStars = 0
    private var lastLevel = 1
    private var suppress = false

    private let defaults = UserDefaults.standard

    init() {
        let d = UserDefaults.standard
        let savedTrips = Self.load([Trip].self, key: "userTrips") ?? []
        let savedId = d.string(forKey: "activeTrip") ?? ""
        let tripId = savedTrips.contains { $0.id == savedId } ? savedId : (savedTrips.first?.id ?? "")
        language = Self.loadLang(d)
        let savedNameEarly = d.string(forKey: "player") ?? ""
        hasSeenWelcome = d.bool(forKey: "seenWelcome") || !savedNameEarly.isEmpty
        playerName = savedNameEarly
        activeTripId = tripId
        userTrips = savedTrips
        progress = Self.load(Progress.self, key: "progress.\(tripId)") ?? Progress()
        var loaded = Self.load([FamilyMember].self, key: "members") ?? []
        let savedName = d.string(forKey: "player") ?? ""
        if loaded.isEmpty, !savedName.isEmpty {
            loaded = [FamilyMember(id: UUID().uuidString, name: savedName, avatar: "🦊", age: 9)]
        }
        members = loaded
        activeMemberId = d.string(forKey: "activeMember") ?? loaded.first?.id ?? ""
        ledger = Self.load([String: [String: Int]].self, key: "ledger") ?? [:]
        rewards = Self.load([Reward].self, key: "rewards") ?? Reward.samples
        redemptions = Self.load([Redemption].self, key: "redemptions") ?? []
        pin = d.string(forKey: "parentPin") ?? ""
        requireApproval = d.bool(forKey: "requireApproval")
        lastStars = stars
        lastLevel = level.number
    }

    private static func loadLang(_ d: UserDefaults) -> AppLanguage {
        if let raw = d.string(forKey: "appLanguage"), let l = AppLanguage(rawValue: raw) { return l }
        return Locale.preferredLanguages.first?.hasPrefix("en") == true ? .en : .no
    }
    private func resync() { lastStars = stars; lastLevel = level.number }

    private func onProgressChanged() {
        let s = stars
        let delta = s - lastStars
        lastStars = s
        if delta != 0, let m = activeMember {
            ledger[Self.dayKey(), default: [:]][m.id, default: 0] += delta
        }
        let lv = level
        if lv.number > lastLevel {
            celebrateToken += 1
            toast = Toast(text: "🎉 \(t("Nivå", "Level")) \(lv.number): \(lv.name)!")
        } else if delta > 0 {
            toast = Toast(text: "+\(delta) ⭐ \(activeMember?.avatar ?? "")")
            if delta >= 3 { celebrateToken += 1 }
        }
        lastLevel = lv.number
    }

    private static func load<T: Decodable>(_ type: T.Type, key: String) -> T? {
        guard let data = UserDefaults.standard.data(forKey: key) else { return nil }
        return try? JSONDecoder().decode(T.self, from: data)
    }
    private func save<T: Encodable>(_ value: T, key: String) {
        if let data = try? JSONEncoder().encode(value) { defaults.set(data, forKey: key) }
    }

    // MARK: Trips
    var trips: [Trip] { userTrips }
    var hasTrips: Bool { !userTrips.isEmpty }
    private static let placeholderTrip = Trip(id: "none", name: "", emoji: "🧭", from: Place(name: "", lat: 0, lon: 0),
                                              to: Place(name: "", lat: 0, lon: 0), countryIds: [], goalStars: 150, builtIn: false, mode: .car)
    var activeTrip: Trip { trips.first { $0.id == activeTripId } ?? trips.first ?? Self.placeholderTrip }
    var routeCountries: [Country] { activeTrip.countryIds.compactMap { AppData.country($0) } }
    var routeIds: [String] { activeTrip.countryIds }

    func setActiveTrip(_ id: String) {
        activeTripId = id
        defaults.set(id, forKey: "activeTrip")
        suppress = true
        progress = Self.load(Progress.self, key: "progress.\(id)") ?? Progress()
        suppress = false
        resync()
    }
    func addTrip(_ trip: Trip) { userTrips.append(trip); setActiveTrip(trip.id) }
    func deleteTrip(_ id: String) {
        userTrips.removeAll { $0.id == id }
        defaults.removeObject(forKey: "progress.\(id)")
        if activeTripId == id { setActiveTrip(userTrips.first?.id ?? "") }
    }

    // MARK: Content for trip
    var cards: [BingoCard] {
        AppData.bingo.filter { c in c.countryIds == nil || c.countryIds!.contains { routeIds.contains($0) } }
    }
    var quizCategories: [QuizCategory] {
        AppData.quiz.compactMap { c in
            if let ids = c.countryIds, !ids.contains(where: routeIds.contains) { return nil }
            let qs = c.questions.filter { q in q.countryIds == nil || q.countryIds!.contains { routeIds.contains($0) } }
            guard !qs.isEmpty else { return nil }
            return QuizCategory(id: c.id, title: c.title, flag: c.flag, questions: qs, countryIds: c.countryIds)
        }
    }
    func missionText(_ m: Mission) -> String { m.desc.replacingOccurrences(of: "{destinasjon}", with: activeTrip.to.name) }

    // MARK: Actions
    func marked(_ cardId: String) -> Set<String> { Set(progress.bingo[cardId] ?? []) }
    func toggleBingo(cardId: String, cell: Int) {
        var set = marked(cardId)
        let key = "\(cardId)-\(cell)"
        if set.contains(key) { set.remove(key) } else { set.insert(key) }
        progress.bingo[cardId] = Array(set)
    }
    func answerQuiz(_ id: String, correct: Bool) { if progress.quiz[id] == nil { progress.quiz[id] = correct } }
    func checkIn(_ id: String) { if !progress.countries.contains(id) { progress.countries.append(id) } }
    func toggleMission(_ id: String) { toggle(&progress.missions, id) }
    func togglePlate(_ code: String) { toggle(&progress.plates, code) }
    private func toggle(_ arr: inout [String], _ v: String) {
        if let i = arr.firstIndex(of: v) { arr.remove(at: i) } else { arr.append(v) }
    }
    func addJournal(text: String, mood: String, country: String) {
        let now = Date()
        let f = DateFormatter(); f.locale = Lang.locale; f.dateFormat = Lang.isEnglish ? "EEEE d MMMM" : "EEEE d. MMMM"
        progress.journal.insert(JournalEntry(id: UUID().uuidString, date: f.string(from: now), country: country, mood: mood, text: text), at: 0)
    }
    func deleteJournal(_ id: String) { progress.journal.removeAll { $0.id == id } }
    func resetTrip() {
        var p = Progress(); p.journal = progress.journal
        suppress = true; progress = p; suppress = false
        resync()
    }
    func unlockAchievement(_ id: String) { if !progress.achievements.contains(id) { progress.achievements.append(id) } }
    func guessFlag(_ code: String, correct: Bool) { if correct && !progress.flags.contains(code) { progress.flags.append(code) } }

    // MARK: Stars
    var bingoCellCount: Int { progress.bingo.values.reduce(0) { $0 + $1.count } }
    var bingoTotal: Int { cards.reduce(0) { $0 + $1.items.count } }
    var quizCorrect: Int { progress.quiz.values.filter { $0 }.count }
    var quizAnswered: Int { quizCategories.flatMap(\.questions).filter { progress.quiz[$0.id] != nil }.count }
    var quizTotal: Int { quizCategories.reduce(0) { $0 + $1.questions.count } }

    var stars: Int {
        let bonus = progress.bingo.reduce(0) { $0 + Bingo.score(cardId: $1.key, marked: Set($1.value)).bonus }
        return bingoCellCount + bonus + quizCorrect * 2 + progress.countries.count * 3
            + progress.missions.count * 5 + progress.plates.count * 2 + progress.journal.count * 3
            + progress.flags.count * 2 + progress.achievements.count * 4 + progress.taste.count * 2
            + progress.photos.count * 3 + progress.pauses.count * 3
    }
    var goalStars: Int { activeTrip.goalStars }
    var level: (name: String, number: Int) {
        let p = Double(stars) / Double(max(goalStars, 1))
        switch p {
        case ..<0.15: return (t("Nybegynner", "Beginner"), 1)
        case ..<0.4: return (t("Oppdager", "Explorer"), 2)
        case ..<0.7: return (t("Veiviser", "Guide"), 3)
        case ..<1.0: return (t("Ekspert", "Expert"), 4)
        default: return ("Reisemester", 5)
        }
    }
}
