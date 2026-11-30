import Foundation

/// The app's own wording in English, French and Arabic (the language chosen in Settings, not the phone's).
/// Texts live in `<code>.lproj/Localizable.strings`, under the same keys as the Android app; a key missing in
/// French or Arabic falls back to English.
///
/// The Quran translation shown with the verses is separate: it is used exactly as published.
enum L10n {
    /// Set from the saved state (see AppStateStore). The root view is keyed on it, so screens redraw when it changes.
    static var language: Language = .english

    static var locale: Locale { locale(language) }

    static var isRTL: Bool { language == .arabic }

    static func locale(_ language: Language) -> Locale { Locale(identifier: language.localeCode) }

    private static var tables: [Language: [String: String]] = [:]
    private static let lock = NSLock()

    private static func table(_ language: Language) -> [String: String] {
        lock.lock()
        defer { lock.unlock() }
        if let t = tables[language] { return t }
        let t = Bundle.main.path(forResource: "Localizable", ofType: "strings", inDirectory: nil,
                                 forLocalization: language.localeCode)
            .flatMap { NSDictionary(contentsOfFile: $0) as? [String: String] } ?? [:]
        tables[language] = t
        return t
    }

    static func text(_ key: String, _ language: Language = language) -> String {
        table(language)[key] ?? table(.english)[key] ?? key
    }

    static func has(_ key: String, _ language: Language = language) -> Bool {
        table(language)[key] != nil
    }

    /// CLDR plural category for `n`: English one/other, French one (0 and 1)/other, Arabic all six.
    static func category(_ n: Int, _ language: Language = language) -> String {
        switch language {
        case .english: return n == 1 ? "one" : "other"
        case .french: return (n == 0 || n == 1) ? "one" : "other"
        case .arabic:
            if n == 0 { return "zero" }
            if n == 1 { return "one" }
            if n == 2 { return "two" }
            if (3...10).contains(n % 100) { return "few" }
            if (11...99).contains(n % 100) { return "many" }
            return "other"
        }
    }

    /// "1st", "1re", "1".
    static func ordinal(_ n: Int) -> String {
        switch language {
        case .english:
            let suffix: String
            if (11...13).contains(n % 100) { suffix = "th" }
            else if n % 10 == 1 { suffix = "st" }
            else if n % 10 == 2 { suffix = "nd" }
            else if n % 10 == 3 { suffix = "rd" }
            else { suffix = "th" }
            return "\(n)\(suffix)"
        case .french: return n == 1 ? "1re" : "\(n)e"
        case .arabic: return "\(n)"
        }
    }

    private static let placeholder = try! NSRegularExpression(pattern: "%(\\d+)\\$(0?\\d*)(@|ld)")

    /// Fills `%1$@`, `%2$ld`, `%2$02ld` … with `args`. Digits stay Western in every language.
    static func format(_ text: String, _ args: [Any]) -> String {
        guard !args.isEmpty else { return text }
        let ns = text as NSString
        var out = ""
        var last = 0
        for m in placeholder.matches(in: text, range: NSRange(location: 0, length: ns.length)) {
            out += ns.substring(with: NSRange(location: last, length: m.range.location - last))
            let index = Int(ns.substring(with: m.range(at: 1))) ?? 0
            let width = ns.substring(with: m.range(at: 2))
            let arg: Any = (index >= 1 && index <= args.count) ? args[index - 1] : ""
            if ns.substring(with: m.range(at: 3)) == "ld" {
                let n = (arg as? Int) ?? Int("\(arg)") ?? 0
                out += width.isEmpty ? "\(n)" : String(format: "%\(width)ld", n)
            } else {
                out += "\(arg)"
            }
            last = m.range.location + m.range.length
        }
        out += ns.substring(from: last)
        return out
    }

    // Kept for the older call sites (Settings, cards).
    static func L(_ key: String, _ language: Language) -> String { text(key, language) }
}

/// The older name, still used by a few views.
typealias Localization = L10n

/// The text for `key`, with `args` filled in (%1$@, %1$ld …).
func tr(_ key: String, _ args: Any...) -> String {
    L10n.format(L10n.text(key), args)
}

/// The plural form of `key` for `n` ("key.one", "key.other", …); `n` is %1$ld, then `args`.
func trp(_ key: String, _ n: Int, _ args: Any...) -> String {
    let exact = "\(key).\(L10n.category(n))"
    let text = L10n.has(exact) || L10n.has(exact, .english) ? L10n.text(exact) : L10n.text("\(key).other")
    return L10n.format(text, [n] + args)
}

extension Surah {
    /// The surah's name as shown: Arabic when the app is in Arabic.
    var title: String { L10n.isRTL ? nameArabic : name }
}
