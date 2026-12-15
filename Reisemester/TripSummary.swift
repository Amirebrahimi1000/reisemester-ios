import SwiftUI
import UIKit
import WebKit

// MARK: - Data and template filling (pure, tested), see docs/feature-spec.md §4

nonisolated struct SummaryData: Sendable {
    struct Standing: Sendable { var rank: Int; var avatar: String; var name: String; var raw: Int; var fair: Int }
    struct Photo: Sendable { var jpegBase64: String; var caption: String }
    struct Journal: Sendable { var mood: String; var date: String; var country: String; var text: String }

    var tripEmoji = "", tripName = "", from = "", to = ""
    var distanceKm = 0
    var date = ""
    var stars = 0, levelNumber = 1, levelName = ""
    var countryFlags: [String] = []
    var countriesCount = 0
    var quizCorrect = 0, quizAnswered = 0
    var bingoFound = 0, platesFound = 0, missionsDone = 0, pausesDone = 0, photosCount = 0, journalCount = 0
    var standings: [Standing] = []
    var photos: [Photo] = []
    var journal: [Journal] = []
}

nonisolated enum SummaryTemplate {
    static let maxPhotos = 12

    /// Escapes the five HTML special characters.
    static func escape(_ s: String) -> String {
        var r = ""
        r.reserveCapacity(s.count)
        for ch in s {
            switch ch {
            case "&": r += "&amp;"
            case "<": r += "&lt;"
            case ">": r += "&gt;"
            case "\"": r += "&quot;"
            case "'": r += "&#39;"
            default: r.append(ch)
            }
        }
        return r
    }

    /// Replaces every `{{NAME}}` in one pass (so inserted text is never re-scanned).
    /// Unknown placeholders become empty, so no `{{` placeholder is left behind.
    static func fill(_ template: String, _ values: [String: String]) -> String {
        var out = ""
        var rest = template[...]
        while let open = rest.range(of: "{{") {
            out += rest[..<open.lowerBound]
            let after = rest[open.upperBound...]
            guard let close = after.range(of: "}}") else { out += rest[open.lowerBound...]; rest = ""; break }
            let name = String(after[..<close.lowerBound])
            if name.allSatisfy({ $0.isUppercase || $0 == "_" }) && !name.isEmpty {
                out += values[name] ?? ""
            } else {
                out += rest[open.lowerBound..<close.upperBound]
            }
            rest = after[close.upperBound...]
        }
        out += rest
        return out
    }

    private static func scalars(_ d: SummaryData) -> [String: String] {
        [
            "TRIP_EMOJI": d.tripEmoji, "TRIP_NAME": d.tripName, "FROM": d.from, "TO": d.to,
            "DISTANCE_KM": "\(d.distanceKm)", "DATE": d.date,
            "STARS": "\(d.stars)", "LEVEL_NUMBER": "\(d.levelNumber)", "LEVEL_NAME": d.levelName,
            "COUNTRY_FLAGS": d.countryFlags.joined(separator: " "), "COUNTRIES_COUNT": "\(d.countriesCount)",
            "QUIZ_CORRECT": "\(d.quizCorrect)", "QUIZ_ANSWERED": "\(d.quizAnswered)",
            "BINGO_FOUND": "\(d.bingoFound)", "PLATES_FOUND": "\(d.platesFound)", "MISSIONS_DONE": "\(d.missionsDone)",
            "PAUSES_DONE": "\(d.pausesDone)", "PHOTOS_COUNT": "\(d.photosCount)", "JOURNAL_COUNT": "\(d.journalCount)",
        ]
    }

    static func html(_ template: String, _ d: SummaryData) -> String {
        var v = scalars(d).mapValues(escape)
        v["STANDINGS_ROWS"] = d.standings.map {
            "<tr><td>\($0.rank)</td><td>\(escape($0.avatar)) \(escape($0.name))</td><td class=\"num\">\($0.raw)</td><td class=\"num\">\($0.fair)</td></tr>"
        }.joined()
        v["STANDINGS_TEXT"] = escape(standingsText(d))
        v["PHOTOS_HTML"] = d.photos.prefix(maxPhotos).map {
            "<figure><img src=\"data:image/jpeg;base64,\($0.jpegBase64)\" alt=\"\"><figcaption>\(escape($0.caption))</figcaption></figure>"
        }.joined()
        v["JOURNAL_HTML"] = d.journal.map {
            "<article><h3>\(escape($0.mood)) \(escape($0.date)) · \(escape($0.country))</h3><p>\(escape($0.text))</p></article>"
        }.joined()
        return fill(template, v)
    }

    static func text(_ template: String, _ d: SummaryData) -> String {
        var v = scalars(d)
        v["STANDINGS_TEXT"] = standingsText(d)
        return fill(template, v)
    }

    static func standingsText(_ d: SummaryData) -> String {
        d.standings.map { "\($0.rank). \($0.avatar) \($0.name) – \($0.fair) ⭐\n" }.joined()
    }

    /// The bundled template for the chosen language (`summary_template[_en].html|txt`).
    static func bundled(_ ext: String, english: Bool) -> String {
        let names = english ? ["summary_template_en", "summary_template"] : ["summary_template"]
        for n in names {
            if let url = Bundle.main.url(forResource: n, withExtension: ext),
               let s = try? String(contentsOf: url, encoding: .utf8) { return s }
        }
        return ""
    }
}

