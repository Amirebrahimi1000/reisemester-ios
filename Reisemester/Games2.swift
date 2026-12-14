import SwiftUI

// MARK: - Memory

struct MemoryGame: View {
    @Environment(GameStore.self) private var store
    private static let deck = ["🚗", "🏔️", "⛴️", "🧀", "🍕", "🥖", "🍫", "🐄", "🌬️", "🏰", "🚩", "🍦",
                               "🌲", "🍇", "🛵", "🅿️", "⛽", "🗺️", "🚦", "🏖️", "🥨", "🧭", "☀️", "🌈"]
    private enum Level: String { case lett, vanskelig
        var pairs: Int { self == .lett ? 6 : 8 }
        var cols: Int { self == .lett ? 3 : 4 }
        var label: String { self == .lett ? "Lett" : "Vanskelig" }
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
                    ModePickerView(emoji: "🧠", title: "Husk-spillet",
                                   desc: "Finn parene! Alene: klar hele brettet. To spillere: finner du et par, får du ett til. Flest par vinner.") { players = $0 }
                } else if level == nil {
                    BackChip(label: "Antall spillere") { players = nil }
                    VStack(spacing: 12) {
                        Text("🧠").font(.system(size: 50))
                        Text("Velg vanskelighetsgrad").font(.headline)
                        ForEach([Level.lett, .vanskelig], id: \.self) { l in
                            let done = players == 1 && store.progress.achievements.contains("husk-\(l.rawValue)")
                            Button("\(l.label) (\(l.pairs) par)\(done ? " ✅" : "")") { start(l) }.buttonStyle(SignButtonStyle())
                        }
                    }.foregroundStyle(Theme.ink).padding(20).signCard()
                } else if let level {
                    BackChip(label: "Nivåer") { self.level = nil }
                    board(level)
                }
            }.padding(20)
        }
        .gamePage("Husk-spillet")
        .onChange(of: won) { _, w in
            if w, players == 1, let level { store.unlockAchievement("husk-\(level.rawValue)") }
        }
        .sensoryFeedback(.success, trigger: won)
    }

    private func board(_ l: Level) -> some View {
        VStack(spacing: 12) {
            Text(players == 1 ? "Trekk: \(moves)" : "S1: \(a) – S2: \(b)").font(.headline)
            if players == 2 && !won { Text("Tur: Spiller \(current) \(current == 1 ? "🔵" : "🔴")").font(.subheadline.weight(.bold)).foregroundStyle(Theme.alpine) }
            if won {
                Text(players == 1 ? "🎉 Du klarte det på \(moves) trekk!" : "\(winnerText(a, b)) \(a)–\(b)")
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
            Button(won ? "🔁 Spill igjen" : "🔀 Stokk om på nytt") { start(l) }.buttonStyle(SignButtonStyle())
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
                    ModePickerView(emoji: "⚡", title: "Reaksjonstest",
                                   desc: "Trykk så fort du kan når skjermen blir grønn – men ikke for tidlig! To spillere: hvem er raskest?") { players = $0 }
                } else {
                    BackChip(label: "Antall spillere") { timer?.cancel(); phase = .ready; players = nil }
                    if players == 1 { single } else { duel }
                }
            }.padding(20)
        }
        .gamePage("Reaksjonstest")
        .onDisappear { timer?.cancel() }
        .sensoryFeedback(.impact, trigger: phase)
    }

    private var zoneColor: Color { phase == .go ? Theme.good : phase == .waiting ? Theme.bad : Theme.alpineDeep }
    private var label: String {
        switch phase {
        case .ready: "Trykk «Start»"
        case .waiting: "Vent … 🚦"
        case .go: "TRYKK NÅ! ⚡"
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
            if let best { Text("Beste tid: \(best) ms").font(.headline).foregroundStyle(Theme.ink) }
            if phase == .ready || phase == .done {
                Button(phase == .done ? "🔁 En gang til" : "Start") { arm() }.buttonStyle(SignButtonStyle())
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
                Button(phase == .done ? "🔁 En gang til" : "Start duell") { arm() }.buttonStyle(SignButtonStyle())
            }
        }
    }

    private func half(_ p: Int) -> some View {
        Button { tap(p) } label: {
            Text("Spiller \(p) 👆").font(.title2.weight(.heavy)).foregroundStyle(.white)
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
            result = players == 2 ? "For tidlig! 🏆 Spiller \(p == 1 ? 2 : 1) vinner!" : "For tidlig! Vent på grønt. 🚦"
        } else if phase == .go {
            if players == 1 {
                let ms = Int(Date().timeIntervalSince(goTime) * 1000)
                result = "\(ms) ms ⚡"
                best = min(best ?? ms, ms)
                store.unlockAchievement("reaksjon")
            } else { result = "🏆 Spiller \(p) vant!" }
            phase = .done
        }
    }
}

