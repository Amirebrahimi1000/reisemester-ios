import SwiftUI

// MARK: - Bingo

struct BingoListView: View {
    @Environment(GameStore.self) private var store
    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                ForEach(store.cards) { card in
                    NavigationLink(value: card) {
                        let done = store.marked(card.id).count
                        HStack(spacing: 14) {
                            Text(card.flag).font(.largeTitle)
                            VStack(alignment: .leading, spacing: 4) {
                                Text(card.title).font(.headline)
                                Text("\(done) av 16 funnet").font(.subheadline).foregroundStyle(Theme.muted)
                            }
                            Spacer()
                            ProgressView(value: Double(done), total: 16).tint(Theme.sign).frame(width: 60)
                        }
                        .foregroundStyle(Theme.ink)
                        .padding(14).signCard()
                    }
                }
            }.padding(20)
        }
        .screenBackground()
        .navigationTitle("Reisebingo")
        .navigationDestination(for: BingoCard.self) { BingoBoardView(card: $0) }
        .toolbar { ToolbarItem(placement: .topBarTrailing) { StarBadge(count: store.stars) } }
    }
}

struct BingoBoardView: View {
    @Environment(GameStore.self) private var store
    let card: BingoCard

    var body: some View {
        let marked = store.marked(card.id)
        let score = Bingo.score(cardId: card.id, marked: marked)
        ScrollView {
            VStack(spacing: 16) {
                Text("\(marked.count) av 16 funnet").font(.headline).foregroundStyle(Theme.ink)
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 4), spacing: 8) {
                    ForEach(Array(card.items.enumerated()), id: \.offset) { i, item in
                        let on = marked.contains("\(card.id)-\(i)")
                        Button {
                            withAnimation(.spring(duration: 0.3)) { store.toggleBingo(cardId: card.id, cell: i) }
                        } label: {
                            VStack(spacing: 4) {
                                Text(item.icon).font(.title)
                                Text(item.label).font(.caption2.weight(.bold)).multilineTextAlignment(.center)
                                    .lineLimit(2).minimumScaleFactor(0.7)
                            }
                            .foregroundStyle(on ? Theme.alpineDeep : Theme.ink)
                            .frame(maxWidth: .infinity).frame(height: 84)
                            .background(on ? Theme.sign : Theme.surface, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                            .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(score.lineCells.contains(i) ? Theme.good : Theme.outline, lineWidth: score.lineCells.contains(i) ? 4 : 2))
                            .overlay(alignment: .topTrailing) {
                                if on { Image(systemName: "star.fill").font(.caption2).foregroundStyle(Theme.alpineDeep).padding(5) }
                            }
                        }
                        .buttonStyle(.plain)
                        .sensoryFeedback(.impact(weight: .medium), trigger: on)
                    }
                }
                VStack(alignment: .leading, spacing: 8) {
                    Text("Bonusstjerner").font(.headline)
                    HStack { Label("Rad / kolonne", systemImage: "arrow.left.and.right"); Spacer(); Text("3 ⭐ (\(score.rows + score.cols) klart)") }
                    HStack { Label("Diagonal", systemImage: "arrow.up.right"); Spacer(); Text("5 ⭐ (\(score.diagonals) klart)") }
                    HStack { Label("Fullt brett", systemImage: "square.grid.4x3.fill"); Spacer(); Text("15 ⭐ \(score.fullBoard ? "✓" : "")") }
                    if score.bonus > 0 { Text("Du har \(score.bonus) bonusstjerner! 🎉").font(.subheadline.weight(.bold)).foregroundStyle(Theme.good) }
                }
                .font(.subheadline).foregroundStyle(Theme.ink)
                .padding(16).signCard()
            }
            .padding(16)
        }
        .screenBackground()
        .navigationTitle("\(card.flag) \(card.title)")
        .navigationBarTitleDisplayMode(.inline)
    }
}

// MARK: - Quiz