// MARK: - Store

extension GameStore {
    /// Everything the summary shows. `photoBase64` loads one photo as base64 JPEG (nil = skip);
    /// pass nil to leave photos out (e.g. for the plain-text share).
    func summaryData(photoBase64: ((PhotoEntry) -> String?)? = nil) -> SummaryData {
        let trip = activeTrip
        var d = SummaryData()
        d.tripEmoji = trip.emoji; d.tripName = trip.name; d.from = trip.from.name; d.to = trip.to.name
        d.distanceKm = Int(haversineKm(trip.from.lat, trip.from.lon, trip.to.lat, trip.to.lon).rounded())
        d.date = journalDate(now())
        d.stars = stars; d.levelNumber = level.number; d.levelName = level.name
        let visited = progress.countries
        let ordered = trip.countryIds.filter(visited.contains) + visited.filter { !trip.countryIds.contains($0) }
        d.countryFlags = ordered.compactMap { AppData.country($0)?.flag }
        d.countriesCount = visited.count
        d.quizCorrect = progress.quiz.values.filter { $0 }.count
        d.quizAnswered = progress.quiz.count
        d.bingoFound = bingoCellCount
        d.platesFound = progress.plates.count
        d.missionsDone = progress.missions.count
        d.pausesDone = progress.pauses.count
        d.photosCount = progress.photos.count
        d.journalCount = progress.journal.count
        d.standings = standings(today: false).enumerated().map { i, r in
            .init(rank: i + 1, avatar: r.member.avatar, name: r.member.name, raw: r.raw, fair: r.fair)
        }
        if let photoBase64 {
            // progress.photos is newest first.
            d.photos = progress.photos.prefix(SummaryTemplate.maxPhotos).compactMap { p in
                photoBase64(p).map { .init(jpegBase64: $0, caption: p.caption) }
            }
        }
        d.journal = progress.journal.map { .init(mood: $0.mood, date: $0.date, country: $0.country, text: $0.text) }
        return d
    }

    /// A stored photo, scaled down to at most 800 px and re-encoded as JPEG 0.7.
    func summaryPhotoBase64(_ p: PhotoEntry) -> String? {
        guard let img = UIImage(contentsOfFile: photoURL(p).path) else { return nil }
        let longest = max(img.size.width, img.size.height)
        let scale = min(1, 800 / max(longest, 1))
        let size = CGSize(width: (img.size.width * scale).rounded(), height: (img.size.height * scale).rounded())
        let format = UIGraphicsImageRendererFormat.default(); format.scale = 1
        let small = UIGraphicsImageRenderer(size: size, format: format).image { _ in img.draw(in: CGRect(origin: .zero, size: size)) }
        return small.jpegData(compressionQuality: 0.7)?.base64EncodedString()
    }

    func summaryHTML() -> String {
        SummaryTemplate.html(SummaryTemplate.bundled("html", english: Lang.isEnglish), summaryData(photoBase64: summaryPhotoBase64))
    }
    func summaryText() -> String {
        SummaryTemplate.text(SummaryTemplate.bundled("txt", english: Lang.isEnglish), summaryData())
    }
}

// MARK: - Printing

/// Loads the filled HTML into an off-screen web view, then opens the system print
/// dialog (which can also save as PDF). Only the latest request is ever printed.
@MainActor
final class SummaryPrinter: NSObject, WKNavigationDelegate {
    private var webView: WKWebView?
    private var jobName = ""

    func print(html: String, jobName: String) {
        self.jobName = jobName
        webView?.navigationDelegate = nil
        let wv = WKWebView(frame: CGRect(x: 0, y: 0, width: 595, height: 842))
        wv.navigationDelegate = self
        webView = wv
        wv.loadHTMLString(html, baseURL: nil)
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        guard webView === self.webView else { return }
        let info = UIPrintInfo.printInfo()
        info.outputType = .general
        info.jobName = jobName
        let pc = UIPrintInteractionController.shared
        pc.printInfo = info
        pc.printFormatter = webView.viewPrintFormatter()
        pc.present(animated: true)
    }
}

// MARK: - Screen

struct TripSummaryView: View {
    @Environment(GameStore.self) private var store
    @State private var printer = SummaryPrinter()

