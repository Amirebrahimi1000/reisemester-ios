import SwiftUI

nonisolated struct MapRegion: Codable, Sendable, Hashable {
    let id: String
    let path: String
}

struct ParsedRegion {
    let id: String
    let path: Path
    let bbox: CGRect
    var center: CGPoint { CGPoint(x: bbox.midX, y: bbox.midY) }
    var area: CGFloat { bbox.width * bbox.height }
}

/// Offline Europe map: parses the bundled SVG outlines (only m/l/h/v/z commands) into SwiftUI paths.
enum EuropeGeo {
    static let regions: [ParsedRegion] = AppData.regions.map { r in
        let p = parse(r.path)
        return ParsedRegion(id: r.id, path: p, bbox: p.boundingRect)
    }
    static let byId: [String: ParsedRegion] = Dictionary(uniqueKeysWithValues: regions.map { ($0.id, $0) })

    /// Short map labels in the chosen language.
    static var names: [String: String] { Lang.isEnglish ? namesEn : namesNo }

    static let namesNo: [String: String] = [
        "no": "Norge", "se": "Sverige", "fi": "Finland", "dk": "Danmark", "de": "Tyskland",
        "nl": "Nederl.", "be": "Belgia", "lu": "Lux.", "fr": "Frankrike", "ch": "Sveits",
        "li": "Liecht.", "at": "Østerrike", "it": "Italia", "gb": "Storbr.", "ie": "Irland",
        "es": "Spania", "pt": "Portugal", "pl": "Polen", "cz": "Tsjekkia", "sk": "Slovakia",
        "hu": "Ungarn", "si": "Slovenia", "hr": "Kroatia", "ba": "Bosnia", "rs": "Serbia",
        "me": "Monten.", "al": "Albania", "mk": "N-Maked.", "gr": "Hellas", "ro": "Romania",
        "bg": "Bulgaria", "ee": "Estland", "lv": "Latvia", "lt": "Litauen", "by": "Hviteruss.",
        "ua": "Ukraina", "md": "Moldova", "is": "Island", "ma": "Marokko", "dz": "Algerie", "tn": "Tunisia",
    ]

    static let namesEn: [String: String] = [
        "no": "Norway", "se": "Sweden", "fi": "Finland", "dk": "Denmark", "de": "Germany",
        "nl": "Neth.", "be": "Belgium", "lu": "Lux.", "fr": "France", "ch": "Switz.",
        "li": "Liecht.", "at": "Austria", "it": "Italy", "gb": "UK", "ie": "Ireland",
        "es": "Spain", "pt": "Portugal", "pl": "Poland", "cz": "Czechia", "sk": "Slovakia",
        "hu": "Hungary", "si": "Slovenia", "hr": "Croatia", "ba": "Bosnia", "rs": "Serbia",
        "me": "Monten.", "al": "Albania", "mk": "N. Maced.", "gr": "Greece", "ro": "Romania",
        "bg": "Bulgaria", "ee": "Estonia", "lv": "Latvia", "lt": "Lithuania", "by": "Belarus",
        "ua": "Ukraine", "md": "Moldova", "is": "Iceland", "ma": "Morocco", "dz": "Algeria", "tn": "Tunisia",
    ]

    /// Frames the given countries with neighbours around them.
    static func crop(for ids: [String]) -> CGRect {
        let boxes = ids.compactMap { byId[$0]?.bbox }
        var r = boxes.first ?? CGRect(x: 450, y: 160, width: 124, height: 207)
        for b in boxes.dropFirst() { r = r.union(b) }
        let padX = max(r.width * 0.12, 6), padY = max(r.height * 0.08, 6)
        return r.insetBy(dx: -padX, dy: -padY)
    }

    static func parse(_ d: String) -> Path {
        var tokens: [String] = []
        let chars = Array(d.unicodeScalars)
        var i = 0
        func isDigit(_ c: Unicode.Scalar) -> Bool { c.value >= 48 && c.value <= 57 }
        while i < chars.count {
            let c = chars[i]
            if (c.value >= 65 && c.value <= 90) || (c.value >= 97 && c.value <= 122) {
                tokens.append(String(c)); i += 1
            } else if isDigit(c) || c == "-" || c == "." {
                var s = String(c); i += 1
                var seenDot = (c == ".")
                while i < chars.count {
                    let n = chars[i]
                    if isDigit(n) { s.unicodeScalars.append(n); i += 1 }
                    else if n == "." && !seenDot { seenDot = true; s.unicodeScalars.append(n); i += 1 }
                    else if n == "e" || n == "E", i + 1 < chars.count,
                            isDigit(chars[i + 1]) || (chars[i + 1] == "-" && i + 2 < chars.count && isDigit(chars[i + 2])) {
                        s.unicodeScalars.append(n); i += 1
                        s.unicodeScalars.append(chars[i]); i += 1
                    } else { break }
                }
                tokens.append(s)
            } else { i += 1 }
        }
        var path = Path()
        var x = 0.0, y = 0.0, sx = 0.0, sy = 0.0
        var cmd = "m"
        var k = 0
        func num() -> Double { defer { k += 1 }; return k < tokens.count ? (Double(tokens[k]) ?? 0) : 0 }
        func isCmd(_ t: String) -> Bool { t.unicodeScalars.first.map { ($0.value >= 65 && $0.value <= 90) || ($0.value >= 97 && $0.value <= 122) } ?? false }
        while k < tokens.count {
            if isCmd(tokens[k]) { cmd = tokens[k]; k += 1 }
            let rel = cmd == cmd.lowercased()
            switch cmd.uppercased() {
            case "M":
                let nx = num(), ny = num()
                x = rel ? x + nx : nx; y = rel ? y + ny : ny; sx = x; sy = y
                path.move(to: CGPoint(x: x, y: y)); cmd = rel ? "l" : "L"
            case "L":
                let nx = num(), ny = num()
                x = rel ? x + nx : nx; y = rel ? y + ny : ny
                path.addLine(to: CGPoint(x: x, y: y))
            case "H":
                let nx = num(); x = rel ? x + nx : nx; path.addLine(to: CGPoint(x: x, y: y))
            case "V":
                let ny = num(); y = rel ? y + ny : ny; path.addLine(to: CGPoint(x: x, y: y))
            case "Z":
                path.closeSubpath(); x = sx; y = sy
            default:
                k += 1
            }
        }
        return path
    }
}