struct QuizListView: View {
    @Environment(GameStore.self) private var store
    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                ForEach(store.quizCategories) { cat in
                    NavigationLink(value: cat) {
                        let done = cat.questions.filter { store.progress.quiz[$0.id] != nil }.count
                        HStack(spacing: 14) {
                            Text(cat.flag).font(.largeTitle)
                            VStack(alignment: .leading, spacing: 4) {
                                Text(cat.title).font(.headline)
                                Text("\(done) av \(cat.questions.count) besvart").font(.subheadline).foregroundStyle(Theme.muted)
                            }
                            Spacer()
                            if done == cat.questions.count { Image(systemName: "checkmark.seal.fill").foregroundStyle(Theme.good) }
                        }
                        .foregroundStyle(Theme.ink)
                        .padding(14).signCard()
                    }
                }
            }.padding(20)
        }
        .screenBackground()
        .navigationTitle("Quiz")
        .navigationDestination(for: QuizCategory.self) { QuizSessionView(category: $0) }
        .toolbar { ToolbarItem(placement: .topBarTrailing) { StarBadge(count: store.stars) } }
    }
}

struct QuizSessionView: View {
    @Environment(GameStore.self) private var store
    let category: QuizCategory
    @State private var index = 0
    @State private var picked: Int?
    @State private var started = false

    var body: some View {
        let q = category.questions[min(index, category.questions.count - 1)]
        let finished = index >= category.questions.count
        ScrollView {
            VStack(spacing: 16) {
                if finished {
                    VStack(spacing: 12) {
                        Text("🎉").font(.system(size: 64))
                        let right = category.questions.filter { store.progress.quiz[$0.id] == true }.count
                        Text("\(right) av \(category.questions.count) riktige").font(.title2.weight(.heavy))
                        Button("Spill igjen") { index = 0; picked = nil }.buttonStyle(SignButtonStyle())
                    }
                    .foregroundStyle(Theme.ink).padding(24).signCard()
                } else {
                    ProgressView(value: Double(index), total: Double(category.questions.count)).tint(Theme.sign)
                    Text("Spørsmål \(index + 1) av \(category.questions.count)").font(.subheadline.weight(.bold)).foregroundStyle(Theme.muted)
                    Text(q.q).font(.title3.weight(.bold)).foregroundStyle(Theme.ink)
                        .frame(maxWidth: .infinity, alignment: .leading).padding(18).signCard()
                    ForEach(Array(q.options.enumerated()), id: \.offset) { i, opt in
                        Button { choose(i, q) } label: {
                            HStack { Text(opt).font(.body.weight(.semibold)); Spacer()
                                if let p = picked { if i == q.answer { Image(systemName: "checkmark.circle.fill") } else if i == p { Image(systemName: "xmark.circle.fill") } } }
                                .foregroundStyle(color(i, q).fg)
                                .padding(16).frame(maxWidth: .infinity)
                                .background(color(i, q).bg, in: RoundedRectangle(cornerRadius: Theme.radius, style: .continuous))
                                .overlay(RoundedRectangle(cornerRadius: Theme.radius, style: .continuous).strokeBorder(Theme.outline, lineWidth: 2))
                        }
                        .buttonStyle(.plain).disabled(picked != nil)
                    }
                    if picked != nil {
                        VStack(alignment: .leading, spacing: 10) {
                            Text("💡 \(q.fact)").font(.subheadline).foregroundStyle(Theme.ink)
                            Button(index + 1 < category.questions.count ? "Neste" : "Ferdig") { withAnimation { index += 1; picked = nil } }
                                .buttonStyle(SignButtonStyle())
                        }
                        .padding(16).signCard(fill: Theme.sign.opacity(0.25))
                        .transition(.move(edge: .bottom).combined(with: .opacity))
                    }
                }
            }
            .padding(20)
            .animation(.snappy, value: picked)
        }
        .screenBackground()
        .navigationTitle("\(category.flag) \(category.title)")
        .navigationBarTitleDisplayMode(.inline)
        .sensoryFeedback(trigger: picked) { _, new in
            guard let new else { return nil }
            return new == category.questions[min(index, category.questions.count - 1)].answer ? .success : .error
        }
        .onAppear {
            if !started {
                started = true
                index = category.questions.firstIndex { store.progress.quiz[$0.id] == nil } ?? 0
            }
        }
    }

    private func choose(_ i: Int, _ q: QuizQuestion) {
        picked = i
        store.answerQuiz(q.id, correct: i == q.answer)
    }
    private func color(_ i: Int, _ q: QuizQuestion) -> (bg: Color, fg: Color) {
        guard let p = picked else { return (Theme.surface, Theme.ink) }
        if i == q.answer { return (Theme.good, .white) }
        if i == p { return (Theme.bad, .white) }
        return (Theme.surface.opacity(0.6), Theme.muted)
    }
}
