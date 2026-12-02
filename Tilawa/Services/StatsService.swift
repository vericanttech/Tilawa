import Foundation

final class StatsService {
    static let shared = StatsService()
    private let stateKey = "tilawa.appState"

    private init() {}

    func loadState() -> AppState {
        guard let data = UserDefaults.standard.data(forKey: stateKey),
              let state = try? JSONDecoder().decode(AppState.self, from: data) else {
            return AppState()
        }
        return state
    }

    func saveState(_ state: AppState) {
        guard let data = try? JSONEncoder().encode(state) else { return }
        UserDefaults.standard.set(data, forKey: stateKey)
    }

    // MARK: - Reading (Get familiar / Read with meaning)

    /// Records a finished reading pause and moves to the next chunk.
    /// Returns true when this read completed a full pass through the surah.
    @discardableResult
    func recordRead(ayahCount: Int, state: inout AppState, surah: Surah, chunks: Int = 1) -> Bool {
        state.totalAyahsRead += ayahCount
        state.todayAyahsRead += ayahCount
        state.currentChunkIndex += max(1, chunks)
        var finishedPass = false
        if state.currentChunkIndex >= surah.chunks.count {
            state.currentChunkIndex = 0
            state.timesThroughSurah += 1
            state.surahsCompleted += 1
            finishedPass = true
        }
        logDay(ayahs: ayahCount, state: &state)
        updateStreak(state: &state)
        saveState(state)
        return finishedPass
    }

    /// Verses read outside the main surah (e.g. a wird): totals, history and streak only.
    func recordVerses(ayahCount: Int, state: inout AppState) {
        state.totalAyahsRead += ayahCount
        state.todayAyahsRead += ayahCount
        logDay(ayahs: ayahCount, state: &state)
        updateStreak(state: &state)
    }

    // MARK: - Muraja'ah

    /// The verse to review in the next pause: the most overdue verse, else the next verse
    /// never reviewed, else the verse coming due soonest (there is always something to recall).
    func nextReviewVerse(in surah: Surah, state: AppState, now: Date = Date()) -> Verse? {
        let items = state.reviewItems
        let due = surah.verses
            .filter { items[$0.id] != nil && items[$0.id]!.dueAt <= now }
            .sorted { items[$0.id]!.dueAt < items[$1.id]!.dueAt }
        if let first = due.first { return first }
        if let fresh = surah.verses.first(where: { items[$0.id] == nil }) { return fresh }
        return surah.verses.min { (items[$0.id]?.dueAt ?? now) < (items[$1.id]?.dueAt ?? now) }
    }

    /// Muraja'ah is for a surah you've memorized, so a verse you haven't reviewed yet starts with
    /// some words faded. The full verse (stage 0) only comes back after a miss.
    static let newVerseStage = 1

    func reviewStage(for verseId: Int, state: AppState) -> Int {
        state.reviewItems[verseId]?.stage ?? Self.newVerseStage
    }

    /// Records one muraja'ah pause. `recalled` is false when the person asked to see it again soon.
    func recordReview(verseId: Int, recalled: Bool, state: inout AppState, now: Date = Date()) {
        var item = state.reviewItems[verseId] ?? ReviewItem(stage: Self.newVerseStage)
        item.timesReviewed += 1
        if recalled {
            let wasStage = item.stage
            item.stage = min(item.stage + 1, 3)
            let interval: TimeInterval
            switch item.stage {
            case 1: interval = 30 * 60               // see it fading in 30 minutes
            case 2: interval = 2 * 60 * 60           // first word only a couple of hours later
            default:
                if wasStage < 3 {
                    interval = 24 * 60 * 60          // first full recall: tomorrow
                } else {
                    let days = min(30, max(2, (item.timesReviewed - 3) * 2))
                    interval = TimeInterval(days) * 24 * 60 * 60
                }
            }
            item.dueAt = now.addingTimeInterval(interval)
        } else {
            item.stage = max(item.stage - 1, 0)
            item.dueAt = now.addingTimeInterval(10 * 60)
        }
        state.reviewItems[verseId] = item
        state.totalReviews += 1
        state.totalAyahsRead += 1
        state.todayAyahsRead += 1
        logDay(ayahs: 1, state: &state)
        updateStreak(state: &state)
        saveState(state)
    }

