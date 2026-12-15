import SwiftUI

// MARK: - Memory

struct MemoryGame: View {
    @Environment(GameStore.self) private var store
    private static let deck = ["🚗", "🏔️", "⛴️", "🧀", "🍕", "🥖", "🍫", "🐄", "🌬️", "🏰", "🚩", "🍦",
                               "🌲", "🍇", "🛵", "🅿️", "⛽", "🗺️", "🚦", "🏖️", "🥨", "🧭", "☀️", "🌈"]
    private enum Level: String { case lett, vanskelig
        var pairs: Int { self == .lett ? 6 : 8 }
        var cols: Int { self == .lett ? 3 : 4 }
        var label: String { self == .lett ? t("Lett", "Easy") : t("Vanskelig", "Hard") }
    }
    @State private var players: Int?
    @State private var level: Level?
    @State private var cards: [String] = []
    @State private var flipped: [Int] = []
    @State private var matched: Set<Int> = []
    @State private var moves = 0
    @State private var busy = false
    @State private var current = 1
    @State private var a = 0
    @State private var b = 0

    private var won: Bool { !cards.isEmpty && matched.count == cards.count }

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                if players == nil {
                    ModePickerView(emoji: "🧠", title: t("Husk-spillet", "Memory game"),
                                   desc: t("Finn parene! Alene: klar hele brettet. To spillere: finner du et par, får du ett til. Flest par vinner.", "Find the pairs! Solo: clear the whole board. Two players: find a pair and you get another go. Most pairs wins.")) { players = $0 }
                } else if level == nil {
                    BackChip(label: t("Antall spillere", "Number of players")) { players = nil }
                    VStack(spacing: 12) {
                        Text("🧠").font(.system(size: 50))
                        Text(t("Velg vanskelighetsgrad", "Choose difficulty")).font(.headline)
                        ForEach([Level.lett, .vanskelig], id: \.self) { l in
                            let done = players == 1 && store.progress.achievements.contains("husk-\(l.rawValue)")
                            Button(t("\(l.label) (\(l.pairs) par)", "\(l.label) (\(l.pairs) pairs)") + (done ? " ✅" : "")) { start(l) }.buttonStyle(SignButtonStyle())
                        }
                    }.foregroundStyle(Theme.ink).padding(20).signCard()
                } else if let level {
                    BackChip(label: t("Nivåer", "Levels")) { self.level = nil }
                    board(level)
                }
            }.padding(20)
        }
        .gamePage(t("Husk-spillet", "Memory game"))
        .onChange(of: won) { _, w in
            if w, players == 1, let level { store.unlockAchievement("husk-\(level.rawValue)") }
        }
        .sensoryFeedback(.success, trigger: won)
    }

    private func board(_ l: Level) -> some View {
        VStack(spacing: 12) {
            Text(players == 1 ? t("Trekk: \(moves)", "Moves: \(moves)") : t("S1: \(a) – S2: \(b)", "P1: \(a) – P2: \(b)")).font(.headline)
            if players == 2 && !won { Text(t("Tur: Spiller \(current)", "Turn: Player \(current)") + (current == 1 ? " 🔵" : " 🔴")).font(.subheadline.weight(.bold)).foregroundStyle(Theme.alpine) }
            if won {
                Text(players == 1 ? t("🎉 Du klarte det på \(moves) trekk!", "🎉 You did it in \(moves) moves!") : "\(winnerText(a, b)) \(a)–\(b)")
                    .font(.headline).frame(maxWidth: .infinity).padding(12)
                    .background(Theme.sign.opacity(0.35), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            }
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10), count: l.cols), spacing: 10) {
                ForEach(cards.indices, id: \.self) { i in
                    let show = flipped.contains(i) || matched.contains(i)
                    Button { tap(i) } label: {
                        Text(show ? cards[i] : "❓").font(.system(size: 38))
                            .frame(maxWidth: .infinity).aspectRatio(1, contentMode: .fit)
                            .background(matched.contains(i) ? Theme.good.opacity(0.3) : show ? Theme.sign.opacity(0.4) : Theme.canvas,
                                        in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                            .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(Theme.outline, lineWidth: 2))
                            .rotation3DEffect(.degrees(show ? 0 : 180), axis: (0, 1, 0))
                    }
                    .buttonStyle(.plain)
                    .animation(.spring(duration: 0.35), value: show)
                }
            }
            Button(won ? t("🔁 Spill igjen", "🔁 Play again") : t("🔀 Stokk om på nytt", "🔀 Shuffle again")) { start(l) }.buttonStyle(SignButtonStyle())
        }
        .foregroundStyle(Theme.ink).padding(16).signCard()
    }

    private func start(_ l: Level) {
        level = l
        let chosen = Array(Self.deck.shuffled().prefix(l.pairs))
        cards = (chosen + chosen).shuffled()
        flipped = []; matched = []; moves = 0; busy = false; current = 1; a = 0; b = 0
    }

    private func tap(_ i: Int) {
        guard !busy, !flipped.contains(i), !matched.contains(i), flipped.count < 2 else { return }
        flipped.append(i)
        guard flipped.count == 2 else { return }
        moves += 1
        let (x, y) = (flipped[0], flipped[1])
        if cards[x] == cards[y] {
            matched.insert(x); matched.insert(y); flipped = []
            if players == 2 { if current == 1 { a += 1 } else { b += 1 } }
        } else {
            busy = true
            Task {
                try? await Task.sleep(for: .milliseconds(900))
                flipped = []; busy = false
                if players == 2 { current = current == 1 ? 2 : 1 }
            }
        }
    }
}

