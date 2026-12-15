import SwiftUI

nonisolated struct Reward: Codable, Identifiable, Hashable, Sendable {
    var id: String
    var emoji: String
    var title: String
    var cost: Int
    static var samples: [Reward] { [
        Reward(id: "r1", emoji: "🍦", title: t("Is ved neste stopp", "Ice cream at the next stop"), cost: 50),
        Reward(id: "r2", emoji: "🎵", title: t("Velg musikken en time", "Choose the music for an hour"), cost: 30),
        Reward(id: "r3", emoji: "🍬", title: t("Velg snacks", "Choose the snacks"), cost: 20),
    ] }
}

nonisolated struct Redemption: Codable, Identifiable, Hashable, Sendable {
    var id: String
    var memberId: String
    var rewardTitle: String
    var emoji: String
    var cost: Int
    var date: Date
}

extension GameStore {
    func spent(_ m: FamilyMember) -> Int { redemptions.filter { $0.memberId == m.id }.reduce(0) { $0 + $1.cost } }
    func balance(_ m: FamilyMember) -> Int { max(0, rawPoints(m, today: false) - spent(m)) }

    @discardableResult
    func redeem(_ r: Reward, for m: FamilyMember) -> Bool {
        guard balance(m) >= r.cost else { return false }
        redemptions.insert(Redemption(id: UUID().uuidString, memberId: m.id, rewardTitle: r.title, emoji: r.emoji, cost: r.cost, date: Date()), at: 0)
        celebrateToken += 1
        toast = Toast(text: "\(r.emoji) \(r.title)!")
        return true
    }
}

// MARK: - PIN

struct PinSheet: View {
    @Environment(\.dismiss) private var dismiss
    let title: String
    /// nil = choose a new PIN (entered twice)
    let expected: String?
    let onSuccess: (String) -> Void
    @State private var entry = ""
    @State private var first = ""
    @State private var message = ""
    @State private var shake = 0

    var body: some View {
        NavigationStack {
            VStack(spacing: 24) {
                Spacer()
                Image(systemName: "lock.fill").font(.system(size: 40)).foregroundStyle(Theme.alpine)
                Text(prompt).font(.title3.weight(.bold)).foregroundStyle(Theme.ink).multilineTextAlignment(.center)
                HStack(spacing: 16) {
                    ForEach(0..<4, id: \.self) { i in
                        Circle().fill(i < entry.count ? Theme.alpine : Color.clear)
                            .frame(width: 18, height: 18).overlay(Circle().strokeBorder(Theme.outline, lineWidth: 2))
                    }
                }
                .modifier(Shake(amount: CGFloat(shake)))
                Text(message).font(.footnote.weight(.semibold)).foregroundStyle(Theme.bad).frame(height: 18)
                VStack(spacing: 12) {
                    ForEach([["1", "2", "3"], ["4", "5", "6"], ["7", "8", "9"], ["", "0", "⌫"]], id: \.self) { row in
                        HStack(spacing: 12) {
                            ForEach(row, id: \.self) { k in
                                if k.isEmpty { Color.clear.frame(width: 76, height: 56) }
                                else {
                                    Button { press(k) } label: {
                                        Text(k).font(.title2.weight(.bold)).foregroundStyle(Theme.ink)
                                            .frame(width: 76, height: 56).signCard()
                                    }.buttonStyle(.plain)
                                }
                            }
                        }
                    }
                }
                Spacer()
            }
            .frame(maxWidth: .infinity).screenBackground()
            .navigationTitle(title).navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(t("Avbryt", "Cancel")) { dismiss() } } }
            .sensoryFeedback(.error, trigger: shake)
        }
    }

    private var prompt: String {
        if expected != nil { return t("Skriv inn foreldrekoden", "Enter the parent code") }
        return first.isEmpty ? t("Velg en kode på 4 siffer", "Choose a 4-digit code") : t("Skriv koden en gang til", "Enter the code again")
    }

    private func press(_ k: String) {
        message = ""
        if k == "⌫" { if !entry.isEmpty { entry.removeLast() }; return }
        guard entry.count < 4 else { return }
        entry += k
        guard entry.count == 4 else { return }
        if let expected {
            if entry == expected { dismiss(); onSuccess(entry) }
            else { entry = ""; message = t("Feil kode", "Wrong code"); withAnimation(.default) { shake += 1 } }
        } else if first.isEmpty {
            first = entry; entry = ""
        } else if first == entry {
            dismiss(); onSuccess(entry)
        } else {
            first = ""; entry = ""; message = t("Kodene var ikke like. Prøv igjen.", "The codes didn't match. Try again."); withAnimation(.default) { shake += 1 }
        }
    }
}