    var body: some View {
        let d = store.summaryData()
        ScrollView {
            VStack(spacing: 16) {
                VStack(alignment: .leading, spacing: 6) {
                    Text("\(d.tripEmoji) \(d.tripName)").font(.title2.weight(.heavy))
                    Text("\(d.from) → \(d.to) · \(d.distanceKm) km").font(.subheadline)
                    Text("⭐ \(d.stars) \(t("stjerner", "stars")) · \(t("Nivå", "Level")) \(d.levelNumber): \(d.levelName)")
                        .font(.subheadline.weight(.bold)).foregroundStyle(Theme.fixedInk)
                        .padding(.horizontal, 12).padding(.vertical, 5).background(Theme.sign, in: Capsule())
                }
                .foregroundStyle(.white).frame(maxWidth: .infinity, alignment: .leading).padding(18)
                .background(Theme.alpineDeep, in: RoundedRectangle(cornerRadius: Theme.radius, style: .continuous))

                HStack(spacing: 10) {
                    Button(t("Skriv ut / lagre PDF", "Print / save PDF"), systemImage: "printer.fill") {
                        printer.print(html: store.summaryHTML(), jobName: "\(t("Reisen vår", "Our journey")) – \(d.tripName)")
                    }.buttonStyle(SignButtonStyle())
                    ShareLink(item: store.summaryText()) { Label(t("Del", "Share"), systemImage: "square.and.arrow.up") }
                        .buttonStyle(SignButtonStyle(tint: Theme.sign, foreground: Theme.alpineDeep))
                }

                section(t("Reisen i tall", "The journey in numbers")) {
                    LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10), count: 3), spacing: 10) {
                        stat("\(d.countriesCount)", t("land besøkt", "countries visited"))
                        stat("\(d.quizCorrect)/\(d.quizAnswered)", t("riktige quizsvar", "correct quiz answers"))
                        stat("\(d.bingoFound)", t("bingoruter", "bingo squares"))
                        stat("\(d.platesFound)", t("bilskilt funnet", "number plates found"))
                        stat("\(d.missionsDone)", t("oppdrag fullført", "missions completed"))
                        stat("\(d.pausesDone)", t("pauser tatt", "breaks taken"))
                    }
                    if !d.countryFlags.isEmpty { Text(d.countryFlags.joined(separator: " ")).font(.largeTitle) }
                }

                section(t("Poengtavla", "Leaderboard")) {
                    if d.standings.isEmpty { empty }
                    ForEach(d.standings, id: \.rank) { r in
                        HStack {
                            Text("\(r.rank)").font(.headline).frame(width: 28)
                            Text("\(r.avatar) \(r.name)").font(.headline)
                            Spacer()
                            Text("\(r.raw)").foregroundStyle(Theme.muted)
                            Text("\(r.fair) ⭐").font(.headline).frame(minWidth: 60, alignment: .trailing)
                        }
                    }
                }

                section("\(t("Bilder", "Photos")) (\(d.photosCount))") {
                    if store.progress.photos.isEmpty { empty }
                    LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                        ForEach(store.progress.photos.prefix(SummaryTemplate.maxPhotos)) { p in
                            VStack(alignment: .leading, spacing: 4) {
                                if let ui = UIImage(contentsOfFile: store.photoURL(p).path) {
                                    Image(uiImage: ui).resizable().scaledToFill().frame(height: 120).clipped()
                                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                                }
                                Text(p.caption).font(.caption).foregroundStyle(Theme.muted).lineLimit(2)
                            }
                        }
                    }
                }

                section("\(t("Dagbok", "Journal")) (\(d.journalCount))") {
                    if d.journal.isEmpty { empty }
                    ForEach(Array(d.journal.enumerated()), id: \.offset) { _, j in
                        VStack(alignment: .leading, spacing: 4) {
                            Text("\(j.mood) \(j.date) · \(j.country)").font(.caption.weight(.semibold)).foregroundStyle(Theme.muted)
                            Text(j.text).font(.body)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.leading, 10)
                        .overlay(alignment: .leading) { Rectangle().fill(Theme.sign).frame(width: 4) }
                    }
                }
            }.padding(20)
        }
        .screenBackground()
        .navigationTitle(t("Reisen vår", "Our journey"))
    }

    private var empty: some View {
        Text(t("Ingenting her ennå", "Nothing here yet")).font(.subheadline.italic()).foregroundStyle(Theme.muted)
            .frame(maxWidth: .infinity, alignment: .leading)
    }
    private func stat(_ value: String, _ label: String) -> some View {
        VStack(spacing: 2) {
            Text(value).font(.title2.weight(.heavy))
            Text(label).font(.caption).foregroundStyle(Theme.muted).multilineTextAlignment(.center).lineLimit(2).minimumScaleFactor(0.8)
        }
        .frame(maxWidth: .infinity).padding(.vertical, 10).padding(.horizontal, 4).signCard()
    }
    private func section<C: View>(_ title: String, @ViewBuilder _ content: () -> C) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(title).font(.headline.weight(.heavy))
            content()
        }
        .foregroundStyle(Theme.ink).frame(maxWidth: .infinity, alignment: .leading).padding(16).signCard()
    }
}