    func strongVerseCount(in surah: Surah, state: AppState) -> Int {
        surah.verses.filter { state.reviewItems[$0.id]?.isStrong == true }.count
    }

    /// Verses due for review today, in order.
    func versesDueToday(in surah: Surah, state: AppState, now: Date = Date()) -> [Verse] {
        let endOfDay = Calendar.current.date(byAdding: .day, value: 1, to: Calendar.current.startOfDay(for: now)) ?? now
        return surah.verses
            .filter { (state.reviewItems[$0.id]?.dueAt ?? .distantFuture) < endOfDay }
            .sorted { (state.reviewItems[$0.id]?.dueAt ?? now) < (state.reviewItems[$1.id]?.dueAt ?? now) }
    }

    // MARK: - Streak & history

    func updateStreak(state: inout AppState) {
        let today = Calendar.current.startOfDay(for: Date())
        if let last = state.lastReadDate {
            let lastDay = Calendar.current.startOfDay(for: last)
            let diff = Calendar.current.dateComponents([.day], from: lastDay, to: today).day ?? 0
            if diff == 1 { state.streakDays += 1 }
            else if diff > 1 { state.streakDays = 1 }
            else if state.streakDays == 0 { state.streakDays = 1 }
        } else {
            state.streakDays = 1
        }
        state.longestStreak = max(state.longestStreak, state.streakDays)
        state.lastReadDate = Date()
    }

    private func logDay(ayahs: Int, state: inout AppState) {
        let day = Calendar.current.startOfDay(for: Date())
        state.dailyAyahs[day, default: 0] += ayahs
        // Keep roughly the last 3 months.
        if let cutoff = Calendar.current.date(byAdding: .day, value: -90, to: day) {
            state.dailyAyahs = state.dailyAyahs.filter { $0.key >= cutoff }
        }
    }

    /// Ayahs read per day for the last `days` days, oldest first.
    func history(days: Int, state: AppState) -> [Int] {
        let cal = Calendar.current
        let today = cal.startOfDay(for: Date())
        return (0..<days).reversed().map { offset in
            guard let day = cal.date(byAdding: .day, value: -offset, to: today) else { return 0 }
            return state.dailyAyahs[day] ?? 0
        }
    }

    func resetDailyCountIfNeeded(state: inout AppState) {
        let today = Calendar.current.startOfDay(for: Date())
        if let last = state.lastReadDate {
            let lastDay = Calendar.current.startOfDay(for: last)
            if lastDay < today {
                state.todayAyahsRead = 0
            }
        }
    }

    /// Zeros all reading statistics. Persists immediately.
    func resetProgress() {
        var state = loadState()
        state.totalAyahsRead = 0
        state.todayAyahsRead = 0
        state.streakDays = 0
        state.longestStreak = 0
        state.lastReadDate = nil
        state.currentChunkIndex = 0
        state.timesThroughSurah = 0
        state.surahsCompleted = 0
        state.reviewItems = [:]
        state.surahPlaces = [:]
        state.totalReviews = 0
        state.dailyAyahs = [:]
        state.wirdProgress = [:]
        state.wirdsCompleted = 0
        state.readAyahs = Data()
        state.pagesLitToday = []
        state.pagesLitDay = nil
        state.khatm = nil
        state.khatmsCompleted = 0
        saveState(state)
    }
}

// MARK: - Wird

/// Wird (الورد) rules for availability, progress, and recording reading.
enum Wird {
    /// Free users keep one wird; more is Tilawa Plus.
    static let freeLimit = 1

    /// One-tap suggestions for the common ones.
    struct Preset {
        let surahId: Int
        var weekdays: Set<Int> = []
        var everyDays: Int = 0
        let note: String
        /// Suggested reminder time, minutes after midnight.
        var remindAt: Int = 9 * 60
    }

    /// Worded in the app language, so built each time.
    static var presets: [Preset] { [
        Preset(surahId: 18, weekdays: [5], note: tr("preset.kahf"), remindAt: 9 * 60),
        Preset(surahId: 67, everyDays: 1, note: tr("preset.mulk"), remindAt: 21 * 60),
        Preset(surahId: 36, everyDays: 2, note: tr("preset.yasin"), remindAt: 7 * 60),
        Preset(surahId: 56, everyDays: 1, note: tr("preset.waqiah"), remindAt: 21 * 60),
        Preset(surahId: 32, everyDays: 1, note: tr("preset.sajdah"), remindAt: 21 * 60),
    ] }

