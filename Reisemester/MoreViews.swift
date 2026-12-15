import SwiftUI

struct MoreView: View {
    @Environment(GameStore.self) private var store
    @State private var showTrips = false
    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                link(TripSummaryView(), "doc.richtext.fill", t("Reisen vår", "Our journey"), t("Oppsummering til å skrive ut eller dele", "A summary to print or share"))
                link(LeaderboardView(), "trophy.fill", t("Poengtavle", "Leaderboard"), t("Familielag og dagens vinner", "Family teams and today's winner"))
                link(RewardsView(), "gift.fill", t("Belønninger", "Rewards"), t("Bytt stjerner mot noe digg", "Trade stars for something nice"))
                link(TasteView(), "fork.knife", t("Smak landet", "Taste the country"), t("Lokal mat med stjerner", "Local food for stars"))
                link(CountriesView(), "globe.europe.africa.fill", t("Land", "Countries"), t("Kart, fakta og innsjekk med GPS", "Map, facts and GPS check-in"))
                link(BadgesView(), "rosette", t("Merker og diplom", "Badges and diploma"), "\(store.badges.filter(\.done).count) \(t("av", "of")) \(store.badges.count) " + t("merker", "badges"))
                link(MissionsView(), "flag.checkered", t("Oppdrag", "Missions"), t("Morsomme utfordringer", "Fun challenges"))
                Group {
                    if store.activeTrip.displayMode.isCar {
                        link(PlatesView(), "car.fill", t("Skiltjakt", "Sign hunt"), t("Samle bilskilt fra Europa", "Collect European number plates"))
                    } else {
                        link(PhotoHuntView(), "camera.fill", t("Finn-lista", "Spot list"), t("Fotojakt på turen", "Photo hunt on the trip"))
                    }
                }
                link(PhotoHuntView(), "camera.fill", t("Fotojakt", "Photo hunt"), "\(store.progress.photos.count) " + t("bilder i fotodagboka", "photos in the photo diary"))
                link(JournalView(), "book.closed.fill", t("Reisedagbok", "Travel diary"), t("Skriv om turen din", "Write about your trip"))
                Button { showTrips = true } label: { row("map.fill", t("Bytt tur", "Switch trip"), store.activeTrip.name) }.buttonStyle(.plain)
                VStack(alignment: .leading, spacing: 8) {
                    Text(t("Språk · Language", "Language · Språk")).font(.headline)
                    Picker(t("Språk", "Language"), selection: Binding(get: { store.language }, set: { store.language = $0 })) {
                        ForEach(AppLanguage.allCases) { Text($0.label).tag($0) }
                    }.pickerStyle(.segmented)
                }.foregroundStyle(Theme.ink).padding(14).signCard()
            }.padding(20)
        }
        .screenBackground()
        .navigationTitle(t("Mer", "More"))
        .toolbar { ToolbarItem(placement: .topBarTrailing) { StarBadge(count: store.stars) } }
        .sheet(isPresented: $showTrips) { TripPickerView() }
    }
    private func link<D: View>(_ dest: D, _ icon: String, _ t: String, _ s: String) -> some View {
        NavigationLink { dest } label: { row(icon, t, s) }.buttonStyle(.plain)
    }
    private func row(_ icon: String, _ t: String, _ s: String) -> some View {
        HStack(spacing: 14) {
            Image(systemName: icon).font(.title2).foregroundStyle(Theme.alpineDeep)
                .frame(width: 48, height: 48).background(Theme.sign, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            VStack(alignment: .leading) { Text(t).font(.headline); Text(s).font(.subheadline).foregroundStyle(Theme.muted) }
            Spacer()
            Image(systemName: "chevron.right").font(.footnote.weight(.bold)).foregroundStyle(Theme.muted)
        }.foregroundStyle(Theme.ink).padding(14).signCard()
    }
}