// MARK: - Reaction

struct ReactionGame: View {
    @Environment(GameStore.self) private var store
    private enum Phase { case ready, waiting, go, done }
    @State private var players: Int?
    @State private var phase: Phase = .ready
    @State private var result = ""
    @State private var best: Int?
    @State private var goTime = Date()
    @State private var timer: Task<Void, Never>?

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                if players == nil {
                    ModePickerView(emoji: "⚡", title: t("Reaksjonstest", "Reaction test"),
                                   desc: t("Trykk så fort du kan når skjermen blir grønn – men ikke for tidlig! To spillere: hvem er raskest?", "Tap as fast as you can when the screen turns green – but not too early! Two players: who is fastest?")) { players = $0 }
                } else {
                    BackChip(label: t("Antall spillere", "Number of players")) { timer?.cancel(); phase = .ready; players = nil }
                    if players == 1 { single } else { duel }
                }
            }.padding(20)
        }
        .gamePage(t("Reaksjonstest", "Reaction test"))
        .onDisappear { timer?.cancel() }
        .sensoryFeedback(.impact, trigger: phase)
    }

    private var zoneColor: Color { phase == .go ? Theme.good : phase == .waiting ? Theme.bad : Theme.alpineDeep }
    private var label: String {
        switch phase {
        case .ready: t("Trykk «Start»", "Tap “Start”")
        case .waiting: t("Vent … 🚦", "Wait … 🚦")
        case .go: t("TRYKK NÅ! ⚡", "TAP NOW! ⚡")
        case .done: result
        }
    }

    private var single: some View {
        VStack(spacing: 14) {
            Button { tap(1) } label: {
                Text(label).font(.system(size: 28, weight: .heavy, design: .rounded)).foregroundStyle(.white)
                    .multilineTextAlignment(.center).frame(maxWidth: .infinity, minHeight: 300)
                    .background(zoneColor, in: RoundedRectangle(cornerRadius: Theme.radius, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: Theme.radius, style: .continuous).strokeBorder(Theme.outline, lineWidth: 2))
            }.buttonStyle(.plain).disabled(phase == .ready || phase == .done)
            if let best { Text(t("Beste tid: \(best) ms", "Best time: \(best) ms")).font(.headline).foregroundStyle(Theme.ink) }
            if phase == .ready || phase == .done {
                Button(phase == .done ? t("🔁 En gang til", "🔁 One more time") : "Start") { arm() }.buttonStyle(SignButtonStyle())
            }
        }
    }

    private var duel: some View {
        VStack(spacing: 14) {
            VStack(spacing: 8) {
                half(2).rotationEffect(.degrees(180))
                half(1)
            }
            Text(phase == .done ? result : label).font(.headline).foregroundStyle(Theme.ink).frame(minHeight: 28)
            if phase == .ready || phase == .done {
                Button(phase == .done ? t("🔁 En gang til", "🔁 One more time") : t("Start duell", "Start duel")) { arm() }.buttonStyle(SignButtonStyle())
            }
        }
    }

    private func half(_ p: Int) -> some View {
        Button { tap(p) } label: {
            Text(t("Spiller \(p) 👆", "Player \(p) 👆")).font(.title2.weight(.heavy)).foregroundStyle(.white)
                .frame(maxWidth: .infinity, minHeight: 150)
                .background(zoneColor, in: RoundedRectangle(cornerRadius: Theme.radius, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: Theme.radius, style: .continuous).strokeBorder(Theme.outline, lineWidth: 2))
        }.buttonStyle(.plain).disabled(phase == .ready || phase == .done)
    }

    private func arm() {
        result = ""; phase = .waiting
        timer?.cancel()
        timer = Task {
            try? await Task.sleep(for: .milliseconds(Int.random(in: 1500...5000)))
            guard !Task.isCancelled else { return }
            goTime = Date(); phase = .go
        }
    }

    private func tap(_ p: Int) {
        if phase == .waiting {
            timer?.cancel(); phase = .done
            result = players == 2 ? t("For tidlig! 🏆 Spiller \(p == 1 ? 2 : 1) vinner!", "Too early! 🏆 Player \(p == 1 ? 2 : 1) wins!") : t("For tidlig! Vent på grønt. 🚦", "Too early! Wait for green. 🚦")
        } else if phase == .go {
            if players == 1 {
                let ms = Int(Date().timeIntervalSince(goTime) * 1000)
                result = "\(ms) ms ⚡"
                best = min(best ?? ms, ms)
                store.unlockAchievement("reaksjon")
            } else { result = t("🏆 Spiller \(p) vant!", "🏆 Player \(p) wins!") }
            phase = .done
        }
    }
}

