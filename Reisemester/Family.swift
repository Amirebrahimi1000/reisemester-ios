import SwiftUI

nonisolated struct FamilyMember: Codable, Identifiable, Hashable, Sendable {
    var id: String
    var name: String
    var avatar: String
    var age: Int
    /// File name of a real profile photo in the app's `profiles/` folder, if any.
    /// Optional, so data saved before photos existed decodes unchanged.
    var photo: String? = nil
    var isAdult: Bool { age >= 18 }
    /// Younger players get a bonus so a 6-year-old and a 10-year-old compete on equal terms.
    var factor: Double { age < 7 ? 1.6 : age < 10 ? 1.3 : age < 13 ? 1.1 : 1.0 }
    /// Fair points from raw points. The one formula, for local and remote players alike.
    func fair(_ raw: Int) -> Int { Int((Double(raw) * factor).rounded()) }
}

let avatarChoices = ["🦊", "🐼", "🦁", "🐯", "🐸", "🐵", "🦄", "🐙", "🐶", "🐱", "🦖", "🐰", "🐻", "🐧", "🦉", "🐢", "🚀", "⚽️", "🌈", "🍕"]

extension GameStore {
    var activeMember: FamilyMember? { members.first { $0.id == activeMemberId } ?? members.first }
    var activeName: String { activeMember?.name ?? playerName }

    static func dayKey(_ d: Date = Date()) -> String {
        let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "yyyy-MM-dd"
        return f.string(from: d)
    }

    /// Finishes the start page: creates the first player and marks the welcome as seen.
    /// Returns false (and changes nothing) if the name is blank.
    /// An optional photo is saved for the first player; if it can't be used the player keeps the emoji.
    @discardableResult
    func completeOnboarding(name: String, avatar: String, age: Int, photo: Data? = nil) -> Bool {
        let n = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !n.isEmpty else { return false }
        let a = avatarChoices.contains(avatar) ? avatar : avatarChoices[0]
        let id = addMember(name: n, avatar: a, age: min(max(age, 3), 99))
        if let photo { setMemberPhoto(memberId: id, data: photo) }
        playerName = n
        hasSeenWelcome = true
        return true
    }

    /// Returns the new player's id.
    @discardableResult
    func addMember(name: String, avatar: String, age: Int) -> String {
        let m = FamilyMember(id: UUID().uuidString, name: name, avatar: avatar, age: age)
        members.append(m)
        if members.count == 1 || activeMemberId.isEmpty { activeMemberId = m.id }
        return m.id
    }
    /// Updates name, emoji and age. The photo is left as stored: it only changes through
    /// `setMemberPhoto` / `removeMemberPhoto`, so a stale copy can never point at a deleted file.
    func updateMember(_ m: FamilyMember) {
        guard let i = members.firstIndex(where: { $0.id == m.id }) else { return }
        var updated = m
        updated.photo = members[i].photo
        members[i] = updated
    }
    func deleteMember(_ id: String) {
        guard members.count > 1, let gone = members.first(where: { $0.id == id }) else { return }
        members.removeAll { $0.id == id }
        if activeMemberId == id { activeMemberId = members.first?.id ?? "" }
        if let file = gone.photo { removeProfileFile(file) }
    }

    func rawPoints(_ m: FamilyMember, today: Bool) -> Int {
        let day = Self.dayKey(now())
        let legacy = today ? (legacyLedger[day]?[m.id] ?? 0) : legacyLedger.values.reduce(0) { $0 + ($1[m.id] ?? 0) }
        let earned = credits.values.reduce(0) { sum, trip in
            sum + trip.values.reduce(0) { $0 + ($1.memberId == m.id && (!today || $1.day == day) ? $1.stars : 0) }
        }
        return max(0, legacy + earned)
    }
    func fairPoints(_ m: FamilyMember, today: Bool) -> Int {
        m.fair(rawPoints(m, today: today))
    }
    /// Everyone on the leaderboard: this phone's players (from credits) plus players
    /// imported from other phones (`device` is then the other phone's name).
    func standings(today: Bool) -> [(member: FamilyMember, raw: Int, fair: Int, device: String?)] {
        let local = members.map { (member: $0, raw: rawPoints($0, today: today), fair: fairPoints($0, today: today), device: String?.none) }
        let remote = remotePlayers(today: today).map { (member: $0.member, raw: $0.raw, fair: $0.member.fair($0.raw), device: Optional($0.device)) }
        return (local + remote).sorted { $0.fair > $1.fair }
    }
    /// Average fair points per player, so a team with more players is not favoured.
    func teamAverage(adults: Bool, today: Bool) -> (avg: Double, count: Int) {
        let t = standings(today: today).filter { $0.member.isAdult == adults }
        guard !t.isEmpty else { return (0, 0) }
        return (Double(t.reduce(0) { $0 + $1.fair }) / Double(t.count), t.count)
    }
}

