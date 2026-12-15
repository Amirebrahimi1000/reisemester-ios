import SwiftUI

struct HomeView: View {
    @Environment(GameStore.self) private var store
    @State private var showTrips = false
    @State private var showWho = false
    @State private var confirmReset = false
    @State private var fetcher = LocationFetcher()
    @State private var showPause = false

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                hero
                routeMeter
                nextUpCard
                LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
                    NavigationLink { GamesView() } label: { tile("gamecontroller.fill", t("Spill", "Games"), t("10 spill", "10 games"), Theme.coral) }
                    NavigationLink { LeaderboardView() } label: { tile("trophy.fill", t("Poengtavle", "Leaderboard"), t("Dagens vinner", "Today's winner"), Theme.grape) }
                    NavigationLink { CountriesView() } label: { tile("globe.europe.africa.fill", t("Land", "Countries"), "\(store.progress.countries.count) \(t("av", "of")) \(store.routeCountries.count)", Theme.mint) }
                    NavigationLink { BadgesView() } label: { tile("rosette", t("Merker", "Badges"), "\(store.badges.filter(\.done).count) \(t("av", "of")) \(store.badges.count)", Theme.sign, dark: true, badge: store.hasNewBadges) }
                    NavigationLink { MissionsView() } label: { tile("flag.checkered", t("Oppdrag", "Missions"), "\(store.progress.missions.count) \(t("av", "of")) \(AppData.missions.count)", Theme.sky) }
                    Group {
                        if store.activeTrip.displayMode.isCar {
                            NavigationLink { PlatesView() } label: { tile("car.fill", t("Skiltjakt", "Sign hunt"), "\(store.progress.plates.count) \(t("av", "of")) \(AppData.plates.count)", Theme.alpineDeep) }
                        } else {
                            NavigationLink { PhotoHuntView() } label: { tile("camera.fill", t("Finn-lista", "Spot list"), t("Fotojakt på turen", "Photo hunt on the trip"), Theme.alpineDeep) }
                        }
                    }
                }
                NavigationLink { PhotoHuntView() } label: { tile("camera.fill", t("Fotojakt", "Photo hunt"), "\(store.progress.photos.count) " + t("bilder", "photos"), Theme.grape) }
                Button { showPause = true } label: {
                    HStack(spacing: 12) {
                        Image(systemName: "tree.fill").font(.title3).foregroundStyle(.white)
                            .frame(width: 44, height: 44).background(Theme.mint, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        VStack(alignment: .leading, spacing: 1) {
                            Text(t("Vi tar pause", "Time for a break")).font(.headline)
                            Text(t("Utendørsutfordringer for stoppene", "Outdoor challenges for your stops")).font(.caption.weight(.semibold)).foregroundStyle(Theme.muted)
                        }
                        Spacer()
                        Text("\(store.progress.pauses.count) " + t("gjort", "done")).font(.caption.weight(.bold)).foregroundStyle(Theme.muted)
                        Image(systemName: "chevron.right").font(.footnote.weight(.bold)).foregroundStyle(Theme.muted)
                    }.foregroundStyle(Theme.ink).padding(12).signCard()
                }.buttonStyle(.plain)
                NavigationLink { JournalView() } label: {
                    HStack(spacing: 12) {
                        Image(systemName: "book.closed.fill").font(.title3).foregroundStyle(.white)
                            .frame(width: 44, height: 44).background(Theme.coral.opacity(0.9), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        Text(t("Reisedagbok", "Travel diary")).font(.headline)
                        Spacer()
                        Text("\(store.progress.journal.count) " + t("sider", "pages")).font(.subheadline.weight(.bold)).foregroundStyle(Theme.muted)
                        Image(systemName: "chevron.right").font(.footnote.weight(.bold)).foregroundStyle(Theme.muted)
                    }.foregroundStyle(Theme.ink).padding(12).signCard()
                }
                visited
                distanceCard
                Button(t("Nullstill denne turen", "Reset this trip"), role: .destructive) { confirmReset = true }
                    .font(.footnote).padding(.top, 6)
            }
            .padding(20)
        }
        .screenBackground()
        .navigationTitle("Reisemester")
        .toolbar { ToolbarItem(placement: .topBarTrailing) { StarBadge(count: store.stars) } }
        .sheet(isPresented: $showTrips) { TripPickerView() }
        .sheet(isPresented: $showWho) { WhoPlaysSheet() }
        .sheet(isPresented: $showPause) { PauseSheet() }
        .confirmationDialog(t("Nullstille stjerner og spillframgang", "Reset stars and game progress") + " \(store.activeTrip.name)? " + t("Reisedagboka og poengtavla beholdes.", "Your diary and leaderboard are kept."), isPresented: $confirmReset, titleVisibility: .visible) {
            Button(t("Nullstill", "Reset"), role: .destructive) { store.resetTrip() }
        }
    }

    // MARK: Hero

    private var mascotLine: String {
        let n = store.activeName
        if store.stars == 0 { return t("Hei", "Hi") + " \(n)! " + t("Jeg er Rasmus Rev. Skal vi samle den første stjernen sammen?", "I'm Rasmus the Fox. Shall we earn our first star together?") }
        if store.progress.countries.count == store.routeCountries.count && !store.routeCountries.isEmpty { return "Wow, \(n)! " + t("Dere har vært i alle landene! 🌍", "You've visited every country! 🌍") }
        if store.stars >= store.goalStars { return t("Dere er framme! Du er en ekte Reisemester", "You've arrived! You're a true Travel Master") + ", \(n)! 🏆" }
        return [t("Kjempebra", "Great going") + ", \(n)! " + t("Vi har", "We have") + " \(store.stars) " + t("stjerner nå ⭐", "stars now ⭐"), t("Hva skal vi finne på nå", "What shall we do next") + ", \(n)?", t("Lurer på hva som venter i neste land? 🤔", "Wonder what's waiting in the next country? 🤔")][store.stars % 3]
    }

    private var hero: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(alignment: .top, spacing: 12) {
                MascotView(size: 70)
                Text(mascotLine)
                    .font(.subheadline.weight(.semibold)).foregroundStyle(Theme.fixedInk)
                    .padding(12).frame(maxWidth: .infinity, alignment: .leading)
                    .background(.white, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
            }
            HStack {
                Button { showWho = true } label: {
                    HStack(spacing: 8) {
                        if let m = store.activeMember, let url = store.photoURL(for: m) {
                            AvatarBubble(avatar: m.avatar, photo: url, size: 32)
                        } else {
                            Text(store.activeMember?.avatar ?? "🦊").font(.title2)
                        }
                        Text(t("Hei", "Hi") + ", \(store.activeName)!").font(.title3.weight(.heavy))
                        Image(systemName: "chevron.up.chevron.down").font(.caption.weight(.bold))
                    }
                    .padding(.horizontal, 14).padding(.vertical, 8)
                    .background(.white.opacity(0.22), in: Capsule())
                }
                Spacer()
                Button { showTrips = true } label: {
                    HStack(spacing: 4) { Text("\(store.activeTrip.emoji) \(store.activeTrip.name)").lineLimit(1); Image(systemName: "chevron.down").font(.caption2.weight(.bold)) }
                        .font(.footnote.weight(.bold))
                }
            }
            .foregroundStyle(.white)
        }
        .padding(18)
        .background(LinearGradient(colors: [Theme.alpineDeep, Color(red: 0.2, green: 0.5, blue: 0.85)], startPoint: .topLeading, endPoint: .bottomTrailing),
                    in: RoundedRectangle(cornerRadius: 28, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 28, style: .continuous).strokeBorder(Theme.outline, lineWidth: 2))
    }

    // MARK: Progress

    private var routeMeter: some View {
        let pct = min(1, Double(store.stars) / Double(max(store.goalStars, 1)))
        return VStack(alignment: .leading, spacing: 14) {
            HStack(alignment: .firstTextBaseline) {
                Text("\(store.stars)").font(.system(size: 60, weight: .heavy, design: .rounded)).contentTransition(.numericText())
                Image(systemName: "star.fill").font(.title).foregroundStyle(Theme.sign)
                Spacer()
                VStack(alignment: .trailing) {
                    Text(t("Nivå", "Level") + " \(store.level.number)").font(.caption.weight(.bold)).foregroundStyle(Theme.muted)
                    Text(store.level.name).font(.headline)
                }
            }
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule().fill(Theme.canvas).frame(height: 18)
                    Capsule().fill(LinearGradient(colors: [Theme.sign, Theme.coral], startPoint: .leading, endPoint: .trailing))
                        .frame(width: max(18, geo.size.width * pct), height: 18)
                    Text(store.activeTrip.displayMode.emoji).font(.title2)
                        .offset(x: max(0, min(geo.size.width - 30, geo.size.width * pct - 30)), y: -20)
                }
                .animation(.spring(duration: 0.6), value: pct)
            }
            .frame(height: 36)
            HStack {
                Text("🏁 \(store.activeTrip.from.name)"); Spacer(); Text("\(store.activeTrip.to.name) 🏖️")
            }.font(.footnote.weight(.semibold)).foregroundStyle(Theme.muted)
            Text(pct < 1 ? "\(Int(pct * 100)) % " + t("framme – samle stjerner så kommer dere nærmere!", "there – earn stars to get closer!") : "🎉 " + t("Framme ved", "Arrived at") + " \(store.activeTrip.to.name)!")
                .font(.subheadline).foregroundStyle(Theme.ink)
        }
        .foregroundStyle(Theme.ink)
        .padding(18).signCard()
    }

    // MARK: Next up

    private var nextUp: (emoji: String, title: String, sub: String, dest: AnyView) {
        let p = store.progress
        if p.countries.isEmpty { return ("📍", t("Sjekk inn i første land", "Check in to your first country"), t("Trykk når dere krysser grensa! +3 ⭐", "Tap when you cross the border! +3 ⭐"), AnyView(CountriesView())) }
        if p.bingo.isEmpty { return ("🎯", t("Start reisebingo", "Start travel bingo"), t("Finn ting ute av vinduet", "Spot things out of the window"), AnyView(BingoListView())) }
        if store.quizAnswered == 0 { return ("❓", t("Ta en quiz", "Take a quiz"), t("2 ⭐ for hvert riktige svar", "2 ⭐ for every correct answer"), AnyView(QuizListView())) }
        if p.missions.isEmpty { return ("🏁", t("Prøv et oppdrag", "Try a mission"), t("5 ⭐ for hvert", "5 ⭐ each"), AnyView(MissionsView())) }
        return ("🎮", t("Spill noe sammen", "Play something together"), t("Hvem vinner i dag?", "Who wins today?"), AnyView(GamesView()))
    }

    private var nextUpCard: some View {
        let n = nextUp
        return NavigationLink { n.dest } label: {
            HStack(spacing: 14) {
                Text(n.emoji).font(.system(size: 44))
                VStack(alignment: .leading, spacing: 3) {
                    Text(t("NESTE TING Å GJØRE", "NEXT THING TO DO")).font(.caption2.weight(.heavy)).opacity(0.7)
                    Text(n.title).font(.title3.weight(.heavy))
                    Text(n.sub).font(.subheadline.weight(.semibold))
                }
                Spacer()
                Image(systemName: "arrow.right.circle.fill").font(.title).foregroundStyle(Theme.fixedInk)
            }
            .foregroundStyle(Theme.fixedInk).padding(16)
            .background(Theme.sign, in: RoundedRectangle(cornerRadius: Theme.radius, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: Theme.radius, style: .continuous).strokeBorder(Theme.fixedInk, lineWidth: 2))
        }
        .buttonStyle(.plain)
    }

    private func tile(_ icon: String, _ title: String, _ sub: String, _ color: Color, dark: Bool = false, badge: Bool = false) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            ZStack(alignment: .topTrailing) {
                Image(systemName: icon).font(.title2.weight(.bold)).foregroundStyle(dark ? Theme.fixedInk : .white)
                    .frame(width: 50, height: 50).background(color, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                if badge {
                    Circle().fill(Theme.bad).frame(width: 14, height: 14)
                        .overlay(Circle().strokeBorder(.white, lineWidth: 2)).offset(x: 5, y: -5)
                }
            }
            VStack(alignment: .leading, spacing: 1) {
                Text(title).font(.headline)
                Text(sub).font(.caption.weight(.semibold)).foregroundStyle(Theme.muted)
            }
        }
        .foregroundStyle(Theme.ink)
        .frame(maxWidth: .infinity, alignment: .leading).padding(14).signCard()
    }

    private var visited: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("🌍 " + t("Vi har vært i", "We've visited") + " \(store.progress.countries.count) \(t("av", "of")) \(store.routeCountries.count) " + t("land", "countries")).font(.subheadline.weight(.bold))
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 10) {
                    ForEach(store.routeCountries) { c in
                        Text(c.flag).font(.largeTitle).opacity(store.progress.countries.contains(c.id) ? 1 : 0.25)
                    }
                }
            }
        }
        .foregroundStyle(Theme.ink)
        .frame(maxWidth: .infinity, alignment: .leading).padding(16).signCard()
    }

    private var distanceCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            Button { fetcher.request() } label: {
                Label(fetcher.state == .working ? t("Finner posisjonen …", "Finding your position…") : t("Hvor langt igjen?", "How far to go?"), systemImage: "location.north.line.fill")
            }.buttonStyle(SignButtonStyle(tint: Theme.sign, foreground: Theme.fixedInk)).disabled(fetcher.state == .working)
            switch fetcher.state {
            case .got(let lat, let lon):
                Text(distanceText(lat: lat, lon: lon))
                    .font(.subheadline.weight(.bold)).foregroundStyle(Theme.ink)
            case .denied: Text(t("Posisjon er avslått i Innstillinger.", "Location is turned off in Settings.")).font(.footnote).foregroundStyle(Theme.muted)
            case .failed: Text(t("Fant ikke posisjonen. Prøv igjen.", "Couldn't find your position. Try again.")).font(.footnote).foregroundStyle(Theme.muted)
            default: EmptyView()
            }
        }
    }

    private func distanceText(lat: Double, lon: Double) -> String {
        let dest = store.activeTrip.to
        let km = Int(haversineKm(lat, lon, dest.lat, dest.lon).rounded())
        if km < 5 { return "🎉 " + t("Dere er framme ved", "You've arrived at") + " \(dest.name)!" }
        let approx = t("Ca.", "About")
        let asCrow = t("luftlinje til", "as the crow flies to")
        return "\(approx) \(km) km \(asCrow) \(dest.name)"
    }
}
