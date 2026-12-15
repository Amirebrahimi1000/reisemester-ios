import SwiftUI

struct CountriesView: View {
    @Environment(GameStore.self) private var store
    @State private var selected: Country?
    @State private var fetcher = LocationFetcher()
    @State private var message = ""
    @State private var found = false

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                gpsCard
                Text(t("Sjekk inn i hvert land dere kjører gjennom og få 3 ⭐ for hvert!", "Check in to every country you pass through and get 3 ⭐ for each!"))
                    .font(.subheadline).foregroundStyle(Theme.muted).frame(maxWidth: .infinity, alignment: .leading)
                ForEach(store.routeCountries) { c in
                    let done = store.progress.countries.contains(c.id)
                    Button { selected = c } label: {
                        HStack(spacing: 14) {
                            Text(c.flag).font(.system(size: 40))
                            VStack(alignment: .leading, spacing: 2) {
                                Text(c.name).font(.headline)
                                Text(t("Hovedstad: \(c.capital)", "Capital: \(c.capital)")).font(.subheadline).foregroundStyle(Theme.muted)
                            }
                            Spacer()
                            Image(systemName: done ? "checkmark.circle.fill" : "circle").font(.title2)
                                .foregroundStyle(done ? Theme.good : Theme.muted)
                        }
                        .foregroundStyle(Theme.ink).padding(14).signCard()
                    }
                    .buttonStyle(.plain)
                }
            }.padding(20)
        }
        .screenBackground()
        .navigationTitle(t("Grenseland", "Border countries"))
        .toolbar { ToolbarItem(placement: .topBarTrailing) { StarBadge(count: store.stars) } }
        .sheet(item: $selected) { CountryDetailView(country: $0) }
        .onChange(of: fetcher.state) { _, s in handle(s) }
        .sensoryFeedback(.success, trigger: found)
    }

    private var gpsCard: some View {
        VStack(spacing: 10) {
            Button { message = ""; fetcher.request() } label: {
                Label(fetcher.state == .working ? t("Finner posisjonen …", "Finding your position…") : t("📍 Jeg er her nå!", "📍 I'm here now!"), systemImage: "location.fill")
            }
            .buttonStyle(SignButtonStyle()).disabled(fetcher.state == .working)
            if !message.isEmpty {
                Text(message).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.ink).multilineTextAlignment(.center)
            }
        }
    }

    private func handle(_ s: LocationFetcher.State) {
        switch s {
        case .got(let lat, let lon):
            if let c = Geo.detectCountry(lat: lat, lon: lon, among: store.routeCountries) {
                let first = !store.progress.countries.contains(c.id)
                store.checkIn(c.id)
                store.unlockAchievement("gps-\(c.id)")
                message = first ? t("Velkommen til \(c.name)! \(c.flag) Du er sjekket inn.", "Welcome to \(c.name)! \(c.flag) You're checked in.") : t("Du er i \(c.name) \(c.flag) – allerede sjekket inn.", "You're in \(c.name) \(c.flag) – already checked in.")
                found.toggle()
            } else {
                message = t("Du er utenfor ruta vår akkurat nå. Prøv igjen når dere har krysset en grense!", "You're outside our route right now. Try again once you've crossed a border!")
            }
        case .denied: message = t("Posisjon er avslått. Slå på i Innstillinger, eller sjekk inn manuelt under.", "Location is turned off. Turn it on in Settings, or check in by hand below.")
        case .failed: message = t("Fant ikke posisjonen. Prøv igjen, eller sjekk inn manuelt.", "Couldn't find your position. Try again, or check in by hand.")
        default: break
        }
    }
}

