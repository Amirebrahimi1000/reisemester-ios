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
            if !suppress { onProgressChanged(old: oldValue, new: progress) }
        }
    }
    var members: [FamilyMember] { didSet { save(members, key: "members") } }
    var activeMemberId: String { didSet { defaults.set(activeMemberId, forKey: "activeMember") } }
    /// Stars earned before credits existed: day -> member id -> raw stars.
    /// Read-only; kept so families who upgrade don't lose points.
    let legacyLedger: [String: [String: Int]]
    /// trip id -> star item key -> who earned it. The source of truth for each player's points.
    var credits: [String: [String: Credit]] { didSet { save(credits, key: "credits") } }
    var rewards: [Reward] { didSet { save(rewards, key: "rewards") } }
    var redemptions: [Redemption] { didSet { save(redemptions, key: "redemptions") } }
    var pin: String { didSet { defaults.set(pin, forKey: "parentPin") } }
    var requireApproval: Bool { didSet { defaults.set(requireApproval, forKey: "requireApproval") } }
    /// Leaderboards imported from other phones by QR: device id -> latest snapshot.
    /// The only place remote players live; they never touch members, credits or balance.
    var remoteDevices: [String: RemoteSnapshot] { didSet { save(remoteDevices, key: "remoteDevices") } }
    var celebrateToken = 0
    var toast: Toast?
    private var lastStars = 0
    private var lastLevel = 1
    private var suppress = false

    private let defaults: UserDefaults
    /// The clock, injectable so tests can move between days.
    let now: () -> Date
    /// Where profile photos are stored (the app's own `profiles/` folder). Injectable so tests use a temp folder.
    let profilesDir: URL

    init(defaults d: UserDefaults = .standard, now: @escaping () -> Date = Date.init, profilesDir: URL? = nil) {
        defaults = d
        self.now = now
        self.profilesDir = profilesDir ?? ProfilePhoto.defaultDirectory
        Lang.defaults = d
        let savedTrips = Self.load([Trip].self, key: "userTrips", from: d) ?? []
        let savedId = d.string(forKey: "activeTrip") ?? ""
        let tripId = savedTrips.contains { $0.id == savedId } ? savedId : (savedTrips.first?.id ?? "")
        language = Self.loadLang(d)
        let savedNameEarly = d.string(forKey: "player") ?? ""
        hasSeenWelcome = d.bool(forKey: "seenWelcome") || !savedNameEarly.isEmpty
        playerName = savedNameEarly
        activeTripId = tripId
        userTrips = savedTrips
        progress = Self.load(Progress.self, key: "progress.\(tripId)", from: d) ?? Progress()
        var loaded = Self.load([FamilyMember].self, key: "members", from: d) ?? []
        let savedName = d.string(forKey: "player") ?? ""
        if loaded.isEmpty, !savedName.isEmpty {
            loaded = [FamilyMember(id: UUID().uuidString, name: savedName, avatar: "🦊", age: 9)]
        }
        members = loaded
        activeMemberId = d.string(forKey: "activeMember") ?? loaded.first?.id ?? ""
        legacyLedger = Self.load([String: [String: Int]].self, key: "ledger", from: d) ?? [:]
        credits = Self.load([String: [String: Credit]].self, key: "credits", from: d) ?? [:]
        rewards = Self.load([Reward].self, key: "rewards", from: d) ?? Reward.samples
        redemptions = Self.load([Redemption].self, key: "redemptions", from: d) ?? []
        pin = d.string(forKey: "parentPin") ?? ""
        requireApproval = d.bool(forKey: "requireApproval")
        remoteDevices = Self.load([String: RemoteSnapshot].self, key: "remoteDevices", from: d) ?? [:]
        lastStars = stars
        lastLevel = level.number
    }

    private static func loadLang(_ d: UserDefaults) -> AppLanguage {
        if let raw = d.string(forKey: "appLanguage"), let l = AppLanguage(rawValue: raw) { return l }
        return Locale.preferredLanguages.first?.hasPrefix("en") == true ? .en : .no
    }
    /// This phone's id in shared leaderboard codes. Created once, on first use.
    var deviceId: String {
        if let id = defaults.string(forKey: "deviceId"), !id.isEmpty { return id }
        let id = UUID().uuidString
        defaults.set(id, forKey: "deviceId")
        return id
    }

    private func resync() { lastStars = stars; lastLevel = level.number }

    /// Credits each newly earned star item to the active player, and takes a
    /// removed item away from whoever earned it. An item that was already
    /// credited on this trip (e.g. redone after "reset trip") is not credited twice.
    private func onProgressChanged(old: Progress, new: Progress) {
        let before = starItems(old), after = starItems(new)
        let m = activeMember
        var tripCredits = credits[activeTripId] ?? [:]
        var changed = false
        for key in before.keys where after[key] == nil {
            if tripCredits.removeValue(forKey: key) != nil { changed = true }
        }
        if let m {
            let day = Self.dayKey(now())
            for (key, value) in after where before[key] == nil && tripCredits[key] == nil {
                tripCredits[key] = Credit(memberId: m.id, day: day, stars: value)
                changed = true
            }
        }
        if changed { credits[activeTripId] = tripCredits }

        let s = after.values.reduce(0, +)
        let delta = s - lastStars
        lastStars = s
        let lv = level
        if lv.number > lastLevel {
            celebrateToken += 1
            toast = Toast(text: "🎉 \(t("Nivå", "Level")) \(lv.number): \(lv.name)!")
        } else if delta > 0 {
            toast = Toast(text: "+\(delta) ⭐ \(m?.avatar ?? "")")
            if delta >= 3 { celebrateToken += 1 }
        }
        lastLevel = lv.number
    }

    private static func load<T: Decodable>(_ type: T.Type, key: String, from d: UserDefaults) -> T? {
        guard let data = d.data(forKey: key) else { return nil }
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
        progress = Self.load(Progress.self, key: "progress.\(id)", from: defaults) ?? Progress()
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
        progress.journal.insert(JournalEntry(id: UUID().uuidString, date: journalDate(now()), country: country, mood: mood, text: text), at: 0)
    }
    /// The date format used in the journal (and the trip summary).
    func journalDate(_ date: Date) -> String {
        let f = DateFormatter(); f.locale = Lang.locale; f.dateFormat = Lang.isEnglish ? "EEEE d MMMM" : "EEEE d. MMMM"
        return f.string(from: date)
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

    /// Total stars for the active trip. Same items as the credits, so the two always agree.
    var stars: Int { starItems(progress).values.reduce(0, +) }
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

/// Every star-earning item in a trip's progress, with its stars. The single
/// definition of how stars are counted: GameStore.stars is the sum, and each
/// key is credited to the player who earned it.
func starItems(_ p: Progress) -> [String: Int] {
    var items: [String: Int] = [:]
    for (cardId, cells) in p.bingo {
        let marked = Set(cells)
        for c in marked { items["b:\(c)"] = 1 }
        func full(_ line: [Int]) -> Bool { line.allSatisfy { marked.contains("\(cardId)-\($0)") } }
        for (i, l) in Bingo.rows.enumerated() where full(l) { items["bb:\(cardId):r\(i)"] = 3 }
        for (i, l) in Bingo.cols.enumerated() where full(l) { items["bb:\(cardId):c\(i)"] = 3 }
        for (i, l) in Bingo.diagonals.enumerated() where full(l) { items["bb:\(cardId):d\(i)"] = 5 }
        if Bingo.score(cardId: cardId, marked: marked).fullBoard { items["bb:\(cardId):full"] = 15 }
    }
    for (id, ok) in p.quiz where ok { items["q:\(id)"] = 2 }
    for c in p.countries { items["c:\(c)"] = 3 }
    for m in p.missions { items["m:\(m)"] = 5 }
    for pl in p.plates { items["pl:\(pl)"] = 2 }
    for j in p.journal { items["j:\(j.id)"] = 3 }
    for f in p.flags { items["f:\(f)"] = 2 }
    for a in p.achievements { items["a:\(a)"] = 4 }
    for k in p.taste.keys { items["t:\(k)"] = 2 }
    for ph in p.photos { items["ph:\(ph.taskId)"] = 3 }
    for pa in p.pauses { items["pa:\(pa)"] = 3 }
    return items
}