struct Shake: GeometryEffect {
    var amount: CGFloat
    var animatableData: CGFloat { get { amount } set { amount = newValue } }
    func effectValue(size: CGSize) -> ProjectionTransform {
        ProjectionTransform(CGAffineTransform(translationX: 10 * sin(amount * .pi * 3), y: 0))
    }
}

// MARK: - Rewards (kids)

struct RewardsView: View {
    @Environment(GameStore.self) private var store
    @State private var gate = false
    @State private var createPin = false
    @State private var showPanel = false
    @State private var pending: Reward?

    var body: some View {
        let m = store.activeMember
        ScrollView {
            VStack(spacing: 14) {
                if let m {
                    HStack(spacing: 14) {
                        AvatarBubble(avatar: m.avatar, photo: store.photoURL(for: m), size: 60)
                        VStack(alignment: .leading) {
                            Text(t("\(m.name) har", "\(m.name) has")).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.muted)
                            HStack(spacing: 4) { Text("\(store.balance(m))").font(.system(size: 36, weight: .heavy, design: .rounded)); Image(systemName: "star.fill").foregroundStyle(Theme.sign) }
                        }
                        Spacer()
                    }.foregroundStyle(Theme.ink).padding(14).signCard()
                }
                Text(t("Bytt stjerner mot belønninger. En voksen godkjenner med kode.", "Swap stars for rewards. A grown-up approves with a code."))
                    .font(.subheadline).foregroundStyle(Theme.muted).frame(maxWidth: .infinity, alignment: .leading)
                if store.rewards.isEmpty {
                    Text(t("Ingen belønninger ennå. Be en voksen legge til noen i foreldrepanelet.", "No rewards yet. Ask a grown-up to add some in the parent panel.")).font(.subheadline).foregroundStyle(Theme.muted).padding(20)
                }
                ForEach(store.rewards) { r in
                    let can = (m.map { store.balance($0) } ?? 0) >= r.cost
                    HStack(spacing: 12) {
                        Text(r.emoji).font(.system(size: 36))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(r.title).font(.headline)
                            HStack(spacing: 3) { Text("\(r.cost)"); Image(systemName: "star.fill").foregroundStyle(Theme.sign) }.font(.subheadline.weight(.bold)).foregroundStyle(Theme.muted)
                        }
                        Spacer()
                        Button(can ? t("Løs inn", "Redeem") : t("For få ⭐", "Not enough ⭐")) { confirm(r) }
                            .font(.subheadline.weight(.bold)).buttonStyle(.borderedProminent).tint(Theme.alpine).disabled(!can)
                    }
                    .foregroundStyle(Theme.ink).padding(14).signCard()
                }
                if !store.redemptions.isEmpty {
                    Text(t("Innløst", "Redeemed")).font(.headline).foregroundStyle(Theme.ink).frame(maxWidth: .infinity, alignment: .leading).padding(.top, 8)
                    ForEach(store.redemptions.prefix(8)) { h in
                        let who = store.members.first { $0.id == h.memberId }
                        HStack {
                            Text("\(h.emoji) \(h.rewardTitle)"); Spacer()
                            if let who { AvatarBubble(avatar: who.avatar, photo: store.photoURL(for: who), size: 26) }
                            Text("−\(h.cost) ⭐").foregroundStyle(Theme.muted)
                        }
                            .font(.subheadline).foregroundStyle(Theme.ink).padding(12).signCard()
                    }
                }
            }.padding(20)
        }
        .screenBackground().navigationTitle(t("Belønninger", "Rewards"))
        .toolbar { ToolbarItem(placement: .topBarTrailing) { Button(t("Foreldre", "Parents"), systemImage: "lock.fill") { open() } } }
        .sheet(isPresented: $gate) { PinSheet(title: t("Foreldrepanel", "Parent panel"), expected: store.pin) { _ in showPanel = true } }
        .sheet(isPresented: $createPin) { PinSheet(title: t("Ny foreldrekode", "New parent code"), expected: nil) { store.pin = $0; showPanel = true } }
        .sheet(isPresented: $showPanel) { ParentPanel() }
        .sheet(item: $pending) { r in
            PinSheet(title: t("Godkjenn", "Approve"), expected: store.pin) { _ in if let m = store.activeMember { store.redeem(r, for: m) } }
        }
    }

    private func confirm(_ r: Reward) {
        // With no PIN set, redeem straight away.
        if store.pin.isEmpty { if let m = store.activeMember { store.redeem(r, for: m) } } else { pending = r }
    }
    private func open() { if store.pin.isEmpty { createPin = true } else { gate = true } }
}