struct MissionsView: View {
    @Environment(GameStore.self) private var store
    @State private var approving: Mission?
    var body: some View {
        ScrollView {
            LazyVStack(spacing: 10) {
                Text("\(store.progress.missions.count) \(t("av", "of")) \(AppData.missions.count) " + t("oppdrag klare · 5 ⭐ hver", "missions done · 5 ⭐ each"))
                    .font(.subheadline).foregroundStyle(Theme.muted).frame(maxWidth: .infinity, alignment: .leading)
                ForEach(AppData.missions) { m in
                    let done = store.progress.missions.contains(m.id)
                    Button {
                        if !done && store.requireApproval && !store.pin.isEmpty { approving = m }
                        else { withAnimation(.snappy) { store.toggleMission(m.id) } }
                    } label: {
                        HStack(alignment: .top, spacing: 12) {
                            Text(m.icon).font(.title)
                            VStack(alignment: .leading, spacing: 3) {
                                Text(m.title).font(.headline).strikethrough(done)
                                Text(store.missionText(m)).font(.subheadline).foregroundStyle(Theme.muted).multilineTextAlignment(.leading)
                            }
                            Spacer()
                            Image(systemName: done ? "checkmark.circle.fill" : "circle").font(.title2)
                                .foregroundStyle(done ? Theme.good : Theme.muted)
                        }
                        .foregroundStyle(Theme.ink).padding(14).signCard(fill: done ? Theme.sign.opacity(0.3) : Theme.surface)
                    }
                    .buttonStyle(.plain).sensoryFeedback(.success, trigger: done)
                }
            }.padding(20)
        }
        .sheet(item: $approving) { m in
            PinSheet(title: t("Godkjenn oppdrag", "Approve mission"), expected: store.pin) { _ in withAnimation(.snappy) { store.toggleMission(m.id) } }
        }
        .screenBackground().navigationTitle(t("Oppdrag", "Missions"))
        .toolbar { ToolbarItem(placement: .topBarTrailing) { StarBadge(count: store.stars) } }
    }
}

struct PlatesView: View {
    @Environment(GameStore.self) private var store
    var body: some View {
        let route = AppData.plates.filter(\.onRoute), other = AppData.plates.filter { !$0.onRoute }
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Text(t("Finn bilskilt fra disse landene. 2 ⭐ for hvert!", "Spot number plates from these countries. 2 ⭐ each!")).font(.subheadline).foregroundStyle(Theme.muted)
                section(t("På ruta vår", "On our route"), route)
                section(t("Resten av Europa", "The rest of Europe"), other)
            }.padding(20)
        }
        .screenBackground().navigationTitle(t("Skiltjakt", "Sign hunt"))
        .toolbar { ToolbarItem(placement: .topBarTrailing) { StarBadge(count: store.stars) } }
    }
    private func section(_ title: String, _ plates: [Plate]) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(title).font(.headline).foregroundStyle(Theme.ink)
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10), count: 3), spacing: 10) {
                ForEach(plates) { p in
                    let on = store.progress.plates.contains(p.code)
                    Button { withAnimation(.snappy) { store.togglePlate(p.code) } } label: {
                        VStack(spacing: 4) {
                            Text(p.flag).font(.largeTitle)
                            Text(p.code).font(.headline.weight(.heavy)).padding(.horizontal, 10).padding(.vertical, 2)
                                .background(.white, in: Capsule()).overlay(Capsule().strokeBorder(Theme.outline, lineWidth: 1.5)).foregroundStyle(.black)
                            Text(p.country).font(.caption2).lineLimit(1).minimumScaleFactor(0.7)
                        }
                        .foregroundStyle(on ? Theme.alpineDeep : Theme.ink)
                        .frame(maxWidth: .infinity).padding(.vertical, 10)
                        .signCard(fill: on ? Theme.sign : Theme.surface)
                    }
                    .buttonStyle(.plain).sensoryFeedback(.impact, trigger: on)
                }
            }
        }
    }
}

