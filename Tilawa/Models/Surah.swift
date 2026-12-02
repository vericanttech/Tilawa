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

// MARK: - Mushaf pages

/// Pages (604) and juz of the Madani Mushaf. Data: Tanzil Quran Metadata 1.0, tanzil.net (CC BY 3.0).
enum Mushaf {
    static let pageCount = 604

    struct Ref: Hashable, Comparable {
        let surah: Int
        let ayah: Int
        static func < (a: Ref, b: Ref) -> Bool { (a.surah, a.ayah) < (b.surah, b.ayah) }
    }

    /// A line of the page thumbnail: a surah's title band, or a line of text with the verses on it.
    struct Line: Identifiable {
        let id: Int
        let isHeader: Bool
        let refs: Set<Ref>
    }

    /// First (surah, ayah) of each page, flattened; the last pair marks the end of the Quran.
    private static let pageStarts: [Int] = [
        1, 1, 2, 1, 2, 6, 2, 17, 2, 25, 2, 30, 2, 38, 2, 49, 2, 58, 2, 62,
        2, 70, 2, 77, 2, 84, 2, 89, 2, 94, 2, 102, 2, 106, 2, 113, 2, 120, 2, 127,
        2, 135, 2, 142, 2, 146, 2, 154, 2, 164, 2, 170, 2, 177, 2, 182, 2, 187, 2, 191,
        2, 197, 2, 203, 2, 211, 2, 216, 2, 220, 2, 225, 2, 231, 2, 234, 2, 238, 2, 246,
        2, 249, 2, 253, 2, 257, 2, 260, 2, 265, 2, 270, 2, 275, 2, 282, 2, 283, 3, 1,
        3, 10, 3, 16, 3, 23, 3, 30, 3, 38, 3, 46, 3, 53, 3, 62, 3, 71, 3, 78,
        3, 84, 3, 92, 3, 101, 3, 109, 3, 116, 3, 122, 3, 133, 3, 141, 3, 149, 3, 154,
        3, 158, 3, 166, 3, 174, 3, 181, 3, 187, 3, 195, 4, 1, 4, 7, 4, 12, 4, 15,
        4, 20, 4, 24, 4, 27, 4, 34, 4, 38, 4, 45, 4, 52, 4, 60, 4, 66, 4, 75,
        4, 80, 4, 87, 4, 92, 4, 95, 4, 102, 4, 106, 4, 114, 4, 122, 4, 128, 4, 135,
        4, 141, 4, 148, 4, 155, 4, 163, 4, 171, 4, 176, 5, 3, 5, 6, 5, 10, 5, 14,
        5, 18, 5, 24, 5, 32, 5, 37, 5, 42, 5, 46, 5, 51, 5, 58, 5, 65, 5, 71,
        5, 77, 5, 83, 5, 90, 5, 96, 5, 104, 5, 109, 5, 114, 6, 1, 6, 9, 6, 19,
        6, 28, 6, 36, 6, 45, 6, 53, 6, 60, 6, 69, 6, 74, 6, 82, 6, 91, 6, 95,
        6, 102, 6, 111, 6, 119, 6, 125, 6, 132, 6, 138, 6, 143, 6, 147, 6, 152, 6, 158,
        7, 1, 7, 12, 7, 23, 7, 31, 7, 38, 7, 44, 7, 52, 7, 58, 7, 68, 7, 74,
        7, 82, 7, 88, 7, 96, 7, 105, 7, 121, 7, 131, 7, 138, 7, 144, 7, 150, 7, 156,
        7, 160, 7, 164, 7, 171, 7, 179, 7, 188, 7, 196, 8, 1, 8, 9, 8, 17, 8, 26,
        8, 34, 8, 41, 8, 46, 8, 53, 8, 62, 8, 70, 9, 1, 9, 7, 9, 14, 9, 21,
        9, 27, 9, 32, 9, 37, 9, 41, 9, 48, 9, 55, 9, 62, 9, 69, 9, 73, 9, 80,
        9, 87, 9, 94, 9, 100, 9, 107, 9, 112, 9, 118, 9, 123, 10, 1, 10, 7, 10, 15,
        10, 21, 10, 26, 10, 34, 10, 43, 10, 54, 10, 62, 10, 71, 10, 79, 10, 89, 10, 98,
        10, 107, 11, 6, 11, 13, 11, 20, 11, 29, 11, 38, 11, 46, 11, 54, 11, 63, 11, 72,
        11, 82, 11, 89, 11, 98, 11, 109, 11, 118, 12, 5, 12, 15, 12, 23, 12, 31, 12, 38,
        12, 44, 12, 53, 12, 64, 12, 70, 12, 79, 12, 87, 12, 96, 12, 104, 13, 1, 13, 6,
        13, 14, 13, 19, 13, 29, 13, 35, 13, 43, 14, 6, 14, 11, 14, 19, 14, 25, 14, 34,
        14, 43, 15, 1, 15, 16, 15, 32, 15, 52, 15, 71, 15, 91, 16, 7, 16, 15, 16, 27,
        16, 35, 16, 43, 16, 55, 16, 65, 16, 73, 16, 80, 16, 88, 16, 94, 16, 103, 16, 111,
        16, 119, 17, 1, 17, 8, 17, 18, 17, 28, 17, 39, 17, 50, 17, 59, 17, 67, 17, 76,
        17, 87, 17, 97, 17, 105, 18, 5, 18, 16, 18, 21, 18, 28, 18, 35, 18, 46, 18, 54,
        18, 62, 18, 75, 18, 84, 18, 98, 19, 1, 19, 12, 19, 26, 19, 39, 19, 52, 19, 65,
        19, 77, 19, 96, 20, 13, 20, 38, 20, 52, 20, 65, 20, 77, 20, 88, 20, 99, 20, 114,
        20, 126, 21, 1, 21, 11, 21, 25, 21, 36, 21, 45, 21, 58, 21, 73, 21, 82, 21, 91,
        21, 102, 22, 1, 22, 6, 22, 16, 22, 24, 22, 31, 22, 39, 22, 47, 22, 56, 22, 65,
        22, 73, 23, 1, 23, 18, 23, 28, 23, 43, 23, 60, 23, 75, 23, 90, 23, 105, 24, 1,
        24, 11, 24, 21, 24, 28, 24, 32, 24, 37, 24, 44, 24, 54, 24, 59, 24, 62, 25, 3,
        25, 12, 25, 21, 25, 33, 25, 44, 25, 56, 25, 68, 26, 1, 26, 20, 26, 40, 26, 61,
        26, 84, 26, 112, 26, 137, 26, 160, 26, 184, 26, 207, 27, 1, 27, 14, 27, 23, 27, 36,
        27, 45, 27, 56, 27, 64, 27, 77, 27, 89, 28, 6, 28, 14, 28, 22, 28, 29, 28, 36,
        28, 44, 28, 51, 28, 60, 28, 71, 28, 78, 28, 85, 29, 7, 29, 15, 29, 24, 29, 31,
        29, 39, 29, 46, 29, 53, 29, 64, 30, 6, 30, 16, 30, 25, 30, 33, 30, 42, 30, 51,
        31, 1, 31, 12, 31, 20, 31, 29, 32, 1, 32, 12, 32, 21, 33, 1, 33, 7, 33, 16,
        33, 23, 33, 31, 33, 36, 33, 44, 33, 51, 33, 55, 33, 63, 34, 1, 34, 8, 34, 15,
        34, 23, 34, 32, 34, 40, 34, 49, 35, 4, 35, 12, 35, 19, 35, 31, 35, 39, 35, 45,
        36, 13, 36, 28, 36, 41, 36, 55, 36, 71, 37, 1, 37, 25, 37, 52, 37, 77, 37, 103,
        37, 127, 37, 154, 38, 1, 38, 17, 38, 27, 38, 43, 38, 62, 38, 84, 39, 6, 39, 11,
        39, 22, 39, 32, 39, 41, 39, 48, 39, 57, 39, 68, 39, 75, 40, 8, 40, 17, 40, 26,
        40, 34, 40, 41, 40, 50, 40, 59, 40, 67, 40, 78, 41, 1, 41, 12, 41, 21, 41, 30,
        41, 39, 41, 47, 42, 1, 42, 11, 42, 16, 42, 23, 42, 32, 42, 45, 42, 52, 43, 11,
        43, 23, 43, 34, 43, 48, 43, 61, 43, 74, 44, 1, 44, 19, 44, 40, 45, 1, 45, 14,
        45, 23, 45, 33, 46, 6, 46, 15, 46, 21, 46, 29, 47, 1, 47, 12, 47, 20, 47, 30,
        48, 1, 48, 10, 48, 16, 48, 24, 48, 29, 49, 5, 49, 12, 50, 1, 50, 16, 50, 36,
        51, 7, 51, 31, 51, 52, 52, 15, 52, 32, 53, 1, 53, 27, 53, 45, 54, 7, 54, 28,
        54, 50, 55, 17, 55, 41, 55, 68, 56, 17, 56, 51, 56, 77, 57, 4, 57, 12, 57, 19,
        57, 25, 58, 1, 58, 7, 58, 12, 58, 22, 59, 4, 59, 10, 59, 17, 60, 1, 60, 6,
        60, 12, 61, 6, 62, 1, 62, 9, 63, 5, 64, 1, 64, 10, 65, 1, 65, 6, 66, 1,
        66, 8, 67, 1, 67, 13, 67, 27, 68, 16, 68, 43, 69, 9, 69, 35, 70, 11, 70, 40,
        71, 11, 72, 1, 72, 14, 73, 1, 73, 20, 74, 18, 74, 48, 75, 20, 76, 6, 76, 26,
        77, 20, 78, 1, 78, 31, 79, 16, 80, 1, 81, 1, 82, 1, 83, 7, 83, 35, 85, 1,
        86, 1, 87, 16, 89, 1, 89, 24, 91, 1, 92, 15, 95, 1, 97, 1, 98, 8, 100, 10,
        103, 1, 106, 1, 109, 1, 112, 1, 115, 1,
    ]