struct CountryDetailView: View {
    @Environment(GameStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    let country: Country
    @State private var factIndex = 0

    var body: some View {
        let done = store.progress.countries.contains(country.id)
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    Text(country.flag).font(.system(size: 90))
                    if let scenes = Self.scenes[country.id] {
                        Text(scenes).font(.largeTitle)
                    }
                    Text(country.name).font(.system(size: 34, weight: .heavy, design: .rounded)).foregroundStyle(Theme.ink)
                    VStack(spacing: 0) {
                        row(t("Hovedstad", "Capital"), country.capital, "building.columns.fill")
                        row(t("Språk", "Language"), country.language, "character.bubble.fill")
                        row(t("Valuta", "Currency"), country.currency, "eurosign.circle.fill")
                        row(t("Spis", "Eat"), country.eat, "fork.knife")
                        row(t("Skilt", "Number plate"), country.plate, "car.fill")
                    }.signCard()
                    VStack(spacing: 6) {
                        Text(country.hello).font(.system(size: 34, weight: .heavy, design: .rounded)).foregroundStyle(Theme.alpine)
                        Text(country.helloTip).font(.subheadline).foregroundStyle(Theme.muted)
                    }.frame(maxWidth: .infinity).padding(16).signCard()
                    Button { Speaker.greet(country) } label: { Label(t("Hør hilsenen", "Hear the greeting"), systemImage: "speaker.wave.2.fill") }
                        .buttonStyle(SignButtonStyle(tint: Theme.sign, foreground: Theme.alpineDeep))
                    VStack(alignment: .leading, spacing: 10) {
                        Text(t("Her ligger \(country.name) i Europa", "This is where \(country.name) is in Europe")).font(.headline)
                        CountryMapView(id: country.id, routeIds: store.activeTrip.countryIds)
                            .frame(height: 220).clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                        Text(t("Landets form", "The country's shape")).font(.headline)
                        SilhouetteView(id: country.id).frame(height: 120).frame(maxWidth: .infinity)
                    }
                    .foregroundStyle(Theme.ink).frame(maxWidth: .infinity, alignment: .leading).padding(16).signCard()
                    VStack(alignment: .leading, spacing: 10) {
                        Text(t("Visste du at …", "Did you know…")).font(.headline)
                        Text(country.facts[factIndex % max(country.facts.count, 1)]).font(.body).id(factIndex)
                            .transition(.opacity)
                        Button(t("Nytt fakta", "New fact")) { withAnimation { factIndex += 1 } }
                            .buttonStyle(SignButtonStyle(tint: Theme.sign, foreground: Theme.alpineDeep))
                    }
                    .foregroundStyle(Theme.ink).frame(maxWidth: .infinity, alignment: .leading).padding(16).signCard()
                    Button(done ? t("Du har sjekket inn ✓", "You're checked in ✓") : t("Sjekk inn her (+3 ⭐)", "Check in here (+3 ⭐)")) { store.checkIn(country.id) }
                        .buttonStyle(SignButtonStyle(tint: done ? Theme.good : Theme.alpineDeep)).disabled(done)
                        .sensoryFeedback(.success, trigger: done)
                }.padding(20)
            }
            .screenBackground()
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button(t("Lukk", "Close")) { dismiss() } } }
            .navigationBarTitleDisplayMode(.inline)
        }
        .onAppear { factIndex = Int.random(in: 0..<max(country.facts.count, 1)) }
    }

    static let scenes: [String: String] = [
        "no": "🏔️⛴️🌲🦌", "dk": "🚲🧜‍♀️🌭🧱", "de": "🏰🚗🥨🎄", "be": "🍟🍫🧇🎨", "lu": "🏰🌉🚈💶",
        "fr": "🗼🥐🧀🚴", "ch": "🏔️🍫🐄🧀", "li": "🏰👑🏔️🎿", "it": "🍕🍦🏛️🌅"]

    private func row(_ k: String, _ v: String, _ icon: String) -> some View {
        HStack { Label(k, systemImage: icon).foregroundStyle(Theme.muted); Spacer(); Text(v).fontWeight(.semibold).multilineTextAlignment(.trailing) }
            .font(.subheadline).foregroundStyle(Theme.ink).padding(14)
    }
}
