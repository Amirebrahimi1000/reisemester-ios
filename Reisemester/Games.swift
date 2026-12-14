import SwiftUI

// MARK: - Shared pieces

extension View {
    func gamePage(_ title: String) -> some View {
        self.screenBackground()
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
    }
}

func winnerText(_ a: Int, _ b: Int) -> String {
    a > b ? "🏆 Spiller 1 vant!" : b > a ? "🏆 Spiller 2 vant!" : "Uavgjort! 🤝"
}

struct ModePickerView: View {
    let emoji: String
    let title: String
    let desc: String
    let onPick: (Int) -> Void
    var body: some View {
        VStack(spacing: 14) {
            Text(emoji).font(.system(size: 60))
            Text(title).font(.title2.weight(.heavy)).multilineTextAlignment(.center)
            Text(desc).font(.subheadline).foregroundStyle(Theme.muted).multilineTextAlignment(.center)
            Button("👤  Alene") { onPick(1) }.buttonStyle(SignButtonStyle())
            Button("👥  To spillere") { onPick(2) }.buttonStyle(SignButtonStyle(tint: Theme.sign, foreground: Theme.alpineDeep))
        }
        .foregroundStyle(Theme.ink)
        .padding(20).frame(maxWidth: .infinity).signCard()
    }
}

struct BackChip: View {
    let label: String
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            Label(label, systemImage: "chevron.left").font(.subheadline.weight(.bold))
        }
        .foregroundStyle(Theme.alpine)
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

struct FactBox: View {
    let text: Text
    var body: some View {
        text.font(.subheadline).foregroundStyle(Theme.ink)
            .frame(maxWidth: .infinity, alignment: .leading).padding(12)
            .background(Theme.sign.opacity(0.3), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
    }
}

struct ResultCard: View {
    let message: String
    let again: () -> Void
    var body: some View {
        VStack(spacing: 12) {
            Text("🏁").font(.system(size: 50))
            Text(message).font(.title3.weight(.heavy)).multilineTextAlignment(.center)
            Button("🔁 Spill igjen", action: again).buttonStyle(SignButtonStyle())
        }
        .foregroundStyle(Theme.ink).padding(20).frame(maxWidth: .infinity).signCard()
    }
}

struct OptionButton: View {
    let text: String
    let state: State
    let action: () -> Void
    enum State { case idle, correct, wrong, dim }
    var body: some View {
        Button(action: action) {
            Text(text).font(.headline).multilineTextAlignment(.center)
                .frame(maxWidth: .infinity).padding(.vertical, 14).padding(.horizontal, 8)
                .foregroundStyle(state == .correct || state == .wrong ? .white : Theme.ink)
                .background(fill, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).strokeBorder(Theme.outline, lineWidth: 2))
                .opacity(state == .dim ? 0.45 : 1)
        }
        .buttonStyle(.plain)
        .animation(.snappy, value: state)
    }
    private var fill: Color {
        switch state {
        case .correct: Theme.good
        case .wrong: Theme.bad
        default: Theme.surface
        }
    }
}

// MARK: - Game list

struct GamesView: View {
    @Environment(GameStore.self) private var store

    private struct Entry: Identifiable {
        let id: String; let emoji: String; let title: String; let sub: String; let achievement: String?
        let view: AnyView
    }

    private var entries: [Entry] {[
        Entry(id: "flagg", emoji: "🚩", title: "Gjett landet", sub: "Hvilket flagg er dette?", achievement: nil, view: AnyView(FlagsGame())),
        Entry(id: "hovedstad", emoji: "🏛️", title: "Hovedstad-spillet", sub: "Hvilken by er hovedstaden?", achievement: "hovedstad", view: AnyView(CapitalGame())),
        Entry(id: "husk", emoji: "🧠", title: "Husk-spillet", sub: "Finn parene", achievement: "husk-lett", view: AnyView(MemoryGame())),
        Entry(id: "reaksjon", emoji: "⚡", title: "Reaksjonstest", sub: "Trykk når det blir grønt", achievement: "reaksjon", view: AnyView(ReactionGame())),
        Entry(id: "avstand", emoji: "📏", title: "Gjett avstanden", sub: "Hvor høyt? Hvor langt?", achievement: "avstand", view: AnyView(DistanceGame())),
        Entry(id: "skiltmatte", emoji: "🔢", title: "Skilt-matte", sub: "Regn ut bilskiltet", achievement: "skiltmatte", view: AnyView(PlateMathGame())),
        Entry(id: "anagram", emoji: "🔀", title: "Vri på ordet", sub: "Stokkede bokstaver", achievement: "anagram", view: AnyView(AnagramGame())),
        Entry(id: "ordsok", emoji: "🔤", title: "Ordsøk", sub: "Finn ordene i brettet", achievement: "ordsok", view: AnyView(WordSearchGame())),
        Entry(id: "reiserute", emoji: "🗺️", title: "Reiseruta", sub: "Landene i riktig rekkefølge", achievement: "reiserute", view: AnyView(RouteOrderGame())),
    ]}

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                Text("Spill alene eller to og to. Første gang du klarer et spill, får du 4 ⭐!")
                    .font(.subheadline).foregroundStyle(Theme.muted).frame(maxWidth: .infinity, alignment: .leading)
                ForEach(entries) { e in
                    NavigationLink { e.view } label: {
                        HStack(spacing: 14) {
                            Text(e.emoji).font(.title)
                                .frame(width: 52, height: 52)
                                .background(Theme.sign, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                            VStack(alignment: .leading, spacing: 2) {
                                Text(e.title).font(.headline)
                                Text(e.sub).font(.subheadline).foregroundStyle(Theme.muted)
                            }
                            Spacer()
                            if let a = e.achievement, store.progress.achievements.contains(a) {
                                Image(systemName: "checkmark.circle.fill").foregroundStyle(Theme.good).font(.title3)
                            } else if e.id == "flagg" {
                                Text("\(store.progress.flags.count)/\(AppData.plates.count)").font(.subheadline.weight(.bold)).foregroundStyle(Theme.muted)
                            }
                            Image(systemName: "chevron.right").font(.footnote.weight(.bold)).foregroundStyle(Theme.muted)
                        }
                        .foregroundStyle(Theme.ink).padding(14).signCard()
                    }
                    .buttonStyle(.plain)
                }
            }.padding(20)
        }
        .screenBackground()
        .navigationTitle("Spill")
        .toolbar { ToolbarItem(placement: .topBarTrailing) { StarBadge(count: store.stars) } }
    }
}