// MARK: - Distance guess

struct DistanceGame: View {
    @Environment(GameStore.self) private var store
    private struct Q { let q: String; let answer: Double; let unit: String }
    private static var pool: [Q] { [
        Q(q: t("Hvor høyt er Alpenes høyeste fjell, Mont Blanc?", "How high is Mont Blanc, the highest mountain in the Alps?"), answer: 4808, unit: "m"),
        Q(q: t("Hvor høyt er Eiffeltårnet i Paris?", "How tall is the Eiffel Tower in Paris?"), answer: 330, unit: "m"),
        Q(q: t("Hvor lang er togtunnelen gjennom Gotthard i Sveits?", "How long is the Gotthard train tunnel in Switzerland?"), answer: 57, unit: "km"),
        Q(q: t("Hvor mange øyer har Danmark omtrent?", "About how many islands does Denmark have?"), answer: 400, unit: t("stk", "islands")),
        Q(q: t("Hvor høyt er Danmarks høyeste punkt?", "How high is the highest point in Denmark?"), answer: 171, unit: "m"),
        Q(q: t("Hvor mange land er medlemmer i EU?", "How many countries are members of the EU?"), answer: 27, unit: t("stk", "countries")),
        Q(q: t("Hvor lang er Gardasjøen fra nord til sør?", "How long is Lake Garda from north to south?"), answer: 52, unit: "km"),
        Q(q: t("Hvor gammelt er Colosseum i Roma omtrent?", "About how old is the Colosseum in Rome?"), answer: 1950, unit: t("år", "years")),
        Q(q: t("Hvor høyt er Sveits sitt berømte fjell Matterhorn?", "How high is the Matterhorn, Switzerland's famous mountain?"), answer: 4478, unit: "m"),
        Q(q: t("Hvor mange innbyggere bor det i Luxembourg (hele landet)?", "How many people live in Luxembourg (the whole country)?"), answer: 660000, unit: t("stk", "people")),
        Q(q: t("Hvor gammelt er tårnet i Pisa omtrent?", "About how old is the Leaning Tower of Pisa?"), answer: 850, unit: t("år", "years")),
        Q(q: t("Hvor mange offisielle språk har Sveits?", "How many official languages does Switzerland have?"), answer: 4, unit: t("stk", "languages")),
        Q(q: t("Hvor lang er Norges lengste veitunnel (Lærdalstunnelen)?", "How long is Norway's longest road tunnel (the Lærdal Tunnel)?"), answer: 24, unit: "km"),
        Q(q: t("Hvor mange kilometer i timen er fartsgrensen på mange norske motorveier?", "What is the speed limit on many Norwegian motorways, in km per hour?"), answer: 110, unit: t("km/t", "km/h")),
        Q(q: t("Hvor dyp er Gardasjøen på det dypeste?", "How deep is Lake Garda at its deepest point?"), answer: 346, unit: "m"),
        Q(q: t("Hvor mange land i Europa bruker euro?", "How many countries in Europe use the euro?"), answer: 20, unit: t("stk", "countries")),
    ] }
    @State private var players: Int?
    @State private var list: [Q] = []
    @State private var idx = 0
    @State private var g1 = ""
    @State private var g2 = ""
    @State private var secondTurn = false
    @State private var revealed = false
    @State private var a = 0
    @State private var b = 0
    @FocusState private var focused: Bool

