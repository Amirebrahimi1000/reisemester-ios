import SwiftUI

enum Medal: String {
    case bronze, silver, gold
    var emoji: String { self == .bronze ? "🥉" : self == .silver ? "🥈" : "🥇" }
}

struct BadgeDef: Identifiable {
    let emoji: String
    /// Stable Norwegian name, used for id and the stored "seen" keys. Never translate.
    let name: String
    /// Name shown to the player, in the chosen language.
    let title: String
    let done: Bool
    let hint: String
    var progress: (cur: Int, max: Int)? = nil
    var tier: Medal? = nil
    var id: String { name }
    /// Tier-aware, so bronze to silver counts as new.
    var key: String { tier.map { "\(name):\($0.rawValue)" } ?? name }
}

extension GameStore {
    private static let gameAchievements = ["reaksjon", "skiltmatte", "anagram", "avstand", "reiserute", "ordsok", "hovedstad", "husk-lett", "husk-vanskelig"]

    var bingoLines: Int {
        cards.reduce(0) { n, c in
            let s = Bingo.score(cardId: c.id, marked: marked(c.id))
            return n + s.rows + s.cols + s.diagonals
        }
    }

    var badges: [BadgeDef] {
        func tiered(_ emoji: String, _ name: String, _ title: String, _ value: Int, _ t: (Int, Int, Int), _ unit: String) -> BadgeDef {
            let tier: Medal? = value >= t.2 ? .gold : value >= t.1 ? .silver : value >= t.0 ? .bronze : nil
            let next: Int? = value < t.0 ? t.0 : value < t.1 ? t.1 : value < t.2 ? t.2 : nil
            return BadgeDef(emoji: emoji, name: name, title: title, done: value >= t.0,
                            hint: next.map { "\(value)/\($0) \(unit)" } ?? Lang.tr("Gull! \(value) \(unit) 🏆", "Gold! \(value) \(unit) 🏆"),
                            progress: (min(value, t.2), t.2), tier: tier)
        }
        func goal(_ emoji: String, _ name: String, _ title: String, _ cur: Int, _ max: Int, _ hint: String) -> BadgeDef {
            let done = max > 0 && cur >= max
            return BadgeDef(emoji: emoji, name: name, title: title, done: done, hint: done ? Lang.tr("Klart! ✓", "Done! ✓") : "\(cur)/\(max) · \(hint)", progress: (cur, Swift.max(max, 1)))
        }
        let p = progress
        let lines = bingoLines
        let cardsDone = cards.filter { (p.bingo[$0.id]?.count ?? 0) == $0.items.count }.count
        let codes = Set(routeCountries.map(\.plate))
        let routePlates = AppData.plates.filter { codes.contains($0.code) }
        let gotPlates = routePlates.filter { p.plates.contains($0.code) }.count
        let games = Self.gameAchievements.filter { p.achievements.contains($0) }.count
        return [
            BadgeDef(emoji: "🌟", name: "God start", title: t("God start", "Good start"), done: stars >= 1, hint: t("Få din første stjerne", "Get your first star")),
            BadgeDef(emoji: "🧭", name: "På vei", title: t("På vei", "On the way"), done: !p.countries.isEmpty, hint: t("Besøk ditt første land", "Visit your first country")),
            BadgeDef(emoji: "✨", name: "Første linje", title: t("Første linje", "First line"), done: lines >= 1, hint: t("Fullfør én bingolinje", "Complete one bingo line")),
            tiered("❓", "Quizmester", t("Quizmester", "Quiz master"), quizCorrect, (10, 25, 50), t("riktige", "correct")),
            tiered("🚩", "Flaggekspert", t("Flaggekspert", "Flag expert"), p.flags.count, (5, 12, 20), t("flagg", "flags")),
            tiered("📐", "Linjejeger", t("Linjejeger", "Line hunter"), lines, (3, 10, 25), t("linjer", "lines")),
            tiered("📔", "Dagbokskribent", t("Dagbokskribent", "Diary writer"), p.journal.count, (1, 3, 7), t("sider", "pages")),
            tiered("🎮", "Spillmester", t("Spillmester", "Game master"), games, (3, 6, 9), t("spill", "games")),
            goal("🌍", "Grensekrysser", t("Grensekrysser", "Border crosser"), p.countries.count, routeCountries.count, t("Besøk alle land", "Visit every country")),
            goal("🧩", "Bingomester", t("Bingomester", "Bingo master"), cardsDone, cards.count, t("Fullfør alle bingokort", "Complete all bingo cards")),
            goal("🚗", "Skiltsamler", t("Skiltsamler", "Plate collector"), gotPlates, routePlates.count, t("Samle rute-skilt", "Collect the route's plates")),
            goal("🏖️", "Framme!", t("Framme!", "We're there!"), min(stars, goalStars), goalStars, t("Kjør helt fram", "Go all the way")),
        ]
    }

