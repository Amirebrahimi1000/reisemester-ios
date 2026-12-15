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
    a > b ? t("🏆 Spiller 1 vant!", "🏆 Player 1 wins!") : b > a ? t("🏆 Spiller 2 vant!", "🏆 Player 2 wins!") : t("Uavgjort! 🤝", "It's a tie! 🤝")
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
            Button(t("👤  Alene", "👤  Solo")) { onPick(1) }.buttonStyle(SignButtonStyle())
            Button(t("👥  To spillere", "👥  Two players")) { onPick(2) }.buttonStyle(SignButtonStyle(tint: Theme.sign, foreground: Theme.alpineDeep))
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
            Button(t("🔁 Spill igjen", "🔁 Play again"), action: again).buttonStyle(SignButtonStyle())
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
        Entry(id: "lydquiz", emoji: "🎧", title: t("Lydquiz", "Audio quiz"), sub: t("Spørsmål leses høyt – ingen trenger å se på skjermen", "Questions are read aloud – nobody needs to look at the screen"), achievement: nil, view: AnyView(AudioQuizView())),
        Entry(id: "flagg", emoji: "🚩", title: t("Gjett landet", "Guess the country"), sub: t("Hvilket flagg er dette?", "Whose flag is this?"), achievement: nil, view: AnyView(FlagsGame())),
        Entry(id: "hovedstad", emoji: "🏛️", title: t("Hovedstad-spillet", "Capital game"), sub: t("Hvilken by er hovedstaden?", "Which city is the capital?"), achievement: "hovedstad", view: AnyView(CapitalGame())),
        Entry(id: "husk", emoji: "🧠", title: t("Husk-spillet", "Memory game"), sub: t("Finn parene", "Find the pairs"), achievement: "husk-lett", view: AnyView(MemoryGame())),
        Entry(id: "reaksjon", emoji: "⚡", title: t("Reaksjonstest", "Reaction test"), sub: t("Trykk når det blir grønt", "Tap when it turns green"), achievement: "reaksjon", view: AnyView(ReactionGame())),
        Entry(id: "avstand", emoji: "📏", title: t("Gjett avstanden", "Guess the distance"), sub: t("Hvor høyt? Hvor langt?", "How high? How far?"), achievement: "avstand", view: AnyView(DistanceGame())),
        Entry(id: "skiltmatte", emoji: "🔢", title: t("Skilt-matte", "Plate maths"), sub: t("Regn ut bilskiltet", "Solve the number plate"), achievement: "skiltmatte", view: AnyView(PlateMathGame())),
        Entry(id: "anagram", emoji: "🔀", title: t("Vri på ordet", "Word scramble"), sub: t("Stokkede bokstaver", "Mixed-up letters"), achievement: "anagram", view: AnyView(AnagramGame())),
        Entry(id: "ordsok", emoji: "🔤", title: t("Ordsøk", "Word search"), sub: t("Finn ordene i brettet", "Find the words in the grid"), achievement: "ordsok", view: AnyView(WordSearchGame())),
        Entry(id: "reiserute", emoji: "🗺️", title: t("Reiseruta", "The route"), sub: t("Landene i riktig rekkefølge", "Countries in the right order"), achievement: "reiserute", view: AnyView(RouteOrderGame())),
    ]}

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                Text(t("Spill alene eller to og to. Første gang du klarer et spill, får du 4 ⭐!", "Play solo or in pairs. The first time you beat a game, you get 4 ⭐!"))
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
        .navigationTitle(t("Spill", "Games"))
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
                    BackChip(label: t("Antall spillere", "Number of players")) { players = nil }
                    if finished {
                        ResultCard(message: players == 1 ? t("Du fikk \(a) av \(total ?? 0) riktige!", "You got \(a) out of \(total ?? 0) right!") : t("Spiller 1: \(a) – Spiller 2: \(b)", "Player 1: \(a) – Player 2: \(b)") + "\n\(winnerText(a, b))") { start(players ?? 1) }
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
        if players == 1 { return rounds1P != nil ? t("Spørsmål \(turn + 1)/\(rounds1P!) · Riktige: \(a)", "Question \(turn + 1)/\(rounds1P!) · Correct: \(a)") : status1P() }
        return t("Runde \(turn + 1)/\(rounds2P) · Tur: Spiller \(activePlayer) · S1 \(a) – S2 \(b)", "Round \(turn + 1)/\(rounds2P) · Turn: Player \(activePlayer) · P1 \(a) – P2 \(b)")
    }
    private var nextLabel: String {
        if let tot = total, turn + 1 >= tot { return t("Se resultat 🏁", "See result 🏁") }
        return t("Neste →", "Next →")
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
            title: t("Gjett landet", "Guess the country"), emoji: "🚩",
            desc: t("Hvilket land hører flagget til? Alene: samle stjerner. To spillere: dere bytter på – flest riktige av 8 vinner.", "Which country does the flag belong to? Solo: collect stars. Two players: take turns – most right out of 8 wins."),
            make: { n in
                let pool = AppData.plates
                let seen = n == 1 ? store.progress.flags : []
                let unseen = pool.filter { !seen.contains($0.code) }
                let correct = (unseen.isEmpty ? pool : unseen).randomElement()!
                let options = ([correct] + pool.filter { $0.code != correct.code }.shuffled().prefix(3)).shuffled()
                return ChoiceRound(
                    header: correct.flag, style: .flag,
                    options: options.map(\.country), correct: options.firstIndex { $0.code == correct.code }!,
                    good: t("✅ Riktig! Bilskilt-koden er «\(correct.code)» – se om du finner en slik bil også!", "✅ Correct! The number plate code is “\(correct.code)” – see if you can spot a car like that too!"),
                    bad: t("💡 Dette var flagget til \(correct.country). Bilskilt-koden er «\(correct.code)» – se om du finner en slik bil også!", "💡 That was the flag of \(correct.country). The number plate code is “\(correct.code)” – see if you can spot a car like that too!"),
                    id: correct.code)
            },
            onAnswer: { r, ok in store.guessFlag(r.id, correct: ok) },
            status1P: { t("Gjettet riktig på \(store.progress.flags.count) av \(AppData.plates.count) flagg.", "Guessed \(store.progress.flags.count) of \(AppData.plates.count) flags right.") })
    }
}