    /// First (surah, ayah) of each juz, flattened; the last pair marks the end.
    private static let juzStarts: [Int] = [
        1, 1, 2, 142, 2, 253, 3, 93, 4, 24, 4, 148, 5, 82, 6, 111, 7, 88, 8, 41,
        9, 93, 11, 6, 12, 53, 15, 1, 17, 1, 18, 75, 21, 1, 23, 1, 25, 21, 27, 56,
        29, 46, 33, 31, 36, 28, 39, 32, 41, 47, 46, 1, 51, 31, 58, 1, 67, 1, 78, 1,
        115, 1,
    ]

    private static func start(_ table: [Int], _ index: Int) -> Ref { Ref(surah: table[index * 2], ayah: table[index * 2 + 1]) }

    /// The page (1…604) holding surah:ayah.
    static func page(surah: Int, ayah: Int) -> Int {
        let ref = Ref(surah: surah, ayah: ayah)
        var low = 0, high = pageCount - 1
        while low < high {
            let mid = (low + high + 1) / 2
            if start(pageStarts, mid) <= ref { low = mid } else { high = mid - 1 }
        }
        return low + 1
    }

    static func juz(page: Int) -> Int {
        let first = start(pageStarts, page - 1)
        return (0..<30).last { start(juzStarts, $0) <= first }.map { $0 + 1 } ?? 1
    }

