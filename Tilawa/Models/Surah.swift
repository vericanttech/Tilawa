import Foundation

struct Surah: Codable, Identifiable {
    let id: Int
    let name: String
    let transliteration: String
    let nameArabic: String
    let type: String
    let totalVerses: Int
    let verses: [Verse]
    let chunks: [Chunk]

    enum CodingKeys: String, CodingKey {
        case id, name, transliteration, type, verses, chunks
        case nameArabic = "name_arabic"
        case totalVerses = "total_verses"
    }
}

struct Verse: Codable, Identifiable {
    let id: Int
    let text: String
    let transliteration: String
    /// English meaning. Optional until the bundled data includes a licensed translation.
    let translation: String?
    /// Translator's footnotes, e.g. "[2] Allāh is a proper name…".
    let footnotes: String?
    let wordCount: Int
    let durationSeconds: Int

    enum CodingKeys: String, CodingKey {
        case id, text, transliteration, translation, footnotes
        case wordCount = "word_count"
        case durationSeconds = "duration_seconds"
    }

    /// Arabic words, used by the fading muraja'ah view.
    var words: [String] {
        text.split(separator: " ").map(String.init)
    }

    /// Transliteration words, for muraja'ah by people who don't read the Arabic script.
    var transliterationWords: [String] {
        transliteration.split(separator: " ").map(String.init)
    }
}

extension Surah {
    /// One session's page: consecutive chunks from `start`, adding chunks until they fill about `seconds`
    /// of reading (reading with meaning takes longer). Always at least one chunk; stops at the surah's end.
    func pageChunks(from start: Int, seconds: Int, withMeaning: Bool) -> Range<Int> {
        guard !chunks.isEmpty else { return 0..<0 }
        let first = min(max(0, start), chunks.count - 1)
        let scale = withMeaning ? 1.6 : 1.0
        var end = first
        var total = 0.0
        repeat {
            total += Double(chunks[end].durationSeconds) * scale
            end += 1
        } while end < chunks.count && total < Double(seconds)
        return first..<end
    }

    func verses(inChunks range: Range<Int>) -> [Verse] {
        chunks[range].flatMap(\.ayahIds).compactMap { id in self.verses.first { $0.id == id } }
    }

    /// Index of the chunk holding ayah `id`.
    func chunkIndex(of id: Int) -> Int? {
        chunks.firstIndex { $0.ayahIds.contains(id) }
    }
}

struct Chunk: Codable {
    let ayahIds: [Int]
    let durationSeconds: Int

    enum CodingKeys: String, CodingKey {
        case ayahIds = "ayah_ids"
        case durationSeconds = "duration_seconds"
    }
}