/// A player's picture: the real photo (round, filling the circle) if there is one, otherwise the emoji.
/// Remote players and the QR code only ever have the emoji.
struct AvatarBubble: View {
    let avatar: String
    /// A stored profile photo (`GameStore.photoURL(for:)`).
    var photo: URL? = nil
    /// Photo bytes not saved yet (the start page draft).
    var photoData: Data? = nil
    var size: CGFloat = 56
    var tint: Color = Theme.sign

    private var image: UIImage? {
        if let photoData { return UIImage(data: photoData) }
        if let photo { return ProfilePhoto.image(at: photo) }
        return nil
    }

    var body: some View {
        Group {
            if let image {
                Image(uiImage: image).resizable().scaledToFill()
                    .frame(width: size, height: size)
                    .clipShape(Circle())
                    .accessibilityHidden(true)
            } else {
                Text(avatar).font(.system(size: size * 0.56))
                    .frame(width: size, height: size)
                    .background(tint.opacity(0.35), in: Circle())
            }
        }
        .overlay(Circle().strokeBorder(Theme.outline, lineWidth: 2))
    }
}

// MARK: - Who plays

struct WhoPlaysSheet: View {
    @Environment(GameStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State private var editing: FamilyMember?
    @State private var adding = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    Text(t("Hvem spiller nå? Stjernene du tjener teller på ditt lag.", "Who's playing now? The stars you earn count for your team."))
                        .font(.subheadline).foregroundStyle(Theme.muted).multilineTextAlignment(.center)
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 100), spacing: 12)], spacing: 12) {
                        ForEach(Array(store.members.enumerated()), id: \.element.id) { i, m in
                            let on = store.activeMember?.id == m.id
                            Button { store.activeMemberId = m.id; dismiss() } label: {
                                VStack(spacing: 8) {
                                    AvatarBubble(avatar: m.avatar, photo: store.photoURL(for: m), size: 68, tint: Theme.palette[i % Theme.palette.count])
                                    Text(m.name).font(.headline).lineLimit(1)
                                    Text(m.isAdult ? t("Voksen", "Grown-up") : t("\(m.age) år", "\(m.age) yrs")).font(.caption.weight(.semibold)).foregroundStyle(Theme.muted)
                                }
                                .foregroundStyle(Theme.ink).frame(maxWidth: .infinity).padding(.vertical, 14)
                                .signCard(fill: on ? Theme.sign.opacity(0.3) : Theme.surface)
                            }
                            .buttonStyle(.plain)
                            .contextMenu {
                                Button(t("Rediger", "Edit"), systemImage: "pencil") { editing = m }
                                if store.members.count > 1 { Button(t("Slett", "Delete"), systemImage: "trash", role: .destructive) { store.deleteMember(m.id) } }
                            }
                        }
                        Button { adding = true } label: {
                            VStack(spacing: 8) {
                                Image(systemName: "plus").font(.title.weight(.bold)).foregroundStyle(Theme.alpine)
                                    .frame(width: 68, height: 68).background(Theme.surface, in: Circle())
                                    .overlay(Circle().strokeBorder(Theme.outline, style: StrokeStyle(lineWidth: 2, dash: [5, 4])))
                                Text(t("Ny spiller", "New player")).font(.headline)
                            }
                            .foregroundStyle(Theme.ink).frame(maxWidth: .infinity).padding(.vertical, 14)
                        }.buttonStyle(.plain)
                    }
                    Text(t("Hold inne på en spiller for å endre eller slette.", "Press and hold a player to edit or delete.")).font(.caption).foregroundStyle(Theme.muted)
                }.padding(20)
            }
            .screenBackground()
            .navigationTitle(t("Hvem spiller?", "Who's playing?")).navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button(t("Ferdig", "Done")) { dismiss() } } }
            .sheet(isPresented: $adding) { MemberEditor(member: nil) }
            .sheet(item: $editing) { MemberEditor(member: $0) }
        }
    }
}