    /// The verses on `page`, in order.
    static func refs(onPage page: Int, quran: QuranService) -> [Ref] {
        guard (1...pageCount).contains(page) else { return [] }
        let end = start(pageStarts, page)
        var ref = start(pageStarts, page - 1)
        var result: [Ref] = []
        while ref < end, let surah = quran.surah(id: ref.surah) {
            result.append(ref)
            ref = ref.ayah < surah.totalVerses ? Ref(surah: ref.surah, ayah: ref.ayah + 1) : Ref(surah: ref.surah + 1, ayah: 1)
        }
        return result
    }

    /// The page as lines: a title band where a surah starts, and text lines shared out by verse length.
    /// Tanzil gives the verses on each page, not where lines break, so this is close but not line-exact.
    static func lines(onPage page: Int, quran: QuranService) -> [Line] {
        let refs = refs(onPage: page, quran: quran)
        guard !refs.isEmpty else { return [] }
        let words = refs.map { ref in max(1, quran.surah(id: ref.surah)?.verses.first { $0.id == ref.ayah }?.wordCount ?? 1) }
        let total = Double(words.reduce(0, +))
        let headers = refs.filter { $0.ayah == 1 }.count
        let textLines = max(1, (page <= 2 ? 8 : 15) - headers)
        var starts: [Double] = []
        var running = 0.0
        for w in words { starts.append(running); running += Double(w) }

        var lines: [Line] = []
        var headerDone = Set<Ref>()
        for k in 0..<textLines {
            let from = total * Double(k) / Double(textLines)
            let to = total * Double(k + 1) / Double(textLines)
            // A surah's title band comes before the line its first verse starts on.
            for (i, ref) in refs.enumerated() where ref.ayah == 1 && !headerDone.contains(ref) && starts[i] < to {
                headerDone.insert(ref)
                lines.append(Line(id: lines.count, isHeader: true, refs: [ref]))
            }
            let on = refs.indices.filter { starts[$0] < to && starts[$0] + Double(words[$0]) > from }.map { refs[$0] }
            lines.append(Line(id: lines.count, isHeader: false, refs: Set(on)))
        }
        return lines
    }