    private var last: Bool { idx == list.count - 1 }
    private func fmt(_ v: Double) -> String { v.formatted(.number.locale(Lang.locale).precision(.fractionLength(0...2))) }
    // English uses "," as thousands separator (4,808); Norwegian uses "," as decimal comma.
    private func num(_ s: String) -> Double {
        let cleaned = s.replacingOccurrences(of: " ", with: "")
        return Double(Lang.isEnglish ? cleaned.replacingOccurrences(of: ",", with: "") : cleaned.replacingOccurrences(of: ",", with: ".")) ?? 0
    }
    private func closeness(_ g: Double, _ ans: Double) -> String {
        let off = abs(g - ans) / ans
        return off <= 0.1 ? t("Kjempenære! 🎯", "Super close! 🎯") : off <= 0.3 ? t("Ganske nære! 👍", "Pretty close! 👍") : off <= 0.6 ? t("Litt bom 😅", "A bit off 😅") : t("Langt unna 🙈", "Way off 🙈")
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                if players == nil {
                    ModePickerView(emoji: "📏", title: t("Gjett avstanden", "Guess the distance"),
                                   desc: t("Gjett tallet! Alene ser du hvor nære du var. To spillere: den som er nærmest vinner runden.", "Guess the number! Solo: see how close you got. Two players: the closest one wins the round.")) { start($0) }
                } else if idx < list.count {
                    BackChip(label: t("Antall spillere", "Number of players")) { players = nil }
                    card(list[idx])
                }
            }.padding(20)
        }
        .gamePage(t("Gjett avstanden", "Guess the distance"))
        .scrollDismissesKeyboard(.interactively)
    }

    private func card(_ q: Q) -> some View {
        VStack(spacing: 14) {
            HStack {
                Text(t("Spørsmål \(idx + 1)/\(list.count)", "Question \(idx + 1)/\(list.count)"))
                Spacer()
                if players == 2 { Text(t("S1: \(a) – S2: \(b)", "P1: \(a) – P2: \(b)")).fontWeight(.heavy) }
            }.font(.subheadline).foregroundStyle(Theme.muted)
            Text(q.q).font(.title3.weight(.bold)).multilineTextAlignment(.center)
            if !revealed {
                if players == 1 {
                    field($g1, t("Ditt tall (\(q.unit))", "Your number (\(q.unit))"))
                    Button(t("Se svaret", "Show answer")) { revealOne() }.buttonStyle(SignButtonStyle()).disabled(g1.isEmpty).opacity(g1.isEmpty ? 0.5 : 1)
                } else if !secondTurn {
                    Text(t("Spiller 1 gjetter (spiller 2 ser bort! 🙈)", "Player 1 guesses (player 2, look away! 🙈)")).font(.subheadline).foregroundStyle(Theme.muted)
                    field($g1, t("Spiller 1 (\(q.unit))", "Player 1 (\(q.unit))"))
                    Button(t("Klar → spiller 2", "Ready → player 2")) { secondTurn = true; g2 = ""; focused = true }.buttonStyle(SignButtonStyle()).disabled(g1.isEmpty).opacity(g1.isEmpty ? 0.5 : 1)
                } else {
                    Text(t("Spiller 2 gjetter nå! 👀", "Player 2, your turn to guess! 👀")).font(.subheadline).foregroundStyle(Theme.muted)
                    field($g2, t("Spiller 2 (\(q.unit))", "Player 2 (\(q.unit))"))
                    Button(t("Se svaret", "Show answer")) { revealTwo(q) }.buttonStyle(SignButtonStyle()).disabled(g2.isEmpty).opacity(g2.isEmpty ? 0.5 : 1)
                }
            } else {
                FactBox(text: Text(LocalizedStringKey(t("Riktig svar: **\(fmt(q.answer)) \(q.unit)**\n", "Right answer: **\(fmt(q.answer)) \(q.unit)**\n"))) + result(q))
                Button(last ? t("🔁 Spill igjen", "🔁 Play again") : t("Neste →", "Next →")) { next() }.buttonStyle(SignButtonStyle())
            }
        }
        .foregroundStyle(Theme.ink).padding(18).signCard()
    }

    private func result(_ q: Q) -> Text {
        if players == 1 { return Text(t("Du gjettet \(fmt(num(g1))) – \(closeness(num(g1), q.answer))", "You guessed \(fmt(num(g1))) – \(closeness(num(g1), q.answer))")) }
        let d1 = abs(num(g1) - q.answer), d2 = abs(num(g2) - q.answer)
        let verdict = d1 < d2 ? t("🏆 Spiller 1 var nærmest!", "🏆 Player 1 was closest!") : d2 < d1 ? t("🏆 Spiller 2 var nærmest!", "🏆 Player 2 was closest!") : t("Like nære – uavgjort!", "Just as close – it's a tie!")
        return Text(t("Spiller 1: \(fmt(num(g1))) · Spiller 2: \(fmt(num(g2)))", "Player 1: \(fmt(num(g1))) · Player 2: \(fmt(num(g2)))") + "\n" + verdict)
    }

    private func field(_ text: Binding<String>, _ prompt: String) -> some View {
        TextField(prompt, text: text).keyboardType(.numbersAndPunctuation).focused($focused)
            .padding(14).background(Theme.canvas, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(Theme.outline, lineWidth: 2))
    }

    private func start(_ n: Int) {
        players = n; list = Array(Self.pool.shuffled().prefix(6)); idx = 0; a = 0; b = 0
        g1 = ""; g2 = ""; secondTurn = false; revealed = false
    }
    private func revealOne() { revealed = true; focused = false; store.unlockAchievement("avstand") }
    private func revealTwo(_ q: Q) {
        let d1 = abs(num(g1) - q.answer), d2 = abs(num(g2) - q.answer)
        if d1 < d2 { a += 1 } else if d2 < d1 { b += 1 }
        revealed = true; focused = false
    }
    private func next() {
        if last { start(players ?? 1); return }
        idx += 1; g1 = ""; g2 = ""; secondTurn = false; revealed = false
    }
}