/// Europe locator map framed on the trip's countries; the given country is green and pinned.
struct CountryMapView: View {
    let id: String
    let routeIds: [String]

    var body: some View {
        let crop = EuropeGeo.crop(for: routeIds)
        let names = EuropeGeo.names
        Canvas { ctx, size in
            let s = size.width / crop.width
            let t = CGAffineTransform(scaleX: s, y: s).translatedBy(x: -crop.minX, y: -crop.minY)
            ctx.fill(Path(CGRect(origin: .zero, size: size)), with: .color(Color(red: 0.647, green: 0.847, blue: 0.937)))
            for r in EuropeGeo.regions where r.bbox.intersects(crop) {
                let p = r.path.applying(t)
                ctx.fill(p, with: .color(r.id == id ? Color(red: 0.133, green: 0.773, blue: 0.369) : Color(red: 0.906, green: 0.863, blue: 0.753)))
                ctx.stroke(p, with: .color(.white), lineWidth: max(0.5, 0.4 * s))
            }
            for r in EuropeGeo.regions {
                guard let name = names[r.id], r.area > 8, crop.contains(r.center) else { continue }
                let active = r.id == id
                let pt = CGPoint(x: (r.center.x - crop.minX) * s, y: (r.center.y - crop.minY - (active ? 6 : 0)) * s)
                let fs = (active ? 5.5 : 4.4) * s
                let weight: Font.Weight = active ? .heavy : .semibold
                for d in [(-1.0, 0.0), (1.0, 0.0), (0.0, -1.0), (0.0, 1.0)] {
                    ctx.draw(Text(name).font(.system(size: fs, weight: weight)).foregroundColor(.white),
                             at: CGPoint(x: pt.x + d.0 * s * 0.5, y: pt.y + d.1 * s * 0.5))
                }
                ctx.draw(Text(name).font(.system(size: fs, weight: weight)).foregroundColor(active ? Color(red: 0.02, green: 0.37, blue: 0.27) : Color(red: 0.2, green: 0.25, blue: 0.33)), at: pt)
            }
            if let me = EuropeGeo.byId[id] {
                let c = CGPoint(x: (me.center.x - crop.minX) * s, y: (me.center.y - crop.minY) * s)
                let r = 3.4 * s
                ctx.fill(Path(ellipseIn: CGRect(x: c.x - r, y: c.y - r, width: 2 * r, height: 2 * r)), with: .color(Color(red: 0.86, green: 0.15, blue: 0.15)))
                ctx.stroke(Path(ellipseIn: CGRect(x: c.x - r, y: c.y - r, width: 2 * r, height: 2 * r)), with: .color(.white), lineWidth: 1.1 * s)
                let r2 = s
                ctx.fill(Path(ellipseIn: CGRect(x: c.x - r2, y: c.y - r2, width: 2 * r2, height: 2 * r2)), with: .color(.white))
            }
        }
        .aspectRatio(crop.width / crop.height, contentMode: .fit)
        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        .accessibilityLabel(t("Kart over Europa der landet er markert", "Map of Europe with the country marked"))
    }
}

/// The country's real outline, e.g. Italy's boot.
struct SilhouetteView: View {
    let id: String
    var body: some View {
        if let r = EuropeGeo.byId[id] {
            let b = r.bbox
            let pad = max(b.width, b.height) * 0.12
            let box = b.insetBy(dx: -pad, dy: -pad)
            Canvas { ctx, size in
                let s = min(size.width / box.width, size.height / box.height)
                let ox = (size.width - box.width * s) / 2, oy = (size.height - box.height * s) / 2
                let t = CGAffineTransform(translationX: ox, y: oy).scaledBy(x: s, y: s).translatedBy(x: -box.minX, y: -box.minY)
                let p = r.path.applying(t)
                ctx.fill(p, with: .color(Color(red: 0.055, green: 0.455, blue: 0.565)))
                ctx.stroke(p, with: .color(.white), lineWidth: max(b.width, b.height) * 0.012 * s)
            }
            .accessibilityLabel(t("Landets form", "The country's shape"))
        }
    }
}