    /// "٣" for 3.
    static func arabicNumber(_ n: Int) -> String {
        let digits = Array("٠١٢٣٤٥٦٧٨٩")
        return String(String(n).compactMap { $0.wholeNumberValue.map { digits[$0] } })
    }
}

// MARK: - What has been read, page by page

extension Mushaf {
    /// Verses in each surah, in order: 6,236 in all.
    static let verseCounts: [Int] = [
        7, 286, 200, 176, 120, 165, 206, 75, 129, 109, 123, 111, 43, 52, 99, 128, 111, 110, 98,
        135, 112, 78, 118, 64, 77, 227, 93, 88, 69, 60, 34, 30, 73, 54, 45, 83, 182, 88,
        75, 85, 54, 53, 89, 59, 37, 35, 38, 29, 18, 45, 60, 49, 62, 55, 78, 96, 29,
        22, 24, 13, 14, 11, 11, 18, 12, 12, 30, 52, 52, 44, 28, 28, 20, 56, 40, 31,
        50, 40, 46, 42, 29, 19, 36, 25, 22, 17, 19, 26, 30, 20, 15, 21, 11, 8, 8,
        19, 5, 8, 8, 11, 11, 8, 3, 9, 5, 4, 7, 3, 6, 3, 5, 4, 5, 6,
    ]
    static let ayahCount = 6236
    private static let offsets: [Int] = verseCounts.reduce(into: [0]) { $0.append($0.last! + $1) }

    /// The ayah's place in the whole Quran, from 0.
    static func index(surah: Int, ayah: Int) -> Int { offsets[surah - 1] + ayah - 1 }

    /// The ayah at place `index` in the whole Quran.
    static func ref(_ index: Int) -> Ref {
        let i = min(max(index, 0), ayahCount - 1)
        let surah = (1...114).last { offsets[$0 - 1] <= i } ?? 1
        return Ref(surah: surah, ayah: i - offsets[surah - 1] + 1)
    }

    /// The ayahs on a page, as places in the whole Quran.
    static func indices(onPage page: Int) -> Range<Int> {
        let a = start(pageStarts, page - 1), b = start(pageStarts, page)
        return index(surah: a.surah, ayah: a.ayah)..<index(surah: b.surah, ayah: b.ayah)
    }

    /// The pages of a juz.
    static func pages(ofJuz juz: Int) -> ClosedRange<Int> {
        let first = start(juzStarts, juz - 1)
        let next = start(juzStarts, juz)
        let last = juz == 30 ? pageCount : page(surah: next.surah, ayah: next.ayah) - 1
        return page(surah: first.surah, ayah: first.ayah)...max(last, page(surah: first.surah, ayah: first.ayah))
    }

    /// Marks reading from a juz or page picked on Progress in `ReadingSegment.wirdId`: outside the main
    /// surah, the wird and the khatm.
    static let readHereId = -2

    /// The ayahs of a juz, as places in the whole Quran.
    static func indices(ofJuz juz: Int) -> Range<Int> {
        let a = start(juzStarts, juz - 1), b = start(juzStarts, juz)
        return index(surah: a.surah, ayah: a.ayah)..<index(surah: b.surah, ayah: b.ayah)
    }

    /// The surahs in a juz, each with its first ayah inside the juz.
    static func surahs(inJuz juz: Int) -> [Ref] {
        let range = indices(ofJuz: juz)
        let first = ref(range.lowerBound), last = ref(range.upperBound - 1)
        return (first.surah...last.surah).map { Ref(surah: $0, ayah: $0 == first.surah ? first.ayah : 1) }
    }