// MARK: - Anagram

struct AnagramGame: View {
    @Environment(GameStore.self) private var store
    private struct W { let word: String; let hint: String }
    private static var pool: [W] { Lang.isEnglish ? poolEn : poolNo }
    private static let poolEn: [W] = [
        W(word: "PASSPORT", hint: "You need it to cross borders"), W(word: "MOOSE", hint: "King of the forest"),
        W(word: "PIZZA", hint: "Italian dish with cheese and tomato"), W(word: "FERRY", hint: "Carries the car across water"),
        W(word: "ALPS", hint: "The highest mountains in central Europe"), W(word: "CHOCOLATE", hint: "Switzerland is world-famous for this"),
        W(word: "TUNNEL", hint: "A road through a mountain"), W(word: "WAFFLES", hint: "Belgium is famous for these"),
        W(word: "GELATO", hint: "Italian ice cream"), W(word: "AUTOBAHN", hint: "German motorway with no speed limit in some places"),
        W(word: "COPENHAGEN", hint: "The capital of Denmark"), W(word: "WINDMILL", hint: "Makes power from the wind"),
        W(word: "BAGUETTE", hint: "Long French bread"), W(word: "MATTERHORN", hint: "Famous pointy mountain in Switzerland"),
        W(word: "CROISSANT", hint: "Flaky French pastry"), W(word: "EIFFEL", hint: "Famous iron tower in Paris"),
    ]
    private static let poolNo: [W] = [
        W(word: "INNSJØ", hint: "Mye ferskvann med land rundt"), W(word: "ELG", hint: "Skogens konge"),
        W(word: "PIZZA", hint: "Italiensk rett med ost og tomat"), W(word: "FERJE", hint: "Frakter bilen over vann"),
        W(word: "ALPENE", hint: "De høyeste fjellene midt i Europa"), W(word: "SJOKOLADE", hint: "Sveits er verdenskjent for dette"),
        W(word: "TUNNEL", hint: "Vei gjennom et fjell"), W(word: "VAFLER", hint: "Belgia er kjent for disse"),
        W(word: "GELATO", hint: "Italiensk is"), W(word: "AUTOBAHN", hint: "Tysk motorvei uten fartsgrense enkelte steder"),
        W(word: "KØBENHAVN", hint: "Danmarks hovedstad"), W(word: "VINDMØLLE", hint: "Lager strøm av vind"),
        W(word: "BAGUETTE", hint: "Langt fransk brød"), W(word: "MATTERHORN", hint: "Berømt spisst fjell i Sveits"),
        W(word: "CROISSANT", hint: "Flakete fransk bakverk"), W(word: "EIFFEL", hint: "Berømt jerntårn i Paris"),
    ]
    @State private var players: Int?
    @State private var list: [W] = []
    @State private var idx = 0
    @State private var scrambled = ""
    @State private var guess = ""
    @State private var solved = false
    @State private var shown = false
    @State private var a = 0
    @State private var b = 0
    @FocusState private var focused: Bool