struct CapitalGame: View {
    @Environment(GameStore.self) private var store
    var body: some View {
        ChoiceGame(
            title: t("Hovedstad-spillet", "Capital game"), emoji: "🏛️",
            desc: t("Hvilken by er hovedstaden? Alene: samle stjerner. To spillere: dere bytter på – flest riktige av 8 vinner.", "Which city is the capital? Solo: collect stars. Two players: take turns – most right out of 8 wins."),
            make: { _ in
                let countries = store.routeCountries
                guard let c = countries.randomElement() else {
                    return ChoiceRound(header: "🏛️", style: .text, options: ["–"], correct: 0, good: "", bad: "")
                }
                let wrong = Array(countries.map(\.capital).filter { $0 != c.capital }.shuffled().prefix(3))
                let options = ([c.capital] + wrong).shuffled()
                return ChoiceRound(
                    header: c.flag, style: .text, question: t("Hva er hovedstaden i \(c.name)?", "What is the capital of \(c.name)?"),
                    options: options, correct: options.firstIndex(of: c.capital)!,
                    good: t("✅ Riktig! Hovedstaden i \(c.name) er \(c.capital).", "✅ Correct! The capital of \(c.name) is \(c.capital)."),
                    bad: t("💡 Hovedstaden i \(c.name) er \(c.capital).", "💡 The capital of \(c.name) is \(c.capital)."))
            },
            onAnswer: { _, ok in if ok { store.unlockAchievement("hovedstad") } },
            status1P: { t("Velg hovedstaden – riktig svar gir 4 ⭐ første gang.", "Pick the capital – a right answer gives 4 ⭐ the first time.") })
    }
}

struct PlateMathGame: View {
    @Environment(GameStore.self) private var store
    var body: some View {
        ChoiceGame(
            title: t("Skilt-matte", "Plate maths"), emoji: "🔢",
            desc: t("Regn ut tallene på «bilskiltet»! Alene: hvor mange klarer du? To spillere: dere bytter på – flest riktige vinner.", "Solve the numbers on the “number plate”! Solo: how many can you get? Two players: take turns – most right wins."),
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
                    good: t("✅ Riktig! Svaret er \(ans).", "✅ Correct! The answer is \(ans)."), bad: t("💡 Svaret er \(ans).", "💡 The answer is \(ans)."))
            },
            onFinish1P: { store.unlockAchievement("skiltmatte") })
    }
}