struct MemberEditor: View {
    @Environment(GameStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    let member: FamilyMember?
    @State private var name = ""
    @State private var avatar = "🦊"
    @State private var age = 9
    /// Photo change made in this sheet; applied on Save only.
    @State private var photoChange = PhotoChange.unchanged
    private enum PhotoChange { case unchanged, picked(Data), removed }

    private var previewData: Data? { if case .picked(let d) = photoChange { return d } else { return nil } }
    private var previewURL: URL? {
        guard case .unchanged = photoChange, let m = member else { return nil }
        return store.photoURL(for: store.members.first { $0.id == m.id } ?? m)
    }
    private var hasPhoto: Bool { previewData != nil || previewURL != nil }

    var body: some View {
        NavigationStack {
            Form {
                Section(t("Navn", "Name")) { TextField(t("Navn", "Name"), text: $name).textInputAutocapitalization(.words) }
                Section(t("Figur", "Character")) {
                    LazyVGrid(columns: Array(repeating: GridItem(.flexible()), count: 5), spacing: 10) {
                        ForEach(avatarChoices, id: \.self) { a in
                            Button { avatar = a } label: {
                                Text(a).font(.title).frame(width: 52, height: 52)
                                    .background(avatar == a ? Theme.sign.opacity(0.5) : Color.clear, in: Circle())
                                    .overlay(Circle().strokeBorder(avatar == a ? Theme.outline : .clear, lineWidth: 2))
                            }.buttonStyle(.plain)
                        }
                    }
                    HStack(alignment: .top, spacing: 14) {
                        AvatarBubble(avatar: avatar, photo: previewURL, photoData: previewData, size: 64)
                        ProfilePhotoPicker(hasPhoto: hasPhoto,
                                           onPicked: { photoChange = .picked($0) },
                                           onRemove: { photoChange = .removed })
                    }
                    .padding(.vertical, 4)
                }
                Section {
                    Stepper(t("Alder: \(age) år", "Age: \(age) years"), value: $age, in: 3...99)
                } footer: {
                    Text(age >= 18 ? t("Spiller på de voksnes lag.", "Plays on the grown-ups' team.") : t("Spiller på barnas lag. Yngre spillere får litt bonuspoeng på poengtavla, så alle har like sjanse.", "Plays on the kids' team. Younger players get a few bonus points on the scoreboard, so everyone has a fair chance."))
                }
            }
            .navigationTitle(member == nil ? t("Ny spiller", "New player") : t("Rediger", "Edit")).navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button(t("Avbryt", "Cancel")) { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button(t("Lagre", "Save")) {
                        let n = name.trimmingCharacters(in: .whitespaces)
                        let id: String
                        if var m = member { m.name = n; m.avatar = avatar; m.age = age; store.updateMember(m); id = m.id }
                        else { id = store.addMember(name: n, avatar: avatar, age: age) }
                        switch photoChange {
                        case .unchanged: break
                        case .picked(let data):
                            if !store.setMemberPhoto(memberId: id, data: data) {
                                store.toast = Toast(text: t("Klarte ikke å bruke bildet. Prøv et annet.", "Couldn't use that photo. Try another one."))
                            }
                        case .removed: store.removeMemberPhoto(memberId: id)
                        }
                        dismiss()
                    }.disabled(name.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
            .onAppear {
                if let m = member { name = m.name; avatar = m.avatar; age = m.age }
                else { avatar = avatarChoices.first { a in !store.members.contains { $0.avatar == a } } ?? "🦊" }
            }
        }
    }
}

// MARK: - Scoreboard

struct LeaderboardView: View {
    @Environment(GameStore.self) private var store
    @State private var today = true
    @State private var showWho = false
    @State private var showShare = false

    var body: some View {
        let rows = store.standings(today: today)
        let top = rows.first
        ScrollView {
            VStack(spacing: 16) {
                Picker(t("Periode", "Period"), selection: $today) { Text(t("I dag", "Today")).tag(true); Text(t("Totalt", "Total")).tag(false) }.pickerStyle(.segmented)

                winnerCard(top)
                teamCard
                VStack(spacing: 10) {
                    ForEach(Array(rows.enumerated()), id: \.element.member.id) { i, r in
                        HStack(spacing: 12) {
                            Text(i == 0 && r.fair > 0 ? "🥇" : i == 1 && r.fair > 0 ? "🥈" : i == 2 && r.fair > 0 ? "🥉" : "\(i + 1)")
                                .font(.title3.weight(.heavy)).frame(width: 32)
                            AvatarBubble(avatar: r.member.avatar, photo: r.device == nil ? store.photoURL(for: r.member) : nil, size: 44, tint: r.device == nil ? tint(r.member) : Theme.muted)
                            VStack(alignment: .leading, spacing: 1) {
                                Text(r.member.name).font(.headline)
                                Text(r.member.isAdult ? t("Voksne", "Grown-ups") : t("Barna", "Kids")).font(.caption.weight(.semibold)).foregroundStyle(Theme.muted)
                                if let device = r.device { Text("📱 \(device)").font(.caption.weight(.semibold)).foregroundStyle(Theme.muted) }
                            }
                            Spacer()
                            VStack(alignment: .trailing, spacing: 1) {
                                HStack(spacing: 3) { Text("\(r.fair)").font(.title3.weight(.heavy)); Image(systemName: "star.fill").foregroundStyle(Theme.sign) }
                                if r.member.factor > 1 { Text("\(r.raw) × \(r.member.factor.formatted(.number.precision(.fractionLength(0...1)).locale(Lang.locale)))").font(.caption2).foregroundStyle(Theme.muted) }
                            }
                        }
                        .foregroundStyle(Theme.ink).padding(12).signCard()
                    }
                }
                Text(t("Rettferdige poeng: under 7 år ×1,6 · 7–9 år ×1,3 · 10–12 år ×1,1. Lagene sammenlignes på snitt per spiller.", "Fair points: under 7 ×1.6 · ages 7–9 ×1.3 · ages 10–12 ×1.1. Teams are compared by average per player."))
                    .font(.caption).foregroundStyle(Theme.muted).multilineTextAlignment(.center)
            }.padding(20)
        }
        .screenBackground().navigationTitle(t("Poengtavle", "Leaderboard"))
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) { Button(t("Del", "Share"), systemImage: "qrcode") { showShare = true } }
            ToolbarItem(placement: .topBarTrailing) { Button(t("Spillere", "Players"), systemImage: "person.2.fill") { showWho = true } }
        }
        .sheet(isPresented: $showWho) { WhoPlaysSheet() }
        .sheet(isPresented: $showShare) { CombineBoardsSheet() }
    }

    private func tint(_ m: FamilyMember) -> Color {
        let i = store.members.firstIndex(of: m) ?? 0
        return Theme.palette[i % Theme.palette.count]
    }

    @ViewBuilder private func winnerCard(_ top: (member: FamilyMember, raw: Int, fair: Int, device: String?)?) -> some View {
        VStack(spacing: 8) {
            if let top, top.fair > 0 {
                Text(today ? t("🏆 Dagens vinner", "🏆 Today's winner") : t("🏆 Størst totalt", "🏆 Top overall")).font(.headline.weight(.heavy))
                AvatarBubble(avatar: top.member.avatar, photo: top.device == nil ? store.photoURL(for: top.member) : nil, size: 84, tint: .white)
                Text(top.member.name).font(.system(size: 30, weight: .heavy, design: .rounded))
                Text("\(top.fair) ⭐").font(.title3.weight(.bold))
            } else {
                MascotView(size: 64)
                Text(t("Ingen poeng ennå", "No points yet")).font(.title3.weight(.heavy))
                Text(today ? t("Spill noe, så dukker dagens vinner opp her!", "Play something and today's winner will show up here!") : t("Spill noe sammen for å komme i gang!", "Play something together to get started!")).font(.subheadline)
            }
        }
        .foregroundStyle(Theme.fixedInk).frame(maxWidth: .infinity).padding(20)
        .background(LinearGradient(colors: [Theme.sign, Color(red: 1, green: 0.82, blue: 0.35)], startPoint: .topLeading, endPoint: .bottomTrailing),
                    in: RoundedRectangle(cornerRadius: 24, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).strokeBorder(Theme.fixedInk, lineWidth: 2))
    }

    @ViewBuilder private var teamCard: some View {
        let kids = store.teamAverage(adults: false, today: today), adults = store.teamAverage(adults: true, today: today)
        if kids.count > 0 && adults.count > 0 {
            let total = max(kids.avg + adults.avg, 1)
            let leader = kids.avg == adults.avg ? t("Uavgjort!", "It's a tie!") : kids.avg > adults.avg ? t("Barna leder! 🎉", "The kids are winning! 🎉") : t("De voksne leder! 💪", "The grown-ups are winning! 💪")
            VStack(spacing: 10) {
                Text(t("Barna mot de voksne", "Kids vs. grown-ups")).font(.headline.weight(.heavy))
                GeometryReader { geo in
                    HStack(spacing: 3) {
                        Rectangle().fill(Theme.coral).frame(width: max(24, geo.size.width * kids.avg / total))
                        Rectangle().fill(Theme.sky)
                    }
                    .clipShape(Capsule()).overlay(Capsule().strokeBorder(Theme.outline, lineWidth: 2))
                }.frame(height: 22)
                HStack {
                    VStack(alignment: .leading) { Text(t("🧒 Barna", "🧒 Kids")).font(.subheadline.weight(.bold)); Text(t("\(kids.avg.formatted(.number.precision(.fractionLength(0)))) ⭐ i snitt", "\(kids.avg.formatted(.number.precision(.fractionLength(0)))) ⭐ average")).font(.caption).foregroundStyle(Theme.muted) }
                    Spacer()
                    VStack(alignment: .trailing) { Text(t("De voksne 🧑", "Grown-ups 🧑")).font(.subheadline.weight(.bold)); Text(t("\(adults.avg.formatted(.number.precision(.fractionLength(0)))) ⭐ i snitt", "\(adults.avg.formatted(.number.precision(.fractionLength(0)))) ⭐ average")).font(.caption).foregroundStyle(Theme.muted) }
                }
                Text(leader).font(.subheadline.weight(.heavy)).foregroundStyle(Theme.alpine)
            }
            .foregroundStyle(Theme.ink).padding(16).signCard()
        }
    }
}