// MARK: - Generic multiple-choice game (1 or 2 players)

struct ChoiceRound {
    enum Style { case flag, plate, text }
    var header: String
    var style: Style
    var question: String = ""
    var options: [String]
    var correct: Int
    var good: String
    var bad: String
    var id: String = ""
}

struct ChoiceGame: View {
    let title: String
    let emoji: String
    let desc: String
    var rounds1P: Int? = nil
    var rounds2P: Int = 8
    let make: (Int) -> ChoiceRound
    var onAnswer: (ChoiceRound, Bool) -> Void = { _, _ in }
    var onFinish1P: () -> Void = {}
    var status1P: () -> String = { "" }

    @State private var players: Int?
    @State private var round: ChoiceRound?
    @State private var picked: Int?
    @State private var turn = 0
    @State private var a = 0
    @State private var b = 0
    @State private var finished = false

    private var total: Int? { players == 1 ? rounds1P : rounds2P }
    private var activePlayer: Int { turn % 2 == 0 ? 1 : 2 }

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                if players == nil {
                    ModePickerView(emoji: emoji, title: title, desc: desc, onPick: start)
                } else {
                    BackChip(label: "Antall spillere") { players = nil }
                    if finished {
                        ResultCard(message: players == 1 ? "Du fikk \(a) av \(total ?? 0) riktige!" : "Spiller 1: \(a) – Spiller 2: \(b)\n\(winnerText(a, b))") { start(players ?? 1) }
                    } else if let round {
                        card(round)
                    }
                }
            }.padding(20)
        }
        .gamePage(title)
        .sensoryFeedback(trigger: picked) { _, new in
            guard let new else { return nil }
            return new == round?.correct ? .success : .error
        }
    }

    private func card(_ r: ChoiceRound) -> some View {
        let revealed = picked != nil
        return VStack(spacing: 14) {
            Text(statusLine).font(.subheadline).foregroundStyle(Theme.muted).multilineTextAlignment(.center)
            switch r.style {
            case .flag: Text(r.header).font(.system(size: 110))
            case .plate:
                Text(r.header).font(.system(size: 34, weight: .heavy, design: .rounded)).foregroundStyle(.black)
                    .padding(.horizontal, 22).padding(.vertical, 12).background(.white, in: RoundedRectangle(cornerRadius: 10))
                    .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(.black, lineWidth: 3))
            case .text: Text(r.header).font(.system(size: 44))
            }
            if !r.question.isEmpty { Text(r.question).font(.title3.weight(.bold)).multilineTextAlignment(.center) }
            VStack(spacing: 10) {
                ForEach(r.options.indices, id: \.self) { i in
                    OptionButton(text: r.options[i], state: optionState(i, r)) { answer(i, r) }.disabled(revealed)
                }
            }
            if let p = picked {
                FactBox(text: Text(p == r.correct ? r.good : r.bad))
                Button(nextLabel) { next() }.buttonStyle(SignButtonStyle())
            }
        }
        .foregroundStyle(Theme.ink).padding(18).signCard()
    }

    private var statusLine: String {
        if players == 1 { return rounds1P != nil ? "Spørsmål \(turn + 1)/\(rounds1P!) · Riktige: \(a)" : status1P() }
        return "Runde \(turn + 1)/\(rounds2P) · Tur: Spiller \(activePlayer) · S1 \(a) – S2 \(b)"
    }
    private var nextLabel: String {
        if let t = total, turn + 1 >= t { return "Se resultat 🏁" }
        return "Neste →"
    }
    private func optionState(_ i: Int, _ r: ChoiceRound) -> OptionButton.State {
        guard let p = picked else { return .idle }
        if i == r.correct { return .correct }
        return i == p ? .wrong : .dim
    }
    private func start(_ n: Int) {
        players = n; turn = 0; a = 0; b = 0; picked = nil; finished = false
        round = make(n)
    }
    private func answer(_ i: Int, _ r: ChoiceRound) {
        guard picked == nil else { return }
        picked = i
        let ok = i == r.correct
        if players == 1 { onAnswer(r, ok); if ok { a += 1 } }
        else if ok { if activePlayer == 1 { a += 1 } else { b += 1 } }
    }
    private func next() {
        let nt = turn + 1
        if let t = total, nt >= t {
            finished = true
            if players == 1 { onFinish1P() }
            return
        }
        turn = nt; picked = nil; round = make(players ?? 1)
    }
}

