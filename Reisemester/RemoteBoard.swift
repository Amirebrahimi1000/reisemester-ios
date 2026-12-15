import SwiftUI
import CoreImage
import CoreImage.CIFilterBuiltins
import VisionKit

// MARK: - Share code format (version 1), see docs/feature-spec.md §3

/// One player in another phone's leaderboard snapshot.
nonisolated struct RemoteMember: Codable, Sendable, Hashable {
    var i: String   // member id
    var n: String   // name
    var a: String   // avatar
    var g: Int      // age
    var td: Int     // raw points today (on day `day`)
    var tt: Int     // raw points in total
}

/// A leaderboard snapshot from another phone, as carried in the QR code.
nonisolated struct RemoteSnapshot: Codable, Sendable, Hashable {
    var v: Int        // format version
    var d: String     // device id
    var n: String     // device name (first player's name)
    var t: Int        // unix seconds when the code was made
    var day: String   // the phone's dayKey() when the code was made
    var m: [RemoteMember]
}

nonisolated enum ShareCode {
    static let prefix = "RM1:"
    static let version = 1
    static let maxMembers = 12
    static let maxNameLength = 30
    static let maxAvatarLength = 8
    static let ages = 0...120
    static let points = 0...100_000

    enum Failure: Error, Equatable { case invalid, ownCode }

    static func encode(_ s: RemoteSnapshot) -> String {
        let e = JSONEncoder()
        e.outputFormatting = [.withoutEscapingSlashes, .sortedKeys]
        let json = (try? e.encode(s)).flatMap { String(data: $0, encoding: .utf8) } ?? "{}"
        return prefix + json
    }

    /// Parses and validates a scanned code. Names are returned trimmed.
    static func decode(_ text: String, ownDeviceId: String) -> Result<RemoteSnapshot, Failure> {
        let raw = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard raw.hasPrefix(prefix), let data = String(raw.dropFirst(prefix.count)).data(using: .utf8),
              var s = try? JSONDecoder().decode(RemoteSnapshot.self, from: data) else { return .failure(.invalid) }
        guard s.v == version else { return .failure(.invalid) }
        s.d = s.d.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !s.d.isEmpty else { return .failure(.invalid) }
        guard s.d != ownDeviceId else { return .failure(.ownCode) }
        guard s.m.count <= maxMembers, s.t >= 0 else { return .failure(.invalid) }
        guard let deviceName = validName(s.n) else { return .failure(.invalid) }
        s.n = deviceName
        for k in s.m.indices {
            let m = s.m[k]
            guard !m.i.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
                  let name = validName(m.n),
                  length(m.a) <= maxAvatarLength,
                  ages.contains(m.g), points.contains(m.td), points.contains(m.tt) else { return .failure(.invalid) }
            s.m[k].n = name
        }
        guard Set(s.m.map(\.i)).count == s.m.count else { return .failure(.invalid) }
        return .success(s)
    }

    /// Shortens text (whole characters) so it fits the limit a receiving phone checks.
    static func fit(_ s: String, _ max: Int) -> String {
        var r = s.trimmingCharacters(in: .whitespacesAndNewlines)
        while length(r) > max { r.removeLast() }
        return r
    }

    /// Lengths are user-perceived characters (🦊 is one), matching the Android app's grapheme count.
    private static func length(_ s: String) -> Int { s.count }
    private static func validName(_ s: String) -> String? {
        let n = s.trimmingCharacters(in: .whitespacesAndNewlines)
        return n.isEmpty || length(n) > maxNameLength ? nil : n
    }
}

// MARK: - Store: export, import, remote players

enum ShareImportResult: Equatable {
    case saved(deviceName: String)
    case olderIgnored
    case invalid
    case ownCode

    var message: String {
        switch self {
        case .saved(let n): return t("Poengtavla er oppdatert! 🎉", "The leaderboard is updated! 🎉")
        case .olderIgnored: return t("Du har allerede en nyere kode fra denne telefonen.", "You already have a newer code from this phone.")
        case .invalid: return t("Fant ingen gyldig Reisemester-kode", "No valid Reisemester code found")
        case .ownCode: return t("Dette er din egen kode", "This is your own code")
        }
    }
    var isSuccess: Bool { if case .saved = self { return true } else { return false } }
}

