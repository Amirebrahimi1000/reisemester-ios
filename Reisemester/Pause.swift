import SwiftUI

struct PauseChallenge: Identifiable, Hashable {
    let id: String
    let emoji: String
    let title: String
    let detail: String
}

enum PauseData {
    static let all: [PauseChallenge] = [
        PauseChallenge(id: "strekke", emoji: "🙆", title: "Strekk deg høyt!", detail: "Armene rett opp, pust inn og ut tre ganger. Hvem rekker lengst?"),
        PauseChallenge(id: "hoppe", emoji: "🐸", title: "Hopp som en frosk", detail: "Ti froskehopp bortover og tilbake. Gjerne med kvakk-lyd."),
        PauseChallenge(id: "loev", emoji: "🏃", title: "Løp en liten runde", detail: "Løp rundt nærmeste tre eller benk – og tilbake med et hopp."),
        PauseChallenge(id: "blade", emoji: "🍃", title: "Finn tre ulike blader", detail: "Tre forskjellige blader på to minutter. Se, men ikke plukk mer enn nødvendig."),
        PauseChallenge(id: "steiner", emoji: "🪨", title: "Finn tre steiner", detail: "En glatt, en ru og en med fin farge."),
        PauseChallenge(id: "hils", emoji: "👋", title: "Hils på det lokale språket", detail: "Bruk hilsenen fra landets fakta. Si hei til en dekk-kamera eller en voksen."),
        PauseChallenge(id: "fortelle", emoji: "🗣️", title: "Fortell om dagens høydepunkt", detail: "Hver person forteller én ting som var best så langt."),
        PauseChallenge(id: "stafett", emoji: "🔁", title: "Hinke-stafett", detail: "Hink til nærmeste tre, bytt fot og hink tilbake."),
        PauseChallenge(id: "balansen", emoji: "🤸", title: "Balansetest", detail: "Stå på ett ben i ti sekunder. Klarer du med lukkede øyne?"),
        PauseChallenge(id: "samlestopp", emoji: "🎈", title: "Hoppe fem ganger", detail: "Fem små hopp, én stor klappe til slutt."),
        PauseChallenge(id: "smaake", emoji: "👃", title: "Lukt deg fram", detail: "Lukk øynene: hva lukter her? Gress, bil, mat eller hav?"),
        PauseChallenge(id: "sang", emoji: "🎤", title: "Syng et vers", detail: "Syng hele familiens favoritt-vers sammen. Høyt!"),
    ]
}

struct PauseSheet: View {
    @Environment(GameStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State private var current: PauseChallenge?
    @State private var rolled = 0

    var body: some View {
        NavigationStack {
            VStack(spacing: 20) {
                Text("Tid for en pause! Velg en aktivitet, få frisk luft, og kom tilbake for flere stjerner.")
                    .font(.subheadline).foregroundStyle(Theme.muted).multilineTextAlignment(.center)
                if let c = current {
                    VStack(spacing: 12) {
                        Text(c.emoji).font(.system(size: 72))
                        Text(c.title).font(.title2.weight(.heavy))
                        Text(c.detail).font(.body).foregroundStyle(Theme.muted).multilineTextAlignment(.center)
                        let done = store.progress.pauses.contains(c.id)
                        Button(done ? "Klart! ✓ (+3 ⭐)" : "Vi gjorde det! (+3 ⭐)") {
                            store.completePause(c.id)
                            if store.progress.pauses.contains(c.id) { withAnimation { roll() } }
                        }
                        .buttonStyle(SignButtonStyle(tint: done ? Theme.good : Theme.alpineDeep))
                    }
                    .foregroundStyle(Theme.ink).padding(20).signCard()
                }
                Button { withAnimation { roll() } } label: {
                    Label(rolled == 0 ? "Gi meg en utfordring" : "Ny utfordring", systemImage: "shuffle")
                }
                .buttonStyle(SignButtonStyle(tint: Theme.sign, foreground: Theme.fixedInk))
                if !store.progress.pauses.isEmpty {
                    Text("\(store.progress.pauses.count) pauser tatt på denne turen 🌿").font(.caption.weight(.semibold)).foregroundStyle(Theme.muted)
                }
                Spacer()
            }
            .padding(20)
            .screenBackground()
            .navigationTitle("Vi tar pause").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button("Ferdig") { dismiss() } } }
            .onAppear { if current == nil { roll() } }
        }
    }

    private func roll() {
        rolled += 1
        let remaining = PauseData.all.filter { $0.id != current?.id }
        current = remaining.randomElement() ?? PauseData.all[0]
    }
}