    /// The first ayah in `range` not read yet, or nil when all are read.
    static func firstUnread(_ readAyahs: Data, in range: Range<Int>) -> Int? {
        let bytes = [UInt8](readAyahs)
        return range.first { !($0 >> 3 < bytes.count && bytes[$0 >> 3] & (1 << UInt8($0 & 7)) != 0) }
    }

    /// Where to carry on in `range`: the first unread ayah after the last one read, else the first unread.
    static func nextUnread(_ readAyahs: Data, in range: Range<Int>) -> Int? {
        let bytes = [UInt8](readAyahs)
        guard let last = range.last(where: { $0 >> 3 < bytes.count && bytes[$0 >> 3] & (1 << UInt8($0 & 7)) != 0 }) else {
            return firstUnread(readAyahs, in: range)
        }
        return firstUnread(readAyahs, in: (last + 1)..<range.upperBound) ?? firstUnread(readAyahs, in: range)
    }

    enum PageState { case unread, partial, read }

    /// How much of each page (1...604, at [page - 1]) has been read.
    static func pageStates(_ readAyahs: Data) -> [PageState] {
        let bytes = [UInt8](readAyahs)
        func isRead(_ i: Int) -> Bool { i >> 3 < bytes.count && bytes[i >> 3] & (1 << UInt8(i & 7)) != 0 }
        return (1...pageCount).map { page in
            let range = indices(onPage: page)
            let read = range.filter(isRead).count
            return read == 0 ? .unread : read == range.count ? .read : .partial
        }
    }

    /// Marks ayahs as read. Pages this finishes are remembered as lit today (unless `countsToday` is false).
    static func markRead(surah: Int, ayahs: [Int], in state: inout AppState, now: Date = Date(), countsToday: Bool = true) {
        guard (1...114).contains(surah), !ayahs.isEmpty else { return }
        var bytes = [UInt8](state.readAyahs)
        if bytes.count < (ayahCount + 7) / 8 { bytes += Array(repeating: 0, count: (ayahCount + 7) / 8 - bytes.count) }
        func complete(_ page: Int) -> Bool { indices(onPage: page).allSatisfy { bytes[$0 >> 3] & (1 << UInt8($0 & 7)) != 0 } }
        let valid = ayahs.filter { (1...verseCounts[surah - 1]).contains($0) }
        let touched = Set(valid.map { page(surah: surah, ayah: $0) })
        let before = Set(touched.filter(complete))
        for ayah in valid {
            let i = index(surah: surah, ayah: ayah)
            bytes[i >> 3] |= 1 << UInt8(i & 7)
        }
        state.readAyahs = Data(bytes)
        guard countsToday else { return }
        let today = Calendar.current.startOfDay(for: now)
        if state.pagesLitDay != today {
            state.pagesLitDay = today
            state.pagesLitToday = []
        }
        let lit = touched.filter { !before.contains($0) && complete($0) }.sorted()
        state.pagesLitToday += lit.filter { !state.pagesLitToday.contains($0) }
    }

    /// Pages lit today, in reading order.
    static func pagesLitToday(_ state: AppState, now: Date = Date()) -> [Int] {
        guard let day = state.pagesLitDay, Calendar.current.isDate(day, inSameDayAs: now) else { return [] }
        return state.pagesLitToday
    }

    /// Before this was kept, reading wasn't recorded by ayah: fill in what the saved progress shows
    /// (the main surah up to where the person is, or all of it after a pass; each wird read so far today).
    static func seedIfNeeded(_ state: inout AppState, quran: QuranService) {
        guard !state.readAyahsSeeded else { return }
        state.readAyahsSeeded = true
        if let surah = quran.surah(id: state.selectedSurahId) {
            let ayahs = state.timesThroughSurah > 0
                ? surah.verses.map(\.id)
                : surah.chunks.prefix(state.currentChunkIndex).flatMap(\.ayahIds)
            markRead(surah: surah.id, ayahs: ayahs, in: &state, countsToday: false)
        }
        for item in state.wird {
            let upTo = Wird.upTo(state, item)
            if upTo > 0 { markRead(surah: item.surahId, ayahs: Array(1...upTo), in: &state, countsToday: false) }
        }
    }
}