extension GameStore {
    /// This phone's own players only (never imported ones), with raw points today and in total.
    func makeShareSnapshot() -> RemoteSnapshot {
        let name = members.first?.name.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let fallback = playerName.trimmingCharacters(in: .whitespacesAndNewlines)
        return RemoteSnapshot(
            v: ShareCode.version, d: deviceId,
            n: ShareCode.fit(name.isEmpty ? (fallback.isEmpty ? "Reisemester" : fallback) : name, ShareCode.maxNameLength),
            t: Int(now().timeIntervalSince1970), day: Self.dayKey(now()),
            m: members.prefix(ShareCode.maxMembers).map {
                RemoteMember(i: $0.id, n: ShareCode.fit($0.name, ShareCode.maxNameLength),
                             a: ShareCode.fit($0.avatar, ShareCode.maxAvatarLength), g: min(max($0.age, 0), 120),
                             td: min(rawPoints($0, today: true), ShareCode.points.upperBound),
                             tt: min(rawPoints($0, today: false), ShareCode.points.upperBound))
            })
    }
    func shareCode() -> String { ShareCode.encode(makeShareSnapshot()) }

    /// Imports another phone's code. Newest wins: a stored snapshot is replaced only
    /// when the new one is at least as new. The import is a single state change.
    @discardableResult
    func importShareCode(_ text: String) -> ShareImportResult {
        switch ShareCode.decode(text, ownDeviceId: deviceId) {
        case .failure(.ownCode): return .ownCode
        case .failure: return .invalid
        case .success(let s):
            if let old = remoteDevices[s.d], s.t < old.t { return .olderIgnored }
            remoteDevices[s.d] = s
            return .saved(deviceName: s.n)
        }
    }
    func removeRemoteDevice(_ id: String) { remoteDevices[id] = nil }

    /// Imported players as leaderboard entries. "Today" only counts if the code was made today.
    func remotePlayers(today: Bool) -> [(member: FamilyMember, raw: Int, device: String)] {
        let day = Self.dayKey(now())
        return remoteDevices.values.sorted { $0.d < $1.d }.flatMap { s in
            s.m.enumerated().map { k, m in
                (member: FamilyMember(id: "remote:\(s.d):\(k):\(m.i)", name: m.n, avatar: m.a, age: m.g),
                 raw: today ? (s.day == day ? m.td : 0) : m.tt,
                 device: s.n)
            }
        }
    }
}

// MARK: - QR image

enum QRCode {
    /// A crisp QR image (error correction M), scaled with nearest-neighbour.
    static func image(_ text: String, scale: CGFloat = 12) -> UIImage? {
        let f = CIFilter.qrCodeGenerator()
        f.message = Data(text.utf8)
        f.correctionLevel = "M"
        guard let out = f.outputImage?.transformed(by: CGAffineTransform(scaleX: scale, y: scale)),
              let cg = CIContext().createCGImage(out, from: out.extent) else { return nil }
        return UIImage(cgImage: cg)
    }
}

// MARK: - Sheet