// MARK: - Parent panel

struct ParentPanel: View {
    @Environment(GameStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State private var editing: Reward?
    @State private var adding = false
    @State private var changePin = false

    var body: some View {
        @Bindable var store = store
        NavigationStack {
            List {
                Section {
                    Toggle(t("Oppdrag må godkjennes med kode", "Missions need approval with a code"), isOn: $store.requireApproval)
                } footer: { Text(t("Når dette er på, må en voksen skrive koden før et oppdrag blir regnet som gjort.", "When this is on, a grown-up must enter the code before a mission counts as done.")) }

                Section(t("Stjernesaldo", "Star balance")) {
                    ForEach(store.members) { m in
                        HStack(spacing: 10) {
                            AvatarBubble(avatar: m.avatar, photo: store.photoURL(for: m), size: 32)
                            Text(m.name); Spacer(); Text("\(store.balance(m)) ⭐").fontWeight(.bold)
                        }
                    }
                }
                Section(t("Belønninger", "Rewards")) {
                    ForEach(store.rewards) { r in
                        Button { editing = r } label: {
                            HStack { Text("\(r.emoji) \(r.title)"); Spacer(); Text("\(r.cost) ⭐").foregroundStyle(.secondary) }
                        }.foregroundStyle(Theme.ink)
                    }
                    .onDelete { store.rewards.remove(atOffsets: $0) }
                    Button(t("Ny belønning", "New reward"), systemImage: "plus.circle.fill") { adding = true }
                }
                Section { Button(t("Bytt foreldrekode", "Change parent code")) { changePin = true } }
            }
            .navigationTitle(t("Foreldrepanel", "Parent panel")).navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button(t("Ferdig", "Done")) { dismiss() } } }
            .sheet(isPresented: $adding) { RewardEditor(reward: nil) }
            .sheet(item: $editing) { RewardEditor(reward: $0) }
            .sheet(isPresented: $changePin) { PinSheet(title: t("Ny foreldrekode", "New parent code"), expected: nil) { store.pin = $0 } }
        }
    }
}

struct RewardEditor: View {
    @Environment(GameStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    let reward: Reward?
    @State private var title = ""
    @State private var emoji = "🎁"
    @State private var cost = 30
    private let emojis = ["🍦", "🎵", "🍬", "🎮", "🍕", "📺", "🎁", "⏰", "🧸", "🎈"]

    var body: some View {
        NavigationStack {
            Form {
                Section(t("Hva får de?", "What do they get?")) { TextField(t("F.eks. Is ved neste stopp", "E.g. Ice cream at the next stop"), text: $title) }
                Section(t("Symbol", "Symbol")) {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack { ForEach(emojis, id: \.self) { e in
                            Button { emoji = e } label: {
                                Text(e).font(.title).padding(6).background(emoji == e ? Theme.sign.opacity(0.5) : .clear, in: Circle())
                            }.buttonStyle(.plain)
                        } }
                    }
                }
                Section(t("Pris", "Price")) { Stepper(t("\(cost) stjerner", "\(cost) stars"), value: $cost, in: 5...500, step: 5) }
            }
            .navigationTitle(reward == nil ? t("Ny belønning", "New reward") : t("Rediger", "Edit")).navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button(t("Avbryt", "Cancel")) { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button(t("Lagre", "Save")) {
                        let trimmed = title.trimmingCharacters(in: .whitespaces)
                        if let r = reward, let i = store.rewards.firstIndex(of: r) { store.rewards[i] = Reward(id: r.id, emoji: emoji, title: trimmed, cost: cost) }
                        else { store.rewards.append(Reward(id: UUID().uuidString, emoji: emoji, title: trimmed, cost: cost)) }
                        dismiss()
                    }.disabled(title.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
            .onAppear { if let r = reward { title = r.title; emoji = r.emoji; cost = r.cost } }
        }
    }
}