    private var last: Bool { idx == list.count - 1 }
    private var activePlayer: Int { idx % 2 == 0 ? 1 : 2 }

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                if players == nil {
                    ModePickerView(emoji: "🔀", title: t("Vri på ordet", "Word scramble"),
                                   desc: t("Bokstavene er stokket – hva blir ordet? Alene, eller to spillere som bytter på (flest riktige vinner).", "The letters are mixed up – what's the word? Solo, or two players taking turns (most right wins).")) { start($0) }
                } else if idx < list.count {
                    BackChip(label: t("Antall spillere", "Number of players")) { players = nil }
                    card(list[idx])
                }
            }.padding(20)
        }
        .gamePage(t("Vri på ordet", "Word scramble"))
        .scrollDismissesKeyboard(.interactively)
        .sensoryFeedback(.success, trigger: solved)
    }

    private func card(_ w: W) -> some View {
        VStack(spacing: 14) {
            HStack {
                Text(t("Ord \(idx + 1)/\(list.count)", "Word \(idx + 1)/\(list.count)"))
                Spacer()
                if players == 2 { Text(t("S1: \(a) – S2: \(b)", "P1: \(a) – P2: \(b)")).fontWeight(.heavy) }
            }.font(.subheadline).foregroundStyle(Theme.muted)
            if players == 2 { Text(t("Tur: Spiller \(activePlayer)", "Turn: Player \(activePlayer)")).font(.subheadline.weight(.bold)).foregroundStyle(Theme.alpine) }
            Text(scrambled).font(.system(size: 34, weight: .heavy, design: .rounded)).tracking(3)
                .multilineTextAlignment(.center).minimumScaleFactor(0.5).padding(.vertical, 8)
            Text("💡 " + t("Hint", "Clue") + ": \(w.hint)").font(.subheadline).foregroundStyle(Theme.muted).multilineTextAlignment(.center)
            if !solved && !shown {
                TextField(t("Skriv ordet …", "Type the word …"), text: $guess).textInputAutocapitalization(.characters).autocorrectionDisabled()
                    .focused($focused).submitLabel(.done).onSubmit { check(w) }
                    .padding(14).background(Theme.canvas, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(Theme.outline, lineWidth: 2))
                HStack(spacing: 10) {
                    Button(t("Sjekk", "Check")) { check(w) }.buttonStyle(SignButtonStyle()).disabled(guess.trimmingCharacters(in: .whitespaces).isEmpty)
                    Button(t("Vis svar", "Show answer")) { shown = true; focused = false }.buttonStyle(SignButtonStyle(tint: Theme.sign, foreground: Theme.alpineDeep))
                }
            } else {
                FactBox(text: Text(solved ? t("✅ Riktig! ", "✅ Correct! ") : t("💡 Svaret var: ", "💡 The answer was: ")) + Text(w.word).bold())
                if players == 2 && last { Text(winnerText(a, b)).font(.headline) }
                Button(last ? t("🔁 Nye ord", "🔁 New words") : t("Neste ord →", "Next word →")) { next() }.buttonStyle(SignButtonStyle())
            }
        }
        .foregroundStyle(Theme.ink).padding(18).signCard()
    }

    private static func scramble(_ w: String) -> String {
        var letters = Array(w)
        for _ in 0..<10 { letters.shuffle(); if String(letters) != w { break } }
        return letters.map(String.init).joined(separator: " ")
    }

    private func start(_ n: Int) {
        players = n; list = Array(Self.pool.shuffled().prefix(6)); idx = 0; a = 0; b = 0
        scrambled = Self.scramble(list[0].word); guess = ""; solved = false; shown = false
    }
    private func check(_ w: W) {
        let g = guess.uppercased().filter { !$0.isWhitespace }
        guard g == w.word else { return }
        solved = true; focused = false
        if players == 2 { if activePlayer == 1 { a += 1 } else { b += 1 } }
    }
    private func next() {
        if last {
            if players == 1 { store.unlockAchievement("anagram") }
            start(players ?? 1); return
        }
        idx += 1; scrambled = Self.scramble(list[idx].word); guess = ""; solved = false; shown = false
    }
}

// MARK: - Word search