struct CombineBoardsSheet: View {
    @Environment(GameStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    @State private var code = ""
    @State private var scanning = false
    @State private var result: ShareImportResult?
    @State private var scannerUnavailable = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    VStack(spacing: 10) {
                        if let img = QRCode.image(code) {
                            Image(uiImage: img).interpolation(.none).resizable().scaledToFit()
                                .accessibilityLabel(t("Telefonens QR-kode", "This phone's QR code"))
                                .frame(maxWidth: 300).padding(14)
                                .background(.white, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                        }
                        Text("📱 \(store.makeShareSnapshot().n)").font(.headline)
                    }
                    .foregroundStyle(Theme.ink).frame(maxWidth: .infinity).padding(16).signCard()

                    Button(t("Skann den andre telefonens kode", "Scan the other phone's code"), systemImage: "qrcode.viewfinder") {
                        if ScannerView.canScan { scanning = true } else { scannerUnavailable = true }
                    }
                    .buttonStyle(SignButtonStyle())

                    Text(t("Skann hverandres koder, så ser begge telefonene hele familien.", "Scan each other's codes so both phones show the whole family."))
                        .font(.subheadline).foregroundStyle(Theme.muted).multilineTextAlignment(.center)

                    if let result {
                        Text(result.message).font(.subheadline.weight(.bold))
                            .foregroundStyle(result.isSuccess ? Theme.good : Theme.bad).multilineTextAlignment(.center)
                    }
                    if scannerUnavailable {
                        Text(t("Skanning er ikke tilgjengelig. Sjekk at Reisemester har tilgang til kameraet i Innstillinger.", "Scanning isn't available. Check that Reisemester has camera access in Settings."))
                            .font(.subheadline).foregroundStyle(Theme.bad).multilineTextAlignment(.center)
                    }

                    let devices = store.remoteDevices.values.sorted { $0.n.localizedCompare($1.n) == .orderedAscending }
                    if !devices.isEmpty {
                        VStack(spacing: 10) {
                            ForEach(devices, id: \.d) { s in
                                HStack(spacing: 12) {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text("📱 \(s.n)").font(.headline)
                                        Text(s.m.map(\.a).joined(separator: " ")).font(.subheadline)
                                        Text("\(t("Oppdatert", "Updated")) \(Self.time(s.t))").font(.caption).foregroundStyle(Theme.muted)
                                    }
                                    Spacer()
                                    Button(t("Fjern", "Remove"), role: .destructive) { store.removeRemoteDevice(s.d) }
                                        .buttonStyle(.bordered)
                                }
                                .foregroundStyle(Theme.ink).padding(12).signCard()
                            }
                        }
                    }
                }.padding(20)
            }
            .screenBackground()
            .navigationTitle(t("Slå sammen poengtavla", "Combine leaderboards")).navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarTrailing) { Button(t("Ferdig", "Done")) { dismiss() } } }
            .onAppear { code = store.shareCode() }
            .sheet(isPresented: $scanning) {
                ScannerSheet { text in
                    scanning = false
                    result = store.importShareCode(text)
                }
            }
        }
    }

    static func time(_ unix: Int) -> String {
        let f = DateFormatter(); f.locale = Lang.locale; f.dateFormat = "HH:mm"
        return f.string(from: Date(timeIntervalSince1970: TimeInterval(unix)))
    }
}

struct ScannerSheet: View {
    @Environment(\.dismiss) private var dismiss
    let onCode: (String) -> Void
    var body: some View {
        NavigationStack {
            ScannerView(onCode: onCode)
                .ignoresSafeArea(edges: .bottom)
                .navigationTitle(t("Skann koden", "Scan the code")).navigationBarTitleDisplayMode(.inline)
                .toolbar { ToolbarItem(placement: .cancellationAction) { Button(t("Avbryt", "Cancel")) { dismiss() } } }
        }
    }
}

/// VisionKit QR scanner. Reports the first QR code it sees, once.
struct ScannerView: UIViewControllerRepresentable {
    let onCode: (String) -> Void

    static var canScan: Bool { DataScannerViewController.isSupported && DataScannerViewController.isAvailable }

    func makeCoordinator() -> Coordinator { Coordinator(onCode: onCode) }

    func makeUIViewController(context: Context) -> DataScannerViewController {
        let vc = DataScannerViewController(recognizedDataTypes: [.barcode(symbologies: [.qr])],
                                           qualityLevel: .balanced, recognizesMultipleItems: false,
                                           isHighFrameRateTrackingEnabled: false, isHighlightingEnabled: true)
        vc.delegate = context.coordinator
        return vc
    }
    func updateUIViewController(_ vc: DataScannerViewController, context: Context) {
        if !vc.isScanning && !context.coordinator.done { try? vc.startScanning() }
    }
    static func dismantleUIViewController(_ vc: DataScannerViewController, coordinator: Coordinator) {
        vc.stopScanning()
    }

    final class Coordinator: NSObject, DataScannerViewControllerDelegate {
        let onCode: (String) -> Void
        var done = false
        init(onCode: @escaping (String) -> Void) { self.onCode = onCode }

        func dataScanner(_ scanner: DataScannerViewController, didAdd items: [RecognizedItem], allItems: [RecognizedItem]) {
            handle(items, scanner)
        }
        func dataScanner(_ scanner: DataScannerViewController, didTapOn item: RecognizedItem) {
            handle([item], scanner)
        }
        private func handle(_ items: [RecognizedItem], _ scanner: DataScannerViewController) {
            guard !done else { return }
            for item in items {
                if case .barcode(let b) = item, let text = b.payloadStringValue {
                    done = true
                    scanner.stopScanning()
                    onCode(text)
                    return
                }
            }
        }
    }
}