    private var seenKey: String { "badgesSeen.\(activeTripId)" }
    var seenBadges: Set<String> { Set(UserDefaults.standard.stringArray(forKey: seenKey) ?? []) }
    func markBadgesSeen(_ keys: [String]) { UserDefaults.standard.set(Array(seenBadges.union(keys)), forKey: seenKey) }
    var hasNewBadges: Bool { badges.filter(\.done).contains { !seenBadges.contains($0.key) } }
}

struct BadgesView: View {
    @Environment(GameStore.self) private var store
    @State private var fresh: Set<String> = []
    @State private var showDiploma = false

    var body: some View {
        let badges = store.badges
        let earned = badges.filter(\.done)
        ScrollView {
            VStack(spacing: 14) {
                Button { showDiploma = true } label: {
                    HStack(spacing: 14) {
                        Image(systemName: "graduationcap.fill").font(.title2).foregroundStyle(Theme.alpineDeep)
                            .frame(width: 48, height: 48).background(Theme.sign, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        VStack(alignment: .leading) { Text(t("Reisediplom", "Travel diploma")).font(.headline); Text(t("Se og del diplomet ditt", "See and share your diploma")).font(.subheadline).foregroundStyle(Theme.muted) }
                        Spacer()
                        Image(systemName: "chevron.right").font(.footnote.weight(.bold)).foregroundStyle(Theme.muted)
                    }.foregroundStyle(Theme.ink).padding(14).signCard()
                }.buttonStyle(.plain)

                Text(t("🏅 \(earned.count) av \(badges.count) merker", "🏅 \(earned.count) of \(badges.count) badges")).font(.headline).foregroundStyle(Theme.ink)
                    .frame(maxWidth: .infinity, alignment: .leading)

                LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
                    ForEach(badges) { b in tile(b) }
                }
            }.padding(20)
        }
        .screenBackground().navigationTitle(t("Merker", "Badges"))
        .toolbar { ToolbarItem(placement: .topBarTrailing) { StarBadge(count: store.stars) } }
        .sheet(isPresented: $showDiploma) { DiplomaSheet() }
        .onAppear {
            let keys = store.badges.filter(\.done).map(\.key)
            fresh = Set(keys).subtracting(store.seenBadges)
            store.markBadgesSeen(keys)
        }
        .sensoryFeedback(.success, trigger: fresh.count)
    }

    private func tile(_ b: BadgeDef) -> some View {
        let isNew = fresh.contains(b.key)
        return VStack(spacing: 6) {
            ZStack(alignment: .bottomTrailing) {
                Text(b.emoji).font(.system(size: 42)).grayscale(b.done ? 0 : 1).opacity(b.done ? 1 : 0.35)
                if let t = b.tier { Text(t.emoji).font(.title3).offset(x: 12, y: 6) }
            }
            Text(b.title).font(.subheadline.weight(.heavy)).multilineTextAlignment(.center)
            if let pr = b.progress, pr.cur < pr.max {
                ProgressView(value: Double(pr.cur), total: Double(pr.max)).tint(Theme.sign)
            }
            Text(b.hint).font(.caption).foregroundStyle(Theme.muted).multilineTextAlignment(.center)
        }
        .foregroundStyle(Theme.ink)
        .frame(maxWidth: .infinity).padding(12)
        .signCard(fill: b.done ? Theme.sign.opacity(0.25) : Theme.surface)
        .overlay(alignment: .topTrailing) {
            if isNew {
                Text(t("Nytt!", "New!")).font(.caption2.weight(.heavy)).foregroundStyle(.white)
                    .padding(.horizontal, 8).padding(.vertical, 3).background(Theme.bad, in: Capsule()).offset(x: 6, y: -6)
            }
        }
    }
}

// MARK: - Diploma

struct DiplomaData {
    var name: String
    var rankEmoji: String
    var rankTitle: String
    var from: String
    var to: String
    var stats: [(String, String)]
    var stamps: [Country]
    var medals: [String]
    var date: String
}

extension GameStore {
    var diploma: DiplomaData {
        let ranks: [(Double, String, String)] = [(1.0, Lang.tr("Storreisende", "Globetrotter"), "👑"), (0.75, Lang.tr("Reisemester", "Travel Master"), "🚗"), (0.5, Lang.tr("Eventyrer", "Adventurer"), "🗺️"), (0.25, Lang.tr("Oppdager", "Explorer"), "🧭"), (0, Lang.tr("Reisenybegynner", "Beginner traveller"), "🌱")]
        let ratio = goalStars > 0 ? Double(stars) / Double(goalStars) : 0
        let rank = ranks.first { ratio >= $0.0 } ?? ranks.last!
        let visited = routeCountries.filter { progress.countries.contains($0.id) }
        let t = activeTrip
        let km = Int(haversineKm(t.from.lat, t.from.lon, t.to.lat, t.to.lon).rounded())
        let loc = Lang.locale
        let f = DateFormatter(); f.locale = loc; f.dateFormat = Lang.isEnglish ? "d MMMM yyyy" : "d. MMMM yyyy"
        return DiplomaData(
            name: playerName.isEmpty ? Lang.tr("Reisende", "Traveller") : playerName, rankEmoji: rank.2, rankTitle: rank.1,
            from: t.from.name, to: t.to.name,
            stats: [("\(visited.count)", Lang.tr("land besøkt", "countries visited")), ("\(stars)", Lang.tr("stjerner", "stars")), ("\(bingoLines)", Lang.tr("bingolinjer", "bingo lines")),
                    ("\(progress.journal.count)", Lang.tr("dagboksider", "diary pages")), (km.formatted(.number.locale(loc)), Lang.tr("km luftlinje", "km as the crow flies"))],
            stamps: visited,
            medals: badges.filter(\.done).map { $0.emoji + ($0.tier?.emoji ?? "") },
            date: f.string(from: Date()))
    }
}