struct WordSearchGame: View {
    @Environment(GameStore.self) private var store
    private static let size = 10
    private static var pool: [String] { Lang.isEnglish ? poolEn : poolNo }
    // English words: A–Z only, max 10 letters (grid size).
    private static let poolEn = ["PIZZA", "ALPS", "FERRY", "MOUNTAIN", "MOOSE", "CHEESE", "TUNNEL", "WAFFLES",
                                 "ITALY", "NORWAY", "DENMARK", "GERMANY", "HOLIDAY", "CAMPER", "CHOCOLATE",
                                 "LAKE", "MOTORWAY", "SUMMER", "MAP", "PASSPORT", "BRIDGE", "GELATO",
                                 "FLAG", "BINGO", "CABIN", "PASTA", "WINDMILL", "BACKPACK",
                                 "PILLOW", "TRIP", "SPEED", "BORDER", "EURO", "SUITCASE"]
    private static let poolNo = ["PIZZA", "ALPENE", "FERJE", "FJELL", "ELG", "OST", "TUNNEL", "VAFLER",
                               "SVEITS", "ITALIA", "NORGE", "DANMARK", "TYSKLAND", "FERIE", "BOBIL",
                               "SJOKOLADE", "INNSJØ", "MOTORVEI", "SOMMER", "KART", "PASS", "BRO",
                               "GELATO", "FLAGG", "BINGO", "KABIN", "PASTA", "VINDMØLLE",
                               "SEKK", "PUTE", "REISE", "FART", "GRENSE", "KRONER"]
    private struct Pos: Hashable { var r: Int; var c: Int }
    @State private var grid: [[Character]] = []
    @State private var words: [String] = []
    @State private var found: Set<String> = []
    @State private var foundCells: Set<Pos> = []
    @State private var sel: Pos?

    private var done: Bool { !words.isEmpty && found.count == words.count }

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                VStack(spacing: 12) {
                    Text(t("Trykk på første og siste bokstav i et ord. Ordene ligger bortover, nedover og på skrå. Funnet \(found.count)/\(words.count).", "Tap the first and last letter of a word. Words go across, down and diagonally. Found \(found.count)/\(words.count)."))
                        .font(.subheadline).foregroundStyle(Theme.muted)
                    LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 3), count: Self.size), spacing: 3) {
                        ForEach(0..<(Self.size * Self.size), id: \.self) { i in
                            let p = Pos(r: i / Self.size, c: i % Self.size)
                            if p.r < grid.count {
                                Button { tap(p) } label: {
                                    Text(String(grid[p.r][p.c])).font(.system(size: 17, weight: .bold, design: .rounded))
                                        .frame(maxWidth: .infinity).aspectRatio(1, contentMode: .fit)
                                        .foregroundStyle(foundCells.contains(p) ? .white : Theme.ink)
                                        .background(foundCells.contains(p) ? Theme.good : sel == p ? Theme.sign : Theme.canvas,
                                                    in: RoundedRectangle(cornerRadius: 6, style: .continuous))
                                }.buttonStyle(.plain)
                            }
                        }
                    }
                    FlowWords(words: words, found: found)
                    if done {
                        Text(t("🎉 Alle ordene funnet! +4 ⭐", "🎉 You found all the words! +4 ⭐")).font(.headline).frame(maxWidth: .infinity).padding(12)
                            .background(Theme.sign.opacity(0.35), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                    }
                    Button(t("🔀 Nytt brett", "🔀 New board")) { newBoard() }.buttonStyle(SignButtonStyle())
                }
                .foregroundStyle(Theme.ink).padding(16).signCard()
            }.padding(20)
        }
        .gamePage(t("Ordsøk", "Word search"))
        .onAppear { if grid.isEmpty { newBoard() } }
        .sensoryFeedback(.success, trigger: found.count)
    }

    private func newBoard() {
        let n = Self.size
        var g = Array(repeating: Array(repeating: Character(" "), count: n), count: n)
        var placed: [String] = []
        let dirs = [(0, 1), (1, 0), (1, 1)]
        for w in Self.pool.filter({ $0.count <= n }).shuffled().prefix(8) {
            let chars = Array(w)
            for _ in 0..<150 {
                let (dr, dc) = dirs.randomElement()!
                let maxR = dr != 0 ? n - chars.count : n - 1, maxC = dc != 0 ? n - chars.count : n - 1
                let r0 = Int.random(in: 0...maxR), c0 = Int.random(in: 0...maxC)
                let ok = (0..<chars.count).allSatisfy { k in
                    let ch = g[r0 + dr * k][c0 + dc * k]; return ch == " " || ch == chars[k]
                }
                if !ok { continue }
                for k in 0..<chars.count { g[r0 + dr * k][c0 + dc * k] = chars[k] }
                placed.append(w); break
            }
        }
        let alphabet = Array(Lang.isEnglish ? "ABCDEFGHIJKLMNOPQRSTUVWXYZ" : "ABCDEFGHIJKLMNOPRSTUVÆØÅ")
        for r in 0..<n { for c in 0..<n where g[r][c] == " " { g[r][c] = alphabet.randomElement()! } }
        grid = g; words = placed; found = []; foundCells = []; sel = nil
    }

    private func tap(_ p: Pos) {
        guard let s = sel else { sel = p; return }
        sel = nil
        let dr = p.r - s.r, dc = p.c - s.c
        if dr == 0 && dc == 0 { return }
        if dr != 0 && dc != 0 && abs(dr) != abs(dc) { return }
        let len = max(abs(dr), abs(dc))
        let cells = (0...len).map { Pos(r: s.r + dr.signum() * $0, c: s.c + dc.signum() * $0) }
        let str = String(cells.map { grid[$0.r][$0.c] })
        let rev = String(str.reversed())
        guard let match = words.first(where: { ($0 == str || $0 == rev) && !found.contains($0) }) else { return }
        found.insert(match)
        cells.forEach { foundCells.insert($0) }
        if found.count == words.count { store.unlockAchievement("ordsok") }
    }
}

