import Foundation

struct ReadingWidgetSnapshot: Codable, Equatable {
    struct Ayah: Codable, Equatable, Identifiable {
        let id: Int
        let text: String
        let isArabic: Bool
    }

    static let kind = "TilawaContinueReading"
    static let url = URL(string: "tilawa://continue-reading")!

    let surahName: String
    let surahNumber: Int
    let ayahs: [Ayah]
    let isReview: Bool
    /// The widget's wording in the app's language (the widget can't read the app's settings).
    /// "%1$@" in "ayah" and "ayahs" is the reference, e.g. "2:255".
    var labels: [String: String]? = nil

    func label(_ key: String, _ english: String) -> String { labels?[key] ?? english }

    private static var fileURL: URL? {
        guard let group = Bundle.main.object(forInfoDictionaryKey: "TilawaReadingAppGroup") as? String else {
            return nil
        }
        return FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group)?
            .appendingPathComponent("reading-widget.json")
    }

    static func load() -> Self? {
        guard let fileURL, let data = try? Data(contentsOf: fileURL) else { return nil }
        return try? JSONDecoder().decode(Self.self, from: data)
    }

    /// Returns whether the widget timeline needs to be refreshed.
    static func save(_ snapshot: Self?) throws -> Bool {
        guard let fileURL else { return false }
        if let snapshot {
            guard load() != snapshot else { return false }
            try JSONEncoder().encode(snapshot).write(to: fileURL, options: .atomic)
        } else {
            guard FileManager.default.fileExists(atPath: fileURL.path) else { return false }
            try FileManager.default.removeItem(at: fileURL)
        }
        return true
    }
}