struct DiplomaCard: View {
    let d: DiplomaData
    private let navy = Color(red: 0.12, green: 0.31, blue: 0.47)
    private let ink = Color(red: 0.114, green: 0.169, blue: 0.227)
    private let gold = Color(red: 0.95, green: 0.72, blue: 0.02)

    var body: some View {
        VStack(spacing: 10) {
            Text("🎓").font(.system(size: 46))
            Text(t("Reisediplom", "Travel diploma")).font(.system(size: 32, weight: .heavy, design: .serif)).foregroundStyle(navy)
            Text("\(d.rankEmoji) \(d.rankTitle)").font(.headline).foregroundStyle(ink)
            Text(d.name).font(.system(size: 36, weight: .heavy, design: .rounded)).foregroundStyle(ink).minimumScaleFactor(0.5).lineLimit(1)
            Text(t("har vært på reise fra 🏁 \(d.from) til 🏖️ \(d.to)!", "has been on a journey from 🏁 \(d.from) to 🏖️ \(d.to)!")).font(.subheadline).foregroundStyle(ink).multilineTextAlignment(.center)
            HStack(alignment: .top, spacing: 8) {
                ForEach(d.stats.indices, id: \.self) { i in
                    VStack(spacing: 2) {
                        Text(d.stats[i].0).font(.headline.weight(.heavy)).foregroundStyle(navy).minimumScaleFactor(0.6).lineLimit(1)
                        Text(d.stats[i].1).font(.system(size: 9, weight: .semibold)).foregroundStyle(ink.opacity(0.7)).multilineTextAlignment(.center)
                    }.frame(maxWidth: .infinity)
                }
            }.padding(.vertical, 10).background(gold.opacity(0.25), in: RoundedRectangle(cornerRadius: 12))
            if !d.stamps.isEmpty {
                VStack(spacing: 8) {
                    ForEach(Array(stride(from: 0, to: d.stamps.count, by: 4)), id: \.self) { s in
                        HStack(spacing: 8) {
                            ForEach(Array(d.stamps[s..<min(s + 4, d.stamps.count)].enumerated()), id: \.offset) { i, c in
                                VStack(spacing: 0) {
                                    Text(c.flag).font(.title2)
                                    Text(c.name).font(.system(size: 9, weight: .bold)).foregroundStyle(navy).lineLimit(1).minimumScaleFactor(0.6)
                                }
                                .padding(6).frame(width: 70)
                                .overlay(RoundedRectangle(cornerRadius: 6).strokeBorder(navy.opacity(0.7), style: StrokeStyle(lineWidth: 2, dash: [4, 2])))
                                .rotationEffect(.degrees(Double((s + i) % 3 - 1) * 4))
                            }
                        }
                    }
                }
            }
            if !d.medals.isEmpty {
                Text(d.medals.joined(separator: " ")).font(.title3).multilineTextAlignment(.center)
            }
            Text(d.date).font(.caption).foregroundStyle(ink.opacity(0.7))
        }
        .padding(22)
        .background(Color(red: 0.957, green: 0.922, blue: 0.851))
        .overlay(RoundedRectangle(cornerRadius: 18).strokeBorder(gold, lineWidth: 6).padding(4))
        .overlay(RoundedRectangle(cornerRadius: 22).strokeBorder(navy, lineWidth: 3))
        .clipShape(RoundedRectangle(cornerRadius: 22))
    }
}

struct DiplomaSheet: View {
    @Environment(GameStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State private var image: Image?

    var body: some View {
        let data = store.diploma
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    DiplomaCard(d: data).frame(maxWidth: 400)
                    if let image {
                        ShareLink(item: image, preview: SharePreview(t("Reisediplom – \(data.name)", "Travel diploma – \(data.name)"), image: image)) {
                            Label(t("Del diplomet", "Share the diploma"), systemImage: "square.and.arrow.up").font(.headline.weight(.bold))
                                .frame(maxWidth: .infinity).padding(.vertical, 16)
                                .foregroundStyle(.white).background(Theme.alpineDeep, in: RoundedRectangle(cornerRadius: Theme.radius, style: .continuous))
                        }
                    }
                }.padding(20)
            }
            .screenBackground()
            .navigationTitle(t("Diplom", "Diploma")).navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button(t("Lukk", "Close")) { dismiss() } } }
            .onAppear {
                let r = ImageRenderer(content: DiplomaCard(d: data).frame(width: 380))
                r.scale = 3
                if let ui = r.uiImage { image = Image(uiImage: ui) }
            }
        }
    }
}