struct FlowWords: View {
    let words: [String]
    let found: Set<String>
    var body: some View {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: 90), spacing: 6)], spacing: 6) {
            ForEach(words, id: \.self) { w in
                Text(w).font(.caption.weight(.bold)).strikethrough(found.contains(w))
                    .padding(.horizontal, 8).padding(.vertical, 5).frame(maxWidth: .infinity)
                    .foregroundStyle(found.contains(w) ? Theme.muted : Theme.ink)
                    .background(found.contains(w) ? Theme.good.opacity(0.25) : Theme.sign.opacity(0.3), in: Capsule())
            }
        }
    }
}

// MARK: - Route order

struct RouteOrderGame: View {
    @Environment(GameStore.self) private var store
    @State private var placed: [String] = []
    @State private var pool: [Country] = []
    @State private var wrongId: String?

    private var order: [Country] { store.routeCountries }
    private var done: Bool { !order.isEmpty && placed.count == order.count }

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                VStack(alignment: .leading, spacing: 12) {
                    Text(t("Trykk landene i riktig rekkefølge – slik dere kjører fra \(store.activeTrip.from.name) til \(store.activeTrip.to.name)!", "Tap the countries in the right order – the way you travel from \(store.activeTrip.from.name) to \(store.activeTrip.to.name)!"))
                        .font(.subheadline).foregroundStyle(Theme.muted)
                    Text("🏁" + placed.compactMap { id in order.first { $0.id == id }.map { " → " + $0.flag } }.joined() + (done ? " → 🏖️" : " → ?"))
                        .font(.title3).padding(12).frame(maxWidth: .infinity, alignment: .leading)
                        .background(Theme.canvas, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                    if done {
                        Text(t("🎉 Helt riktig rute! Du kan reisen! +4 ⭐", "🎉 Perfect route! You know the trip! +4 ⭐")).font(.headline).frame(maxWidth: .infinity).padding(12)
                            .background(Theme.sign.opacity(0.35), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        Button(t("🔁 Prøv igjen", "🔁 Try again")) { restart() }.buttonStyle(SignButtonStyle())
                    } else {
                        LazyVGrid(columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)], spacing: 10) {
                            ForEach(pool) { c in
                                let isPlaced = placed.contains(c.id)
                                Button { tap(c) } label: {
                                    HStack { Text(c.flag).font(.title); Text(c.name).font(.subheadline.weight(.bold)).lineLimit(1).minimumScaleFactor(0.7) }
                                        .frame(maxWidth: .infinity).padding(.vertical, 12)
                                        .foregroundStyle(Theme.ink)
                                        .background(wrongId == c.id ? Theme.bad.opacity(0.5) : isPlaced ? Theme.good.opacity(0.3) : Theme.surface,
                                                    in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                                        .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(Theme.outline, lineWidth: 2))
                                        .opacity(isPlaced ? 0.4 : 1)
                                        .offset(x: wrongId == c.id ? 6 : 0)
                                }.buttonStyle(.plain).disabled(isPlaced)
                                .animation(.spring(duration: 0.2, bounce: 0.6), value: wrongId)
                            }
                        }
                    }
                }
                .foregroundStyle(Theme.ink).padding(16).signCard()
            }.padding(20)
        }
        .gamePage(t("Reiseruta", "The route"))
        .onAppear { if pool.isEmpty { pool = order.shuffled() } }
        .sensoryFeedback(.success, trigger: done)
        .sensoryFeedback(.error, trigger: wrongId)
    }

    private func tap(_ c: Country) {
        guard placed.count < order.count else { return }
        if c.id == order[placed.count].id {
            placed.append(c.id); wrongId = nil
            if placed.count == order.count { store.unlockAchievement("reiserute") }
        } else {
            wrongId = c.id
            Task { try? await Task.sleep(for: .milliseconds(500)); wrongId = nil }
        }
    }
    private func restart() { placed = []; wrongId = nil; pool = order.shuffled() }
}