    // Tilawa Plus is off for now: every wird is free and as many as you like. To bring it back, restore
    // these two and the commented-out test-build switch in HomeView.swift (WirdSettings).
    // static func canAdd(_ state: AppState) -> Bool { state.isPro || state.wird.count < freeLimit }
    // static func activeItems(_ state: AppState) -> [WirdItem] {
    //     state.isPro ? state.wird : Array(state.wird.prefix(freeLimit))
    // }
    static func canAdd(_ state: AppState) -> Bool { true }

    /// Items that count: all of them (with Tilawa Plus back, only the first `freeLimit` without it).
    static func activeItems(_ state: AppState) -> [WirdItem] { state.wird }

    static func available(_ state: AppState, now: Date = Date()) -> [WirdItem] {
        activeItems(state).filter { $0.isAvailable(at: now) }
    }

    /// Highest ayah read today for `item`; 0 if not started.
    static func upTo(_ state: AppState, _ item: WirdItem, now: Date = Date()) -> Int {
        guard let p = state.wirdProgress[item.id], Calendar.current.isDate(p.day, inSameDayAs: now) else { return 0 }
        return p.upTo
    }

    static func isFinished(_ state: AppState, _ item: WirdItem, surah: Surah, now: Date = Date()) -> Bool {
        upTo(state, item, now: now) >= surah.totalVerses
    }

    /// The first available wird that isn't finished, in list order.
    static func current(_ state: AppState, quran: QuranService = .shared, now: Date = Date()) -> WirdItem? {
        available(state, now: now).first { item in
            guard let surah = quran.surah(id: item.surahId) else { return false }
            return !isFinished(state, item, surah: surah, now: now)
        }
    }

    /// The next small piece of `surah` after ayah `upTo`, using the same chunks as normal pauses.
    static func nextVerses(_ surah: Surah, after upTo: Int, for state: AppState? = nil) -> [Verse] {
        // From the chunk holding the next unread ayah, starting at that ayah, so nothing is skipped;
        // with `state`, filled out to that person's session length.
        guard let start = surah.chunks.firstIndex(where: { ($0.ayahIds.last ?? 0) > upTo }) else { return [] }
        let range = state.map { surah.pageChunks(from: start, seconds: $0.readingSessionLength.seconds, withMeaning: $0.goal == .meaning) }
            ?? start..<(start + 1)
        return surah.verses(inChunks: range).filter { $0.id > upTo }
    }

    /// The person read `verses` of `item`'s surah. Returns whether that finished today's wird for it.
    @discardableResult
    static func record(_ state: inout AppState, item: WirdItem, surah: Surah, verses: [Verse], now: Date = Date()) -> Bool {
        let before = upTo(state, item, now: now)
        let after = max(before, verses.map(\.id).max() ?? before)
        let finished = before < surah.totalVerses && after >= surah.totalVerses
        let today = Calendar.current.startOfDay(for: now)
        state.wirdProgress = state.wirdProgress.filter { Calendar.current.isDate($0.value.day, inSameDayAs: today) }
        state.wirdProgress[item.id] = WirdProgress(day: today, upTo: after)
        if finished { state.wirdsCompleted += 1 }
        StatsService.shared.recordVerses(ayahCount: verses.count, state: &state)
        return finished
    }

    /// Next day `item` is due after today, for "Next: Friday".
    static func nextDueDay(_ item: WirdItem, from now: Date = Date()) -> Date? {
        let cal = Calendar.current
        let today = cal.startOfDay(for: now)
        return (1...60).lazy.compactMap { cal.date(byAdding: .day, value: $0, to: today) }.first { item.isDue(on: $0) }
    }
}

// MARK: - Khatm

/// Reading the whole Quran by a date: the pages for each day are worked out from what's left, so a missed
/// day or a big one simply changes the days ahead.
enum Khatm {
    /// Marks a khatm page in `ReadingSegment.wirdId` (wird ids are never negative).
    static let segmentId = -1

    private static var calendar: Calendar { Calendar.current }

    private static func days(from a: Date, to b: Date) -> Int {
        calendar.dateComponents([.day], from: calendar.startOfDay(for: a), to: calendar.startOfDay(for: b)).day ?? 0
    }

