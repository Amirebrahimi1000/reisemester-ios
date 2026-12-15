import Foundation

nonisolated enum AppLanguage: String, Codable, Sendable, CaseIterable, Identifiable {
    case no, en
    var id: String { rawValue }
    var label: String { self == .no ? "Norsk 🇳🇴" : "English 🇬🇧" }
}

/// Tiny bilingual helper: t("Hjem", "Home"). The chosen language is stored
/// in UserDefaults by GameStore; Lang reads the same key so non-View code
/// (models, level names) can localise too.
nonisolated enum Lang {
    /// Where the language is stored; GameStore points this at its own defaults.
    nonisolated(unsafe) static var defaults: UserDefaults = .standard
    static var current: AppLanguage {
        if let raw = defaults.string(forKey: "appLanguage"),
           let lang = AppLanguage(rawValue: raw) { return lang }
        return Locale.preferredLanguages.first?.hasPrefix("en") == true ? .en : .no
    }
    static var isEnglish: Bool { current == .en }
    /// Locale for dates and numbers shown to the user.
    static var locale: Locale { Locale(identifier: isEnglish ? "en_GB" : "nb_NO") }
    static func tr(_ no: String, _ en: String) -> String { isEnglish ? en : no }
}

nonisolated func t(_ no: String, _ en: String) -> String { Lang.tr(no, en) }
