import SwiftUI

struct PauseChallenge: Identifiable, Hashable {
    let id: String
    let emoji: String
    let title: String
    let detail: String
}

enum PauseData {
    /// Computed so the texts follow the chosen language.
    static var all: [PauseChallenge] { [
        PauseChallenge(id: "strekke", emoji: "🙆", title: t("Strekk deg høyt!", "Stretch up high!"), detail: t("Armene rett opp, pust inn og ut tre ganger. Hvem rekker lengst?", "Arms straight up, breathe in and out three times. Who can reach the highest?")),
        PauseChallenge(id: "hoppe", emoji: "🐸", title: t("Hopp som en frosk", "Jump like a frog"), detail: t("Ti froskehopp bortover og tilbake. Gjerne med kvakk-lyd.", "Ten frog jumps there and back. Croaking sounds welcome!")),
        PauseChallenge(id: "loev", emoji: "🏃", title: t("Løp en liten runde", "Run a little lap"), detail: t("Løp rundt nærmeste tre eller benk – og tilbake med et hopp.", "Run around the nearest tree or bench – and back with a jump.")),
        PauseChallenge(id: "blade", emoji: "🍃", title: t("Finn tre ulike blader", "Find three different leaves"), detail: t("Tre forskjellige blader på to minutter. Se, men ikke plukk mer enn nødvendig.", "Three different leaves in two minutes. Look, but don't pick more than you need.")),
        PauseChallenge(id: "steiner", emoji: "🪨", title: t("Finn tre steiner", "Find three stones"), detail: t("En glatt, en ru og en med fin farge.", "One smooth, one rough and one with a pretty colour.")),
        PauseChallenge(id: "hils", emoji: "👋", title: t("Hils på det lokale språket", "Say hello in the local language"), detail: t("Bruk hilsenen fra landets fakta. Si hei til noen i familien – eller til en butikkansatt sammen med en voksen.", "Use the greeting from the country facts. Say hi to someone in your family – or to a shop assistant, with a grown-up.")),
        PauseChallenge(id: "fortelle", emoji: "🗣️", title: t("Fortell om dagens høydepunkt", "Share today's highlight"), detail: t("Hver person forteller én ting som var best så langt.", "Everyone tells one thing that was the best so far.")),
        PauseChallenge(id: "stafett", emoji: "🔁", title: t("Hinke-stafett", "Hopping relay"), detail: t("Hink til nærmeste tre, bytt fot og hink tilbake.", "Hop on one foot to the nearest tree, switch feet and hop back.")),
        PauseChallenge(id: "balansen", emoji: "🤸", title: t("Balansetest", "Balance test"), detail: t("Stå på ett ben i ti sekunder. Klarer du med lukkede øyne?", "Stand on one leg for ten seconds. Can you do it with your eyes closed?")),
        PauseChallenge(id: "samlestopp", emoji: "🎈", title: t("Hoppe fem ganger", "Jump five times"), detail: t("Fem små hopp, én stor klappe til slutt.", "Five small jumps, then one big clap at the end.")),
        PauseChallenge(id: "smaake", emoji: "👃", title: t("Lukt deg fram", "Follow your nose"), detail: t("Lukk øynene: hva lukter her? Gress, bil, mat eller hav?", "Close your eyes: what can you smell? Grass, cars, food or the sea?")),
        PauseChallenge(id: "sang", emoji: "🎤", title: t("Syng et vers", "Sing a verse"), detail: t("Syng hele familiens favoritt-vers sammen. Høyt!", "Sing the family's favourite verse together. Loudly!")),
    ] }
}

struct PauseSheet: View {
    @Environment(GameStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State private var current: PauseChallenge?
    @State private var rolled = 0

    var body: some View {
        NavigationStack {
            VStack(spacing: 20) {
                Text(t("Tid for en pause! Velg en aktivitet, få frisk luft, og kom tilbake for flere stjerner.", "Time for a break! Pick an activity, get some fresh air, and come back for more stars."))
                    .font(.subheadline).foregroundStyle(Theme.muted).multilineTextAlignment(.center)
                if let c = current {
                    VStack(spacing: 12) {
                        Text(c.emoji).font(.system(size: 72))
                        Text(c.title).font(.title2.weight(.heavy))
                        Text(c.detail).font(.body).foregroundStyle(Theme.muted).multilineTextAlignment(.center)
                        let done = store.progress.pauses.contains(c.id)
                        Button(done ? t("Klart! ✓ (+3 ⭐)", "Done! ✓ (+3 ⭐)") : t("Vi gjorde det! (+3 ⭐)", "We did it! (+3 ⭐)")) {
                            store.completePause(c.id)
                            if store.progress.pauses.contains(c.id) { withAnimation { roll() } }
                        }
                        .buttonStyle(SignButtonStyle(tint: done ? Theme.good : Theme.alpineDeep))
                    }
                    .foregroundStyle(Theme.ink).padding(20).signCard()
                }
                Button { withAnimation { roll() } } label: {
                    Label(rolled == 0 ? t("Gi meg en utfordring", "Give me a challenge") : t("Ny utfordring", "New challenge"), systemImage: "shuffle")
                }
                .buttonStyle(SignButtonStyle(tint: Theme.sign, foreground: Theme.fixedInk))
                if !store.progress.pauses.isEmpty {
                    Text(t("\(store.progress.pauses.count) pauser tatt på denne turen 🌿", "\(store.progress.pauses.count) breaks taken on this trip 🌿")).font(.caption.weight(.semibold)).foregroundStyle(Theme.muted)
                }
                Spacer()
            }
            .padding(20)
            .screenBackground()
            .navigationTitle(t("Vi tar pause", "Break time")).navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button(t("Ferdig", "Done")) { dismiss() } } }
            .onAppear { if current == nil { roll() } }
        }
    }

    private func roll() {
        rolled += 1
        let remaining = PauseData.all.filter { $0.id != current?.id }
        current = remaining.randomElement() ?? PauseData.all[0]
    }
}