    static func start(page: Int, days count: Int, now: Date = Date()) -> KhatmPlan {
        let today = calendar.startOfDay(for: now)
        let next = Mushaf.indices(onPage: min(max(page, 1), Mushaf.pageCount)).lowerBound
        let end = calendar.date(byAdding: .day, value: max(count, 1) - 1, to: today) ?? today
        return KhatmPlan(startPage: page, startDay: today, endDay: end, next: next, dayStartNext: next, day: today)
    }

    /// A new date for the same plan: progress and today's count stay.
    static func reschedule(_ plan: KhatmPlan, days count: Int, now: Date = Date()) -> KhatmPlan {
        var plan = plan
        let today = calendar.startOfDay(for: now)
        plan.endDay = calendar.date(byAdding: .day, value: max(count, 1) - 1, to: today) ?? today
        return plan
    }

    static func isComplete(_ plan: KhatmPlan) -> Bool { plan.next >= Mushaf.ayahCount }

    /// Pages of the Mushaf wholly before place `next`.
    private static func pagesBefore(_ next: Int) -> Int {
        if next >= Mushaf.ayahCount { return Mushaf.pageCount }
        let ref = Mushaf.ref(next)
        return Mushaf.page(surah: ref.surah, ayah: ref.ayah) - 1
    }

    static func totalPages(_ plan: KhatmPlan) -> Int { Mushaf.pageCount - plan.startPage + 1 }
    static func pagesDone(_ plan: KhatmPlan) -> Int { min(max(pagesBefore(plan.next) - (plan.startPage - 1), 0), totalPages(plan)) }
    static func pagesLeft(_ plan: KhatmPlan) -> Int { totalPages(plan) - pagesDone(plan) }
    static func currentPage(_ plan: KhatmPlan) -> Int { isComplete(plan) ? Mushaf.pageCount : pagesBefore(plan.next) + 1 }
    static func daysLeft(_ plan: KhatmPlan, now: Date = Date()) -> Int { days(from: now, to: plan.endDay) + 1 }

    struct Today {
        /// Pages to read today to finish on time, worked out from what was left this morning.
        let target: Int
        let read: Int
        let left: Int
        /// Days left including today; 0 or less once the date has passed.
        let daysLeft: Int
        var overdue: Bool { daysLeft <= 0 }
    }

    static func today(_ plan: KhatmPlan, now: Date = Date()) -> Today {
        let morning = calendar.isDate(plan.day, inSameDayAs: now) ? plan.dayStartNext : plan.next
        let doneThisMorning = pagesBefore(morning)
        let read = pagesBefore(plan.next) - doneThisMorning
        let left = daysLeft(plan, now: now)
        guard left > 0 else { return Today(target: 0, read: read, left: 0, daysLeft: left) }
        let target = Int((Double(Mushaf.pageCount - doneThisMorning) / Double(left)).rounded(.up))
        return Today(target: target, read: read, left: max(target - read, 0), daysLeft: left)
    }

    /// Pages a day for `pages` over `days` days.
    static func perDay(pages: Int, days: Int) -> Int { Int((Double(pages) / Double(max(days, 1))).rounded(.up)) }

    /// Moves the plan on past `ayahs` of `surah`, if they carry on from where it is.
    static func record(_ plan: KhatmPlan, surah: Int, ayahs: [Int], now: Date = Date()) -> KhatmPlan {
        var plan = plan
        if !calendar.isDate(plan.day, inSameDayAs: now) {
            plan.day = calendar.startOfDay(for: now)
            plan.dayStartNext = plan.next
        }
        guard let lo = ayahs.min(), let hi = ayahs.max() else { return plan }
        let first = Mushaf.index(surah: surah, ayah: lo), last = Mushaf.index(surah: surah, ayah: hi)
        if first <= plan.next && last >= plan.next { plan.next = last + 1 }
        return plan
    }

    /// Days until the next Ramadan begins (to the day before), or nil when it is under way or under a week off.
    static func daysUntilRamadan(now: Date = Date()) -> Int? {
        let hijri = Calendar(identifier: .islamicUmmAlQura)
        let parts = hijri.dateComponents([.year, .month], from: now)
        guard let year = parts.year, let month = parts.month, month != 9 else { return nil }
        guard let ramadan = hijri.date(from: DateComponents(year: month < 9 ? year : year + 1, month: 9, day: 1)) else { return nil }
        let count = days(from: now, to: ramadan)
        return count >= 7 ? count : nil
    }
}