struct JournalView: View {
    @Environment(GameStore.self) private var store
    @State private var adding = false
    var body: some View {
        ScrollView {
            LazyVStack(spacing: 12) {
                if store.progress.journal.isEmpty {
                    VStack(spacing: 8) {
                        Image(systemName: "book.closed.fill").font(.system(size: 44)).foregroundStyle(Theme.sign)
                        Text(t("Ingen sider ennå", "No pages yet")).font(.headline)
                        Text(t("Skriv om det morsomste du har sett i dag. 3 ⭐ per side!", "Write about the funniest thing you saw today. 3 ⭐ per page!")).font(.subheadline).foregroundStyle(Theme.muted).multilineTextAlignment(.center)
                    }.foregroundStyle(Theme.ink).frame(maxWidth: .infinity).padding(30)
                }
                ForEach(store.progress.journal) { e in
                    VStack(alignment: .leading, spacing: 8) {
                        HStack { Text("\(e.country) \(e.mood)").font(.title3); Spacer(); Text(e.date).font(.caption.weight(.semibold)).foregroundStyle(Theme.muted) }
                        Text(e.text).font(.body)
                    }
                    .foregroundStyle(Theme.ink).frame(maxWidth: .infinity, alignment: .leading).padding(16).signCard()
                    .contextMenu { Button(t("Slett", "Delete"), systemImage: "trash", role: .destructive) { store.deleteJournal(e.id) } }
                }
            }.padding(20)
        }
        .screenBackground().navigationTitle(t("Reisedagbok", "Travel diary"))
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                if !store.progress.journal.isEmpty { ShareLink(item: exportText) }
            }
            ToolbarItem(placement: .topBarTrailing) { Button(t("Ny side", "New page"), systemImage: "square.and.pencil") { adding = true } }
        }
        .sheet(isPresented: $adding) { NewJournalView() }
    }
    private var exportText: String {
        let body = store.progress.journal.reversed().map { "\($0.date)   \($0.country) \($0.mood)\n\n\($0.text)\n\n----------------------------------------\n" }.joined(separator: "\n")
        return t("Reisedagbok", "Travel diary") + " – Reisemester\n" + t("\(store.playerName) sin reise til", "\(store.playerName)'s trip to") + " \(store.activeTrip.to.name)\n========================================\n\n" + body
    }
}