// MARK: - Distance guess

struct DistanceGame: View {
    @Environment(GameStore.self) private var store
    private struct Q { let q: String; let answer: Double; let unit: String }
    private static let pool: [Q] = [
        Q(q: "Hvor høyt er Alpenes høyeste fjell, Mont Blanc?", answer: 4808, unit: "m"),
        Q(q: "Hvor høyt er Eiffeltårnet i Paris?", answer: 330, unit: "m"),
        Q(q: "Hvor lang er togtunnelen gjennom Gotthard i Sveits?", answer: 57, unit: "km"),
        Q(q: "Hvor mange øyer har Danmark omtrent?", answer: 400, unit: "stk"),
        Q(q: "Hvor høyt er Danmarks høyeste punkt?", answer: 171, unit: "m"),
        Q(q: "Hvor mange land er medlemmer i EU?", answer: 27, unit: "stk"),
        Q(q: "Hvor lang er Gardasjøen fra nord til sør?", answer: 52, unit: "km"),
        Q(q: "Hvor gammelt er Colosseum i Roma omtrent?", answer: 1950, unit: "år"),
        Q(q: "Hvor høyt er Sveits sitt berømte fjell Matterhorn?", answer: 4478, unit: "m"),
        Q(q: "Hvor mange innbyggere bor det i Luxembourg (hele landet)?", answer: 660000, unit: "stk"),
        Q(q: "Hvor gammelt er tårnet i Pisa omtrent?", answer: 850, unit: "år"),
        Q(q: "Hvor mange offisielle språk har Sveits?", answer: 4, unit: "stk"),
        Q(q: "Hvor lang er Norges lengste veitunnel (Lærdalstunnelen)?", answer: 24, unit: "km"),
        Q(q: "Hvor mange kilometer i timen er fartsgrensen på mange norske motorveier?", answer: 110, unit: "km/t"),
        Q(q: "Hvor dyp er Gardasjøen på det dypeste?", answer: 346, unit: "m"),
        Q(q: "Hvor mange land i Europa bruker euro?", answer: 20, unit: "stk"),
    ]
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
    private func fmt(_ v: Double) -> String { v.formatted(.number.locale(Locale(identifier: "nb_NO")).precision(.fractionLength(0...2))) }
    private func num(_ s: String) -> Double { Double(s.replacingOccurrences(of: ",", with: ".")) ?? 0 }
    private func closeness(_ g: Double, _ ans: Double) -> String {
        let off = abs(g - ans) / ans
        return off <= 0.1 ? "Kjempenære! 🎯" : off <= 0.3 ? "Ganske nære! 👍" : off <= 0.6 ? "Litt bom 😅" : "Langt unna 🙈"
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                if players == nil {
                    ModePickerView(emoji: "📏", title: "Gjett avstanden",
                                   desc: "Gjett tallet! Alene ser du hvor nære du var. To spillere: den som er nærmest vinner runden.") { start($0) }
                } else if idx < list.count {
                    BackChip(label: "Antall spillere") { players = nil }
                    card(list[idx])
                }
            }.padding(20)
        }
        .gamePage("Gjett avstanden")
        .scrollDismissesKeyboard(.interactively)
    }

    private func card(_ q: Q) -> some View {
        VStack(spacing: 14) {
            HStack {
                Text("Spørsmål \(idx + 1)/\(list.count)")
                Spacer()
                if players == 2 { Text("S1: \(a) – S2: \(b)").fontWeight(.heavy) }
            }.font(.subheadline).foregroundStyle(Theme.muted)
            Text(q.q).font(.title3.weight(.bold)).multilineTextAlignment(.center)
            if !revealed {
                if players == 1 {
                    field($g1, "Ditt tall (\(q.unit))")
                    Button("Se svaret") { revealOne() }.buttonStyle(SignButtonStyle()).disabled(g1.isEmpty).opacity(g1.isEmpty ? 0.5 : 1)
                } else if !secondTurn {
                    Text("Spiller 1 gjetter (spiller 2 ser bort! 🙈)").font(.subheadline).foregroundStyle(Theme.muted)
                    field($g1, "Spiller 1 (\(q.unit))")
                    Button("Klar → spiller 2") { secondTurn = true; g2 = ""; focused = true }.buttonStyle(SignButtonStyle()).disabled(g1.isEmpty).opacity(g1.isEmpty ? 0.5 : 1)
                } else {
                    Text("Spiller 2 gjetter nå! 👀").font(.subheadline).foregroundStyle(Theme.muted)
                    field($g2, "Spiller 2 (\(q.unit))")
                    Button("Se svaret") { revealTwo(q) }.buttonStyle(SignButtonStyle()).disabled(g2.isEmpty).opacity(g2.isEmpty ? 0.5 : 1)
                }
            } else {
                FactBox(text: Text("Riktig svar: **\(fmt(q.answer)) \(q.unit)**\n") + result(q))
                Button(last ? "🔁 Spill igjen" : "Neste →") { next() }.buttonStyle(SignButtonStyle())
            }
        }
        .foregroundStyle(Theme.ink).padding(18).signCard()
    }

    private func result(_ q: Q) -> Text {
        if players == 1 { return Text("Du gjettet \(fmt(num(g1))) – \(closeness(num(g1), q.answer))") }
        let d1 = abs(num(g1) - q.answer), d2 = abs(num(g2) - q.answer)
        return Text("Spiller 1: \(fmt(num(g1))) · Spiller 2: \(fmt(num(g2)))\n\(d1 < d2 ? "🏆 Spiller 1 var nærmest!" : d2 < d1 ? "🏆 Spiller 2 var nærmest!" : "Like nære – uavgjort!")")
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
    private static let pool: [W] = [
        W(word: "GARDASJØEN", hint: "Målet for hele turen"), W(word: "ELG", hint: "Skogens konge"),
        W(word: "PIZZA", hint: "Italiensk rett med ost og tomat"), W(word: "FERJE", hint: "Frakter bilen over vann"),
        W(word: "ALPENE", hint: "Høye fjell dere kjører gjennom"), W(word: "SJOKOLADE", hint: "Sveits er verdenskjent for dette"),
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
                    ModePickerView(emoji: "🔀", title: "Vri på ordet",
                                   desc: "Bokstavene er stokket – hva blir ordet? Alene, eller to spillere som bytter på (flest riktige vinner).") { start($0) }
                } else if idx < list.count {
                    BackChip(label: "Antall spillere") { players = nil }
                    card(list[idx])
                }
            }.padding(20)
        }
        .gamePage("Vri på ordet")
        .scrollDismissesKeyboard(.interactively)
        .sensoryFeedback(.success, trigger: solved)
    }

    private func card(_ w: W) -> some View {
        VStack(spacing: 14) {
            HStack {
                Text("Ord \(idx + 1)/\(list.count)")
                Spacer()
                if players == 2 { Text("S1: \(a) – S2: \(b)").fontWeight(.heavy) }
            }.font(.subheadline).foregroundStyle(Theme.muted)
            if players == 2 { Text("Tur: Spiller \(activePlayer)").font(.subheadline.weight(.bold)).foregroundStyle(Theme.alpine) }
            Text(scrambled).font(.system(size: 34, weight: .heavy, design: .rounded)).tracking(3)
                .multilineTextAlignment(.center).minimumScaleFactor(0.5).padding(.vertical, 8)
            Text("💡 Hint: \(w.hint)").font(.subheadline).foregroundStyle(Theme.muted).multilineTextAlignment(.center)
            if !solved && !shown {
                TextField("Skriv ordet …", text: $guess).textInputAutocapitalization(.characters).autocorrectionDisabled()
                    .focused($focused).submitLabel(.done).onSubmit { check(w) }
                    .padding(14).background(Theme.canvas, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(Theme.outline, lineWidth: 2))
                HStack(spacing: 10) {
                    Button("Sjekk") { check(w) }.buttonStyle(SignButtonStyle()).disabled(guess.trimmingCharacters(in: .whitespaces).isEmpty)
                    Button("Vis svar") { shown = true; focused = false }.buttonStyle(SignButtonStyle(tint: Theme.sign, foreground: Theme.alpineDeep))
                }
            } else {
                FactBox(text: Text(solved ? "✅ Riktig! " : "💡 Svaret var: ") + Text(w.word).bold())
                if players == 2 && last { Text(winnerText(a, b)).font(.headline) }
                Button(last ? "🔁 Nye ord" : "Neste ord →") { next() }.buttonStyle(SignButtonStyle())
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
    private static let pool = ["PIZZA", "ALPENE", "FERJE", "FJELL", "ELG", "OST", "TUNNEL", "VAFLER",
                               "SVEITS", "ITALIA", "NORGE", "DANMARK", "TYSKLAND", "FERIE", "BOBIL",
                               "SJOKOLADE", "GARDASJØEN", "MOTORVEI", "SOMMER", "KART", "PASS", "BRO",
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
                    Text("Trykk på første og siste bokstav i et ord. Ordene ligger bortover, nedover og på skrå. Funnet \(found.count)/\(words.count).")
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
                        Text("🎉 Alle ordene funnet! +4 ⭐").font(.headline).frame(maxWidth: .infinity).padding(12)
                            .background(Theme.sign.opacity(0.35), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                    }
                    Button("🔀 Nytt brett") { newBoard() }.buttonStyle(SignButtonStyle())
                }
                .foregroundStyle(Theme.ink).padding(16).signCard()
            }.padding(20)
        }
        .gamePage("Ordsøk")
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
        let alphabet = Array("ABCDEFGHIJKLMNOPRSTUVÆØÅ")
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
                    Text("Trykk landene i riktig rekkefølge – slik dere kjører fra \(store.activeTrip.from.name) til \(store.activeTrip.to.name)!")
                        .font(.subheadline).foregroundStyle(Theme.muted)
                    Text("🏁" + placed.compactMap { id in order.first { $0.id == id }.map { " → " + $0.flag } }.joined() + (done ? " → 🏖️" : " → ?"))
                        .font(.title3).padding(12).frame(maxWidth: .infinity, alignment: .leading)
                        .background(Theme.canvas, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                    if done {
                        Text("🎉 Helt riktig rute! Du kan reisen! +4 ⭐").font(.headline).frame(maxWidth: .infinity).padding(12)
                            .background(Theme.sign.opacity(0.35), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        Button("🔁 Prøv igjen") { restart() }.buttonStyle(SignButtonStyle())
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
        .gamePage("Reiseruta")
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
