package com.tilawa.app.data

/** Pages (604) and juz of the Madani Mushaf. Data: Tanzil Quran Metadata 1.0, tanzil.net (CC BY 3.0). Same as iOS. */
object Mushaf {
    const val PAGE_COUNT = 604

    /** Segment id for reading from a juz or page picked on Progress: outside the main surah, wird and khatm. */
    const val READ_HERE_ID = -2L

    data class Ref(val surah: Int, val ayah: Int) : Comparable<Ref> {
        override fun compareTo(other: Ref): Int = compareValuesBy(this, other, { it.surah }, { it.ayah })
    }

    /** A line of the page thumbnail: a surah's title band, or a line of text with the verses on it. */
    data class Line(val isHeader: Boolean, val refs: Set<Ref>)

    /** First (surah, ayah) of each page, flattened; the last pair marks the end of the Quran. */
    private val pageStarts = intArrayOf(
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
    )

    /** First (surah, ayah) of each juz, flattened; the last pair marks the end. */
    private val juzStarts = intArrayOf(
        1, 1, 2, 142, 2, 253, 3, 93, 4, 24, 4, 148, 5, 82, 6, 111, 7, 88, 8, 41,
        9, 93, 11, 6, 12, 53, 15, 1, 17, 1, 18, 75, 21, 1, 23, 1, 25, 21, 27, 56,
        29, 46, 33, 31, 36, 28, 39, 32, 41, 47, 46, 1, 51, 31, 58, 1, 67, 1, 78, 1,
        115, 1,
    )

    private fun start(table: IntArray, index: Int) = Ref(table[index * 2], table[index * 2 + 1])