struct NewJournalView: View {
    @Environment(GameStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State private var text = ""
    @State private var mood = "😀"
    @State private var country = ""
    private let moods = ["😀", "😃", "😎", "🤩", "😴", "🤢", "🥱", "😍"]
    private var prompts: [String] { [
        t("Hva var det morsomste du så i dag?", "What was the funniest thing you saw today?"),
        t("Hvilket land likte du best så langt – og hvorfor?", "Which country have you liked best so far – and why?"),
        t("Hva spiste dere i dag?", "What did you eat today?"),
        t("Så du noe rart eller kult ut av vinduet?", "Did you see anything strange or cool out of the window?"),
        t("Hva gleder du deg mest til?", "What are you looking forward to most?")] }
    @State private var prompt = ""

    var body: some View {
        NavigationStack {
            Form {
                Section(t("Humør", "Mood")) { Picker(t("Humør", "Mood"), selection: $mood) { ForEach(moods, id: \.self) { Text($0).tag($0) } }.pickerStyle(.segmented) }
                Section(t("Land", "Country")) { Picker(t("Land", "Country"), selection: $country) { ForEach(store.routeCountries) { Text("\($0.flag) \($0.name)").tag($0.flag) } } }
                Section(prompt) { TextEditor(text: $text).frame(minHeight: 140) }
            }
            .navigationTitle(t("Ny side", "New page")).navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button(t("Avbryt", "Cancel")) { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button(t("Lagre", "Save")) { store.addJournal(text: text.trimmingCharacters(in: .whitespacesAndNewlines), mood: mood, country: country); dismiss() }
                        .disabled(text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
            }
            .onAppear { prompt = prompts.randomElement() ?? ""; country = store.routeCountries.first?.flag ?? "🇳🇴" }
        }
    }
}

struct TripPickerView: View {
    @Environment(GameStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State private var building = false
    var body: some View {
        NavigationStack {
            List {
                Section(t("Velg tur", "Choose a trip")) {
                    ForEach(store.trips) { t in
                        Button { store.setActiveTrip(t.id); dismiss() } label: {
                            HStack {
                                Text(t.emoji).font(.title)
                                VStack(alignment: .leading) {
                                    Text(t.name).font(.headline)
                                    Text(t.countryIds.compactMap { AppData.country($0)?.flag }.joined()).font(.subheadline)
                                }
                                Spacer()
                                if t.id == store.activeTripId { Image(systemName: "checkmark.circle.fill").foregroundStyle(Theme.good) }
                            }
                        }
                        .swipeActions { Button(Lang.tr("Slett", "Delete"), role: .destructive) { store.deleteTrip(t.id) } }
                    }
                }
                Section { Button(t("Lag din egen tur", "Create your own trip"), systemImage: "plus.circle.fill") { building = true } }
            }
            .foregroundStyle(Theme.ink)
            .screenBackground()
            .navigationTitle(t("Bytt tur", "Switch trip")).navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button(t("Lukk", "Close")) { dismiss() } } }
            .sheet(isPresented: $building) { TripBuilderView { dismiss() } }
        }
    }
}

struct TripBuilderView: View {
    @Environment(GameStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    var isOnboarding = false
    var onCreated: () -> Void
    @State private var from = ""
    @State private var to = ""
    @State private var chosen: [String] = []
    @State private var mode: TravelMode = .car

    var body: some View {
        NavigationStack {
            Form {
                if isOnboarding {
                    Section {
                        Text(t("Hvor skal dere? Lag din første tur – du kan legge til flere senere.", "Where are you headed? Create your first trip – you can add more later."))
                            .font(.headline)
                    }
                }
                Section(t("Reisemåte", "How are you travelling?")) {
                    Picker(t("Reisemåte", "Travel mode"), selection: $mode) {
                        ForEach(TravelMode.allCases) { Text("\($0.emoji) \($0.label)").tag($0) }
                    }
                }
                Section(t("Reiserute", "Route")) { TextField(t("Fra (f.eks. Oslo)", "From (e.g. Oslo)"), text: $from); TextField(t("Til (f.eks. Roma)", "To (e.g. Rome)"), text: $to) }
                Section(t("Land i rekkefølge (trykk for å velge)", "Countries in order (tap to choose)")) {
                    ForEach(AppData.countries) { c in
                        Button {
                            if let i = chosen.firstIndex(of: c.id) { chosen.remove(at: i) } else { chosen.append(c.id) }
                        } label: {
                            HStack {
                                Text("\(c.flag) \(c.name)")
                                Spacer()
                                if let i = chosen.firstIndex(of: c.id) { Text("\(i + 1)").font(.headline).foregroundStyle(Theme.alpine) }
                            }
                        }.foregroundStyle(Theme.ink)
                    }
                }
            }
            .navigationTitle(t("Lag tur", "Create trip")).navigationBarTitleDisplayMode(.inline)
            .toolbar {
                if !isOnboarding { ToolbarItem(placement: .cancellationAction) { Button(t("Avbryt", "Cancel")) { dismiss() } } }
                ToolbarItem(placement: .confirmationAction) {
                    Button(t("Lagre", "Save")) {
                        let f = from.trimmingCharacters(in: .whitespaces), t = to.trimmingCharacters(in: .whitespaces)
                        let first = AppData.country(chosen.first ?? ""), last = AppData.country(chosen.last ?? "")
                        let trip = Trip(id: "user-\(Int(Date().timeIntervalSince1970))", name: "\(f) → \(t)", emoji: "🧭",
                                        from: Place(name: f, lat: first?.centerLat ?? 0, lon: first?.centerLon ?? 0),
                                        to: Place(name: t, lat: last?.centerLat ?? 0, lon: last?.centerLon ?? 0),
                                        countryIds: chosen, goalStars: max(120, 140 + chosen.count * 20), builtIn: false, mode: mode)
                        store.addTrip(trip); dismiss(); onCreated()
                    }
                    .disabled(from.trimmingCharacters(in: .whitespaces).isEmpty || to.trimmingCharacters(in: .whitespaces).isEmpty || chosen.count < 2)
                }
            }
        }
    }
}