// MARK: - Flag, capital and plate-math games

struct FlagsGame: View {
    @Environment(GameStore.self) private var store
    var body: some View {
        ChoiceGame(
            title: "Gjett landet", emoji: "🚩",
            desc: "Hvilket land hører flagget til? Alene: samle stjerner. To spillere: dere bytter på – flest riktige av 8 vinner.",
            make: { n in
                let pool = AppData.plates
                let seen = n == 1 ? store.progress.flags : []
                let unseen = pool.filter { !seen.contains($0.code) }
                let correct = (unseen.isEmpty ? pool : unseen).randomElement()!
                let options = ([correct] + pool.filter { $0.code != correct.code }.shuffled().prefix(3)).shuffled()
                return ChoiceRound(
                    header: correct.flag, style: .flag,
                    options: options.map(\.country), correct: options.firstIndex { $0.code == correct.code }!,
                    good: "✅ Riktig! Bilskilt-koden er «\(correct.code)» – se om du finner en slik bil også!",
                    bad: "💡 Dette var flagget til \(correct.country). Bilskilt-koden er «\(correct.code)» – se om du finner en slik bil også!",
                    id: correct.code)
            },
            onAnswer: { r, ok in store.guessFlag(r.id, correct: ok) },
            status1P: { "Gjettet riktig på \(store.progress.flags.count) av \(AppData.plates.count) flagg." })
    }
}

struct CapitalGame: View {
    @Environment(GameStore.self) private var store
    var body: some View {
        ChoiceGame(
            title: "Hovedstad-spillet", emoji: "🏛️",
            desc: "Hvilken by er hovedstaden? Alene: samle stjerner. To spillere: dere bytter på – flest riktige av 8 vinner.",
            make: { _ in
                let countries = store.routeCountries
                guard let c = countries.randomElement() else {
                    return ChoiceRound(header: "🏛️", style: .text, options: ["–"], correct: 0, good: "", bad: "")
                }
                let wrong = Array(countries.map(\.capital).filter { $0 != c.capital }.shuffled().prefix(3))
                let options = ([c.capital] + wrong).shuffled()
                return ChoiceRound(
                    header: c.flag, style: .text, question: "Hva er hovedstaden i \(c.name)?",
                    options: options, correct: options.firstIndex(of: c.capital)!,
                    good: "✅ Riktig! Hovedstaden i \(c.name) er \(c.capital).",
                    bad: "💡 Hovedstaden i \(c.name) er \(c.capital).")
            },
            onAnswer: { _, ok in if ok { store.unlockAchievement("hovedstad") } },
            status1P: { "Velg hovedstaden – riktig svar gir 4 ⭐ første gang." })
    }
}

struct PlateMathGame: View {
    @Environment(GameStore.self) private var store
    var body: some View {
        ChoiceGame(
            title: "Skilt-matte", emoji: "🔢",
            desc: "Regn ut tallene på «bilskiltet»! Alene: hvor mange klarer du? To spillere: dere bytter på – flest riktige vinner.",
            rounds1P: 6, rounds2P: 6,
            make: { _ in
                let op = ["+", "−", "×"].randomElement()!
                var x = 0, y = 0, ans = 0
                switch op {
                case "×": x = Int.random(in: 2...11); y = Int.random(in: 2...11); ans = x * y
                case "+": x = Int.random(in: 5...49); y = Int.random(in: 5...49); ans = x + y
                default: x = Int.random(in: 20...79); y = Int.random(in: 1..<x); ans = x - y
                }
                var opts: Set<Int> = [ans]
                while opts.count < 4 {
                    let d = Int.random(in: -4...4)
                    let cand = ans + (d == 0 ? 5 : d)
                    if cand >= 0 { opts.insert(cand) }
                }
                let options = Array(opts).shuffled()
                return ChoiceRound(
                    header: "🚗 \(x) \(op) \(y) = ?", style: .plate,
                    options: options.map(String.init), correct: options.firstIndex(of: ans)!,
                    good: "✅ Riktig! Svaret er \(ans).", bad: "💡 Svaret er \(ans).")
            },
            onFinish1P: { store.unlockAchievement("skiltmatte") })
    }
}
