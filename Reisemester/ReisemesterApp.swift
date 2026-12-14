import SwiftUI

@main
struct ReisemesterApp: App {
    @State private var store = GameStore()
    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(store)
                .tint(Theme.alpine)
        }
    }
}

struct RootView: View {
    @Environment(GameStore.self) private var store
    var body: some View {
        Group {
            if !store.hasSeenWelcome {
                WelcomeView()
            } else if store.playerName.isEmpty {
                IntroView()
            } else if !store.hasTrips {
                TripBuilderView(isOnboarding: true) {}
            } else {
                MainTabs()
            }
        }
        .id(store.language)
        .overlay { ConfettiOverlay(token: store.celebrateToken) }
        .overlay { ToastOverlay() }
        .sensoryFeedback(.success, trigger: store.celebrateToken)
    }
}

struct MainTabs: View {
    var body: some View {
        TabView {
            Tab(t("Hjem", "Home"), systemImage: "house.fill") { NavigationStack { HomeView() } }
            Tab("Bingo", systemImage: "square.grid.4x3.fill") { NavigationStack { BingoListView() } }
            Tab("Quiz", systemImage: "questionmark.circle.fill") { NavigationStack { QuizListView() } }
            Tab(t("Spill", "Games"), systemImage: "gamecontroller.fill") { NavigationStack { GamesView() } }
            Tab(t("Mer", "More"), systemImage: "ellipsis.circle.fill") { NavigationStack { MoreView() } }
        }
    }
}

struct IntroView: View {
    @Environment(GameStore.self) private var store
    @State private var name = ""
    @State private var avatar = "🦊"
    @State private var age = 9
    @FocusState private var focused: Bool
    var body: some View {
        ZStack {
            Theme.canvas.ignoresSafeArea()
            VStack(spacing: 22) {
                Spacer()
                ZStack {
                    RoundedRectangle(cornerRadius: 36, style: .continuous).fill(Theme.alpineDeep)
                        .frame(width: 140, height: 140)
                        .overlay(RoundedRectangle(cornerRadius: 36, style: .continuous).strokeBorder(Theme.sign, lineWidth: 6).padding(8))
                    Image(systemName: "car.side.fill").font(.system(size: 62)).foregroundStyle(Theme.sign)
                }
                Text("Reisemester").font(.system(size: 40, weight: .heavy, design: .rounded)).foregroundStyle(Theme.ink)
                Text(t("Spill og oppgaver for hele reisen – uansett hvor i Europa dere skal!", "Games and challenges for the whole journey – wherever in Europe you're heading!"))
                    .font(.body.weight(.semibold)).foregroundStyle(Theme.muted)
                    .multilineTextAlignment(.center).padding(.horizontal, 30)
                VStack(alignment: .leading, spacing: 8) {
                    Text(t("Hva heter du?", "What's your name?")).font(.headline).foregroundStyle(Theme.ink)
                    TextField(t("Navnet ditt", "Your name"), text: $name)
                        .focused($focused)
                        .textInputAutocapitalization(.words)
                        .submitLabel(.go)
                        .onSubmit(start)
                        .padding(16).foregroundStyle(Theme.ink).signCard()
                }.padding(.horizontal, 24)
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(avatarChoices, id: \.self) { a in
                            Button { avatar = a } label: {
                                Text(a).font(.title).frame(width: 52, height: 52)
                                    .background(avatar == a ? Theme.sign.opacity(0.6) : Theme.surface, in: Circle())
                                    .overlay(Circle().strokeBorder(Theme.outline, lineWidth: avatar == a ? 3 : 1.5))
                            }.buttonStyle(.plain)
                        }
                    }.padding(.horizontal, 24)
                }
                Stepper(t("Alder", "Age") + ": \(age) " + t("år", "years"), value: $age, in: 3...99)
                    .foregroundStyle(Theme.ink).padding(.horizontal, 24)
                Button(t("Start reisen! 🎉", "Start the journey! 🎉"), action: start)
                    .buttonStyle(SignButtonStyle())
                    .disabled(name.trimmingCharacters(in: .whitespaces).isEmpty)
                    .opacity(name.trimmingCharacters(in: .whitespaces).isEmpty ? 0.5 : 1)
                    .padding(.horizontal, 24)
                Spacer()
            }
        }
        .sensoryFeedback(.success, trigger: store.playerName)
    }
    private func start() {
        let n = name.trimmingCharacters(in: .whitespaces)
        if !n.isEmpty {
            store.addMember(name: n, avatar: avatar, age: age)
            store.playerName = n
        }
    }
}

/// Landing page shown once, before the profile and the first "Create trip" screen.
struct WelcomeView: View {
    @Environment(GameStore.self) private var store
    var body: some View {
        ZStack {
            Theme.canvas.ignoresSafeArea()
            ScrollView {
                VStack(spacing: 22) {
                    Spacer(minLength: 24)
                    MascotView(size: 120)
                    Text("Reisemester")
                        .font(.system(size: 42, weight: .heavy, design: .rounded)).foregroundStyle(Theme.ink)
                    Text(t("Spill, quiz og oppdrag for hele familiens reise – helt uten nett.", "Games, quiz and challenges for the whole family's journey – completely offline."))
                        .font(.body.weight(.semibold)).foregroundStyle(Theme.muted)
                        .multilineTextAlignment(.center).padding(.horizontal, 32)
                    VStack(alignment: .leading, spacing: 14) {
                        feature("🎯", t("Reisebingo og quiz", "Travel bingo and quiz"), t("Finn ting på veien og svar på spørsmål om Europa.", "Spot things on the way and answer questions about Europe."))
                        feature("⭐", t("Stjerner for hele familien", "Stars for the whole family"), t("Fotojakt, pauseaktiviteter og belønninger i appen.", "Photo hunts, break activities and rewards in the app."))
                        feature("🧭", t("Lag deres egen tur", "Create your own trip"), t("Velg reisemåte og land – appen fylles med innhold for akkurat deres rute.", "Pick how you travel and your countries – the app fills with content for your exact route."))
                    }.padding(.horizontal, 24)
                    VStack(alignment: .leading, spacing: 8) {
                        Text(t("Språk · Language", "Language · Språk")).font(.headline).foregroundStyle(Theme.ink)
                        Picker(t("Språk", "Language"), selection: Binding(get: { store.language }, set: { store.language = $0 })) {
                            ForEach(AppLanguage.allCases) { Text($0.label).tag($0) }
                        }.pickerStyle(.segmented)
                    }.padding(.horizontal, 24)
                    Button(t("Kom i gang", "Get started")) { store.hasSeenWelcome = true }
                        .buttonStyle(SignButtonStyle())
                        .padding(.horizontal, 24)
                    Text(t("Ingen konto. Alt lagres på denne telefonen.", "No account needed. Everything is saved on this phone."))
                        .font(.caption.weight(.semibold)).foregroundStyle(Theme.muted)
                    Spacer(minLength: 24)
                }
            }
        }
    }
    private func feature(_ emoji: String, _ title: String, _ sub: String) -> some View {
        HStack(spacing: 14) {
            Text(emoji).font(.title).frame(width: 48, height: 48)
                .background(Theme.sign.opacity(0.35), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.headline)
                Text(sub).font(.subheadline).foregroundStyle(Theme.muted)
            }
            Spacer()
        }.foregroundStyle(Theme.ink).padding(14).signCard()
    }
}