    /** The page (1..604) holding surah:ayah. */
    fun page(surah: Int, ayah: Int): Int {
        val ref = Ref(surah, ayah)
        var low = 0
        var high = PAGE_COUNT - 1
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (start(pageStarts, mid) <= ref) low = mid else high = mid - 1
        }
        return low + 1
    }

    fun juz(page: Int): Int {
        val first = start(pageStarts, page - 1)
        return (0 until 30).lastOrNull { start(juzStarts, it) <= first }?.plus(1) ?: 1
    }

    /** The verses on [page], in order. */
    fun refs(page: Int, quran: QuranRepository): List<Ref> {
        if (page !in 1..PAGE_COUNT) return emptyList()
        val end = start(pageStarts, page)
        var ref = start(pageStarts, page - 1)
        val result = mutableListOf<Ref>()
        while (ref < end) {
            val surah = quran.surah(ref.surah) ?: break
            result += ref
            ref = if (ref.ayah < surah.totalVerses) Ref(ref.surah, ref.ayah + 1) else Ref(ref.surah + 1, 1)
        }
        return result
    }

    /**
     * The page as lines: a title band where a surah starts, and text lines shared out by verse length.
     * Tanzil gives the verses on each page, not where lines break, so this is close but not line-exact.
     */
    fun lines(page: Int, quran: QuranRepository): List<Line> {
        val refs = refs(page, quran)
        if (refs.isEmpty()) return emptyList()
        val words = refs.map { ref -> (quran.surah(ref.surah)?.verses?.firstOrNull { it.id == ref.ayah }?.wordCount ?: 1).coerceAtLeast(1) }
        val total = words.sum().toDouble()
        val headers = refs.count { it.ayah == 1 }
        val textLines = ((if (page <= 2) 8 else 15) - headers).coerceAtLeast(1)
        val starts = words.runningFold(0.0) { acc, w -> acc + w }.dropLast(1)
        val lines = mutableListOf<Line>()
        val headerDone = mutableSetOf<Ref>()
        for (k in 0 until textLines) {
            val from = total * k / textLines
            val to = total * (k + 1) / textLines
            // A surah's title band comes before the line its first verse starts on.
            refs.forEachIndexed { i, ref ->
                if (ref.ayah == 1 && ref !in headerDone && starts[i] < to) {
                    headerDone += ref
                    lines += Line(true, setOf(ref))
                }
            }
            val on = refs.indices.filter { starts[it] < to && starts[it] + words[it] > from }.map { refs[it] }.toSet()
            lines += Line(false, on)
        }
        return lines
    }

    // ---- What has been read, page by page

    /** Verses in each surah, in order: 6,236 in all. */
    val verseCounts = intArrayOf(
        7, 286, 200, 176, 120, 165, 206, 75, 129, 109, 123, 111, 43, 52, 99, 128, 111, 110, 98,
        135, 112, 78, 118, 64, 77, 227, 93, 88, 69, 60, 34, 30, 73, 54, 45, 83, 182, 88,
        75, 85, 54, 53, 89, 59, 37, 35, 38, 29, 18, 45, 60, 49, 62, 55, 78, 96, 29,
        22, 24, 13, 14, 11, 11, 18, 12, 12, 30, 52, 52, 44, 28, 28, 20, 56, 40, 31,
        50, 40, 46, 42, 29, 19, 36, 25, 22, 17, 19, 26, 30, 20, 15, 21, 11, 8, 8,
        19, 5, 8, 8, 11, 11, 8, 3, 9, 5, 4, 7, 3, 6, 3, 5, 4, 5, 6,
    )
    const val AYAH_COUNT = 6236
    private val offsets = IntArray(115).also { o -> for (i in 0 until 114) o[i + 1] = o[i] + verseCounts[i] }

    /** The ayah's place in the whole Quran, from 0. */
    fun index(surah: Int, ayah: Int): Int = offsets[surah - 1] + ayah - 1

    /** The ayah at place [index] in the whole Quran. */
    fun ref(index: Int): Ref {
        val i = index.coerceIn(0, AYAH_COUNT - 1)
        val surah = (1..114).last { offsets[it - 1] <= i }
        return Ref(surah, i - offsets[surah - 1] + 1)
    }

    /** The ayahs on a page, as places in the whole Quran. */
    fun indices(page: Int): IntRange {
        val a = start(pageStarts, page - 1)
        val b = start(pageStarts, page)
        return index(a.surah, a.ayah) until index(b.surah, b.ayah)
    }

    /** The pages of a juz. */
    fun pagesOfJuz(juz: Int): IntRange {
        val first = start(juzStarts, juz - 1)
        val next = start(juzStarts, juz)
        val firstPage = page(first.surah, first.ayah)
        val last = if (juz == 30) PAGE_COUNT else page(next.surah, next.ayah) - 1
        return firstPage..maxOf(last, firstPage)
    }

    /** The ayahs of a juz, as places in the whole Quran. */
    fun juzIndices(juz: Int): IntRange {
        val a = start(juzStarts, juz - 1)
        val b = start(juzStarts, juz)
        return index(a.surah, a.ayah) until index(b.surah, b.ayah)
    }

    /** The surahs in a juz, each with its first ayah inside the juz. */
    fun surahsIn(juz: Int): List<Ref> {
        val range = juzIndices(juz)
        val first = ref(range.first)
        val last = ref(range.last)
        return (first.surah..last.surah).map { Ref(it, if (it == first.surah) first.ayah else 1) }
    }

    /** The first ayah in [range] not read yet, or null when all are read. */
    fun firstUnread(readAyahs: ByteArray, range: IntRange): Int? = range.firstOrNull { !readAyahs.isRead(it) }

    /** Where to carry on in [range]: the first unread ayah after the last one read, else the first unread. */
    fun nextUnread(readAyahs: ByteArray, range: IntRange): Int? {
        val last = range.lastOrNull { readAyahs.isRead(it) } ?: return firstUnread(readAyahs, range)
        return firstUnread(readAyahs, last + 1..range.last) ?: firstUnread(readAyahs, range)
    }

    enum class PageState { UNREAD, PARTIAL, READ }

    private fun ByteArray.isRead(i: Int) = (i shr 3) < size && (this[i shr 3].toInt() and (1 shl (i and 7))) != 0

    /** How much of each page (1..604, at [page - 1]) has been read. */
    fun pageStates(readAyahs: ByteArray): List<PageState> = (1..PAGE_COUNT).map { page ->
        val range = indices(page)
        val read = range.count { readAyahs.isRead(it) }
        when (read) {
            0 -> PageState.UNREAD
            range.count() -> PageState.READ
            else -> PageState.PARTIAL
        }
    }

    /** Marks ayahs as read. Pages this finishes are remembered as lit today (unless [countsToday] is false). */
    fun markRead(state: AppState, surah: Int, ayahs: List<Int>, today: Long = Stats.today(), countsToday: Boolean = true): AppState {
        if (surah !in 1..114 || ayahs.isEmpty()) return state
        val bytes = state.readAyahs.copyOf((AYAH_COUNT + 7) / 8)
        fun complete(page: Int) = indices(page).all { bytes.isRead(it) }
        val valid = ayahs.filter { it in 1..verseCounts[surah - 1] }
        val touched = valid.map { page(surah, it) }.toSet()
        val before = touched.filter(::complete).toSet()
        for (ayah in valid) {
            val i = index(surah, ayah)
            bytes[i shr 3] = (bytes[i shr 3].toInt() or (1 shl (i and 7))).toByte()
        }
        if (!countsToday) return state.copy(readAyahs = bytes)
        val earlier = if (state.pagesLitDay == today) state.pagesLitToday else emptyList()
        val lit = touched.filter { it !in before && complete(it) && it !in earlier }.sorted()
        return state.copy(readAyahs = bytes, pagesLitToday = earlier + lit, pagesLitDay = today)
    }

    /** Pages lit today, in reading order. */
    fun pagesLitToday(state: AppState, today: Long = Stats.today()): List<Int> =
        if (state.pagesLitDay == today) state.pagesLitToday else emptyList()

    /**
     * Before this was kept, reading wasn't recorded by ayah: fill in what the saved progress shows
     * (the main surah up to where the person is, or all of it after a pass; each wird read so far today).
     */
    fun seedIfNeeded(state: AppState, quran: QuranRepository): AppState {
        if (state.readAyahsSeeded) return state
        var next = state.copy(readAyahsSeeded = true)
        quran.surah(state.selectedSurahId)?.let { surah ->
            val ayahs = if (state.timesThroughSurah > 0) surah.verses.map { it.id }
            else surah.chunks.take(state.currentChunkIndex).flatMap { it.ayahIds }
            next = markRead(next, surah.id, ayahs, countsToday = false)
        }
        for (item in state.wird) {
            val upTo = Wird.upTo(state, item)
            if (upTo > 0) next = markRead(next, item.surahId, (1..upTo).toList(), countsToday = false)
        }
        return next
    }

    /** "٣" for 3. */
    fun arabicNumber(n: Int): String = n.toString().map { "٠١٢٣٤٥٦٧٨٩"[it - '0'] }.joinToString("")
}
