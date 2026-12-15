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
    /// Lives above `.id(store.language)`, so switching language on the start page keeps what was typed.
    @State private var draft = StartDraft()
    var body: some View {
        Group {
            if store.playerName.isEmpty {
                StartView(draft: $draft)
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

/// What the start page has filled in so far.
struct StartDraft {
    var name = ""
    var avatar = "🦊"
    var age = 9
    /// Picked photo (already cropped to 512 × 512), saved when the player is created.
    var photo: Data?
}

/// The one page shown the first time the app opens: language, name, profile picture and age.
struct StartView: View {
    @Environment(GameStore.self) private var store
    @Binding var draft: StartDraft
    @FocusState private var focused: Bool
    private let columns = Array(repeating: GridItem(.flexible(), spacing: 8), count: 5)
    private var valid: Bool { !draft.name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }

    var body: some View {
        ZStack {
            Theme.canvas.ignoresSafeArea()
            ScrollView {
                VStack(spacing: 20) {
                    AvatarBubble(avatar: draft.avatar, photoData: draft.photo, size: 110)
                        .padding(.top, 24)
                        .animation(.spring(duration: 0.3), value: draft.avatar)
                    Text("Reisemester")
                        .font(.system(size: 40, weight: .heavy, design: .rounded)).foregroundStyle(Theme.ink)
                    Text(t("Spill, quiz og oppdrag for hele familiens reise – helt uten nett.", "Games, quiz and challenges for the whole family's journey – completely offline."))
                        .font(.body.weight(.semibold)).foregroundStyle(Theme.muted)
                        .multilineTextAlignment(.center).padding(.horizontal, 32)

                    section(t("Språk · Language", "Language · Språk")) {
                        Picker(t("Språk", "Language"), selection: Binding(get: { store.language }, set: { store.language = $0 })) {
                            ForEach(AppLanguage.allCases) { Text($0.label).tag($0) }
                        }.pickerStyle(.segmented)
                    }

                    section(t("Hva heter du?", "What's your name?")) {
                        TextField(t("Navnet ditt", "Your name"), text: $draft.name)
                            .focused($focused)
                            .textInputAutocapitalization(.words)
                            .submitLabel(.done)
                            .onSubmit { focused = false }
                            .padding(16).foregroundStyle(Theme.ink).signCard()
                    }

                    section(t("Velg profilbilde", "Choose your profile picture")) {
                        LazyVGrid(columns: columns, spacing: 8) {
                            ForEach(avatarChoices, id: \.self) { a in
                                let on = draft.avatar == a
                                Button { draft.avatar = a } label: {
                                    Text(a).font(.title).frame(maxWidth: .infinity).frame(height: 56)
                                        .background(on ? Theme.sign.opacity(0.6) : Theme.surface, in: Circle())
                                        .overlay(Circle().strokeBorder(Theme.outline, lineWidth: on ? 3 : 1.5))
                                }
                                .buttonStyle(.plain)
                                .accessibilityAddTraits(on ? .isSelected : [])
                            }
                        }
                        ProfilePhotoPicker(hasPhoto: draft.photo != nil,
                                           onPicked: { draft.photo = $0 },
                                           onRemove: { draft.photo = nil })
                            .padding(.top, 4)
                    }

                    section(t("Hvor gammel er du?", "How old are you?")) {
                        Stepper(t("Alder: \(draft.age) år", "Age: \(draft.age) years"), value: $draft.age, in: 3...99)
                            .foregroundStyle(Theme.ink)
                        Text(t("Alderen gjør poengtavla rettferdig mellom store og små.", "Age keeps the leaderboard fair between big and small."))
                            .font(.caption.weight(.semibold)).foregroundStyle(Theme.muted)
                    }

                    Button(t("Start reisen! 🎉", "Start the journey! 🎉")) {
                        let ok = store.completeOnboarding(name: draft.name, avatar: draft.avatar, age: draft.age, photo: draft.photo)
                        if ok, draft.photo != nil, store.members.first?.photo == nil {
                            store.toast = Toast(text: t("Klarte ikke å lagre bildet. Du kan legge det til senere.", "Couldn't save the photo. You can add it later."))
                        }
                    }
                    .buttonStyle(SignButtonStyle())
                    .disabled(!valid)
                    .opacity(valid ? 1 : 0.5)
                    .padding(.horizontal, 24)

                    Text(t("Ingen konto. Alt lagres på denne telefonen.", "No account needed. Everything is saved on this phone."))
                        .font(.caption.weight(.semibold)).foregroundStyle(Theme.muted)
                        .padding(.bottom, 24)
                }
            }
            .scrollDismissesKeyboard(.interactively)
        }
        .sensoryFeedback(.success, trigger: store.playerName)
    }

    private func section<Content: View>(_ title: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(title).font(.headline).foregroundStyle(Theme.ink)
            content()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 24)
    }
}
