import Foundation
import SwiftUI
import UserNotifications
import WidgetKit

@MainActor
final class AppStateStore: ObservableObject {
    @Published var state: AppState {
        didSet {
            L10n.language = state.language
            StatsService.shared.saveState(state)
            ShieldContext.write(from: state)
            if oldValue.reminderKey != state.reminderKey || oldValue.language != state.language { rescheduleReminders() }
            if oldValue.hasCompletedOnboarding && oldValue.remindersOn != state.remindersOn {
                Analytics.track(AnalyticsEvent.remindersChanged, ["on": state.remindersOn, "every_hours": state.remindEveryHours])
            }
            if oldValue.hasCompletedOnboarding != state.hasCompletedOnboarding ||
                oldValue.selectedSurahId != state.selectedSurahId ||
                oldValue.currentChunkIndex != state.currentChunkIndex ||
                oldValue.readIn != state.readIn ||
                oldValue.goal != state.goal ||
                oldValue.language != state.language {
                updateReadingWidget()
            }
        }
    }

    /// When the next reading reminder comes, or nil when they're off.
    @Published private(set) var nextReminderAt: Date?

    /// Rebuilds the queue of upcoming reminders (on launch, after reading, when settings change).
    func rescheduleReminders() {
        nextReminderAt = Reminders.reschedule(state: state)
    }

    init() {
        var loaded = StatsService.shared.loadState()
        StatsService.shared.resetDailyCountIfNeeded(state: &loaded)
        Mushaf.seedIfNeeded(&loaded, quran: QuranService.shared)
        L10n.language = loaded.language
        state = loaded
        ShieldContext.write(from: loaded)
    }

    @discardableResult
    func recordRead(ayahCount: Int, surah: Surah, chunks: Int = 1) -> Bool {
        StatsService.shared.recordRead(ayahCount: ayahCount, state: &state, surah: surah, chunks: chunks)
    }

    func recordReview(verseId: Int, recalled: Bool) {
        StatsService.shared.recordReview(verseId: verseId, recalled: recalled, state: &state)
    }

    /// Makes `id` the main surah. The place in the one left is kept, and coming back to a surah carries on there.
    func selectSurah(id: Int) {
        guard id != state.selectedSurahId else { return }
        var updated = state
        updated.surahPlaces[state.selectedSurahId] = SurahPlace(
            chunk: state.currentChunkIndex, timesThrough: state.timesThroughSurah, reviews: state.reviewItems
        )
        let back = updated.surahPlaces.removeValue(forKey: id) ?? SurahPlace()
        let chunks = QuranService.shared.surah(id: id)?.chunks.count ?? 1
        updated.selectedSurahId = id
        updated.currentChunkIndex = min(max(back.chunk, 0), max(chunks - 1, 0))
        updated.timesThroughSurah = back.timesThrough
        updated.reviewItems = back.reviews
        state = updated
    }

    func setGoal(_ goal: ReadingGoal) {
        if goal != state.goal && state.hasCompletedOnboarding {
            Analytics.track(AnalyticsEvent.goalChanged, ["goal": goal.rawValue])
        }
        state.goal = goal
        // Read with meaning starts in English; leaving it goes back to Arabic.
        // Someone who reads in transliteration keeps it.
        if goal == .meaning {
            state.readIn = .english
        } else if state.readIn == .english {
            state.readIn = .arabic
        }
    }

    func completeOnboarding() {
        state.hasCompletedOnboarding = true
        state.isFirstLaunch = false
        Analytics.track(AnalyticsEvent.onboardingDone, [
            "goal": state.goal.rawValue, "read_in": state.readIn.rawValue,
            "reminders": state.remindersOn, "session_minutes": state.readingSessionLength.rawValue,
        ])
    }

    // MARK: - Usage counts for a reading session

    private var sessionSource = "pause"
    private var sessionOpenedAt = Date()

    private func kind(_ wirdId: Int?) -> String {
        guard let wirdId else { return "main" }
        if wirdId == Mushaf.readHereId { return "mushaf" }
        return wirdId == Khatm.segmentId ? "khatm" : "wird"
    }

    /// A pause opened on its first page.
    func trackSessionStart(wirdId: Int?) {
        sessionSource = Analytics.nextSource
        Analytics.nextSource = "pause"
        sessionOpenedAt = Date()
        Analytics.track(AnalyticsEvent.sessionStart, ["source": sessionSource, "kind": kind(wirdId)])
    }

    /// A pause ended after `read` pages (no verses or surahs, only how much).
    func trackSessionDone(read: [ReadingSegment], finished: [String]) {
        guard let last = read.last else { return }
        Analytics.track(AnalyticsEvent.sessionDone, [
            "source": sessionSource, "kind": kind(last.wirdId), "goal": state.goal.rawValue,
            "read_in": state.readIn.rawValue, "verses": read.reduce(0) { $0 + $1.verses.count }, "pages": read.count,
            "minutes": min(max(Int(Date().timeIntervalSince(sessionOpenedAt) / 60), 0), 120),
            "finished_surah": !finished.isEmpty,
        ])
    }

    /// Reload state from UserDefaults (e.g. after StatsService.resetProgress()).
    func reloadFromStorage() {
        state = StatsService.shared.loadState()
    }

    // MARK: - Which wird the next pause reads

    enum GateWird: Equatable {
        /// Pauses from a paused app or its notification: today's wird first, if one is due.
        case auto
        /// "Read now" on Today: the main surah.
        case none
        /// A wird card's Read button.
        case item(Int)
        /// The khatm card's Read button.
        case khatm
        /// A juz or page picked on Progress: read from this ayah (its place in the Quran), page after page.
        case mushaf(Int)
    }

    /// Where the open "read here" pause started (see `GateWird.mushaf`).
    private var readHereFrom = 0

    /// Counts a whole Mushaf page as read, from the page reader on Progress: it lights on the map, counts
    /// toward today and the streak, and moves a khatm on if this is where it was. The main surah stays put.
    func markPageRead(_ page: Int) {
        guard (1...Mushaf.pageCount).contains(page) else { return }
        let refs = Mushaf.indices(onPage: page).map(Mushaf.ref)
        var updated = state
        for (surah, ayahs) in Dictionary(grouping: refs, by: \.surah).sorted(by: { $0.key < $1.key }) {
            let ids = ayahs.map(\.ayah)
            Mushaf.markRead(surah: surah, ayahs: ids, in: &updated)
            if let plan = updated.khatm { updated.khatm = Khatm.record(plan, surah: surah, ayahs: ids) }
        }
        StatsService.shared.recordVerses(ayahCount: refs.count, state: &updated)
        state = updated
        Analytics.track(AnalyticsEvent.sessionDone, ["source": "juz", "kind": "mushaf_page", "verses": refs.count, "pages": 1])
        rescheduleReminders()
    }

    /// Set just before a pause opens; back to `.auto` once it closes.
    @Published var gateWird: GateWird = .auto

    /// The wird item the pause about to open reads, or nil for the main surah.
    func resolveGateWird() -> Int? {
        switch gateWird {
        case .none: return nil
        case .item(let id): return id
        case .khatm: return Khatm.segmentId
        case .mushaf(let start):
            readHereFrom = min(max(start, 0), Mushaf.ayahCount - 1)
            return Mushaf.readHereId
        case .auto: return Wird.current(state)?.id
        }
    }

    // MARK: - Reading sessions (a pause, plus any "Keep reading")

    private var quran: QuranService { QuranService.shared }

    func updateReadingWidget() {
        var snapshot: ReadingWidgetSnapshot?
        if state.hasCompletedOnboarding {
            if quran.surahs.isEmpty { quran.load() }
            if let surah = quran.surah(id: state.selectedSurahId) {
                let isReview = state.goal == .review
                let verses = isReview ? [] : (firstSegment(wirdId: nil)?.verses ?? [])
                let ayahs = verses.prefix(3).map { verse in
                    if state.readIn == .transliteration {
                        return ReadingWidgetSnapshot.Ayah(id: verse.id, text: verse.transliteration, isArabic: false)
                    }
                    if state.readIn == .english, let translation = verse.translation {
                        return ReadingWidgetSnapshot.Ayah(id: verse.id, text: translation, isArabic: false)
                    }
                    return ReadingWidgetSnapshot.Ayah(id: verse.id, text: verse.text, isArabic: true)
                }
                let keys = ["widget.continue", "widget.pick_up", "widget.review_moment", "action.review_now", "goal.review.title"]
                var labels = Dictionary(uniqueKeysWithValues: keys.map { ($0, tr($0)) })
                labels["ayah"] = tr("ref.ayah", "%1$@")
                labels["ayahs"] = tr("ref.ayahs", "%1$@")
                snapshot = ReadingWidgetSnapshot(
                    surahName: surah.title, surahNumber: surah.id, ayahs: ayahs, isReview: isReview, labels: labels
                )
            }
        }
        do {
            if try ReadingWidgetSnapshot.save(snapshot) {
                WidgetCenter.shared.reloadTimelines(ofKind: ReadingWidgetSnapshot.kind)
            }
        } catch {
            print("Tilawa: failed to update the reading widget: \(error)")
        }
    }

    /// The first page of a pause.
    func firstSegment(wirdId: Int?) -> ReadingSegment? {
        if wirdId == Khatm.segmentId { return khatmSegment() }
        if wirdId == Mushaf.readHereId { return mushafSegment(from: readHereFrom, id: Mushaf.readHereId) }
        if let wirdId, let page = wirdSegment(wirdId, after: nil) { return page }
        return mainSegment(chunkIndex: state.currentChunkIndex)
    }

    /// What "Keep reading" shows after `after`: the rest of that wird surah, then the next wird due today,
    /// then the main surah (not in Muraja'ah, which reviews one verse at a time).
    /// `partial`: they stopped partway through `after`, so the main surah carries on from the next verse.
    func nextSegment(after: ReadingSegment, partial: Bool = false) -> ReadingSegment? {
        let lastId = after.verses.last?.id ?? 0
        // A khatm carries on through the Mushaf, page after page.
        if after.wirdId == Khatm.segmentId {
            return khatmSegment(after: Mushaf.index(surah: after.surah.id, ayah: max(lastId, 1)))
        }
        if after.wirdId == Mushaf.readHereId {
            return mushafSegment(from: Mushaf.index(surah: after.surah.id, ayah: max(lastId, 1)) + 1, id: Mushaf.readHereId)
        }
        if let wirdId = after.wirdId {
            if let page = wirdSegment(wirdId, after: lastId) { return page }
            for item in Wird.available(state) where item.id != wirdId {
                if let page = wirdSegment(item.id, after: nil) { return page }
            }
        }
        if state.goal == .review { return nil }
        guard let main = quran.surah(id: state.selectedSurahId), !main.chunks.isEmpty else { return nil }
        if after.wirdId != nil { return mainSegment(chunkIndex: state.currentChunkIndex) }
        if partial, after.surah.id == main.id, let page = mainSegment(chunkIndex: state.currentChunkIndex) {
            // The place stays on the chunk they were in; skip the verses of it they did read.
            let rest = page.verses.filter { $0.id > lastId }
            if !rest.isEmpty { return ReadingSegment(surah: page.surah, wirdId: nil, verses: rest) }
        }
        let index = main.chunks.firstIndex { $0.ayahIds.contains(lastId) }
        return mainSegment(chunkIndex: index.map { ($0 + 1) % main.chunks.count } ?? state.currentChunkIndex)
    }

    /// Counts `segment` as read. Returns the surah name if this finished it (a pass, or today's wird).
    func recordSegment(_ segment: ReadingSegment) -> String? {
        var marked = state
        Mushaf.markRead(surah: segment.surah.id, ayahs: segment.verses.map(\.id), in: &marked)
        state = marked
        if segment.wirdId == Mushaf.readHereId {
            // Counts as reading, and moves a khatm on if this is where it was.
            var updated = state
            StatsService.shared.recordVerses(ayahCount: segment.verses.count, state: &updated)
            if let plan = updated.khatm {
                updated.khatm = Khatm.record(plan, surah: segment.surah.id, ayahs: segment.verses.map(\.id))
            }
            state = updated
            return nil
        }
        if segment.wirdId == Khatm.segmentId {
            guard let plan = state.khatm else { return nil }
            let moved = Khatm.record(plan, surah: segment.surah.id, ayahs: segment.verses.map(\.id))
            let finished = !Khatm.isComplete(plan) && Khatm.isComplete(moved)
            let dayBefore = Khatm.today(plan)
            if dayBefore.left > 0 && Khatm.today(moved).left == 0 && !dayBefore.overdue {
                Analytics.track(AnalyticsEvent.khatmDayDone, ["days_left": dayBefore.daysLeft])
            }
            if finished {
                let days = (Calendar.current.dateComponents([.day], from: plan.startDay, to: Calendar.current.startOfDay(for: Date())).day ?? 0) + 1
                Analytics.track(AnalyticsEvent.khatmFinished, ["days_taken": days])
            }
            var updated = state
            StatsService.shared.recordVerses(ayahCount: segment.verses.count, state: &updated)
            updated.khatm = moved
            if finished { updated.khatmsCompleted += 1 }
            state = updated
            return finished ? tr("khatm.the_quran") : nil
        }
        if let wirdId = segment.wirdId {
            guard let item = state.wird.first(where: { $0.id == wirdId }) else { return nil }
            var updated = state
            let finished = Wird.record(&updated, item: item, surah: segment.surah, verses: segment.verses)
            state = updated
            return finished ? segment.surah.title : nil
        }
        // A page can hold several chunks: move past those read to their end. Someone who stopped partway
        // through one starts there again next time (the verses they did read are counted all the same).
        let lastId = segment.verses.last?.id ?? 0
        let chunks = Set(segment.verses.compactMap { segment.surah.chunkIndex(of: $0.id) })
        let chunksRead = chunks.filter { (segment.surah.chunks[$0].ayahIds.last ?? 0) <= lastId }.count
        guard chunksRead > 0 else {
            StatsService.shared.recordVerses(ayahCount: segment.verses.count, state: &state)
            return nil
        }
        let finishedPass = recordRead(ayahCount: segment.verses.count, surah: segment.surah, chunks: chunksRead)
        return finishedPass ? segment.surah.title : nil
    }

    /// What the done screen shows after `read` pages (already recorded).
    func doneInfo(read: [ReadingSegment], finished: [String]) -> DoneInfo? {
        guard let last = read.last, let lastVerse = last.verses.last else { return nil }
        let count = read.reduce(0) { $0 + $1.verses.count }
        let chip: String
        if let name = finished.last {
            chip = tr("done.finished", name)
        } else if last.wirdId == Khatm.segmentId || last.wirdId == Mushaf.readHereId {
            let page = Mushaf.page(surah: last.surah.id, ayah: lastVerse.id)
            chip = tr("mushaf.page_juz", page, Mushaf.juz(page: page))
        } else if let wirdId = last.wirdId {
            let upTo = state.wird.first { $0.id == wirdId }.map { Wird.upTo(state, $0) } ?? lastVerse.id
            chip = tr("done.progress", last.surah.title, upTo, last.surah.totalVerses)
        } else if state.goal == .familiar {
            chip = tr("done.time_through", last.surah.title, L10n.ordinal(state.timesThroughSurah + 1))
        } else {
            chip = tr("done.progress", last.surah.title, lastVerse.id, last.surah.totalVerses)
        }
        let keep = last.verses.last(where: { $0.translation != nil }) ?? lastVerse
        return DoneInfo(
            headline: trp("done.verses_read", count),
            chip: chip,
            cardLabel: tr("done.take_with_you"),
            cardText: keep.translation.map { "“\($0)”" } ?? keep.text,
            cardTextIsArabic: keep.translation == nil,
            cardRef: "\(last.surah.title) \(last.surah.id):\(keep.id)"
        )
    }

    private func mainSegment(chunkIndex: Int) -> ReadingSegment? {
        guard let main = quran.surah(id: state.selectedSurahId), !main.chunks.isEmpty else { return nil }
        // Enough verses to fill the session length.
        let range = main.pageChunks(from: chunkIndex, seconds: state.readingSessionLength.seconds, withMeaning: state.goal == .meaning)
        let verses = main.verses(inChunks: range)
        return verses.isEmpty ? nil : ReadingSegment(surah: main, wirdId: nil, verses: verses)
    }

    /// The next pages of the khatm: from where the plan is (or after place `after`), whole Mushaf pages until
    /// the session length is filled, within one surah (the next surah is the next page of reading).
    private func khatmSegment(after: Int? = nil) -> ReadingSegment? {
        guard let plan = state.khatm, !Khatm.isComplete(plan) else { return nil }
        return mushafSegment(from: max(plan.next, (after ?? -1) + 1), id: Khatm.segmentId)
    }

    /// Whole Mushaf pages from place `start` until the session length is filled, within one surah.
    private func mushafSegment(from start: Int, id: Int) -> ReadingSegment? {
        guard (0..<Mushaf.ayahCount).contains(start) else { return nil }
        let from = Mushaf.ref(start)
        guard let surah = quran.surah(id: from.surah) else { return nil }
        let scale = state.goal == .meaning ? 1.6 : 1.0
        let limit = Double(state.readingSessionLength.seconds)
        var verses: [Verse] = []
        var seconds = 0.0
        for verse in surah.verses where verse.id >= from.ayah {
            // Stop at the end of a page once there's enough to read.
            if seconds >= limit, let last = verses.last,
               Mushaf.page(surah: surah.id, ayah: verse.id) != Mushaf.page(surah: surah.id, ayah: last.id) { break }
            verses.append(verse)
            seconds += Double(verse.durationSeconds) * scale
        }
        return verses.isEmpty ? nil : ReadingSegment(surah: surah, wirdId: id, verses: verses)
    }

    // MARK: - Khatm

    func startKhatm(page: Int, days: Int) {
        state.khatm = Khatm.start(page: page, days: days)
        Analytics.track(AnalyticsEvent.khatmStarted, ["days": days, "start_juz": Mushaf.juz(page: page)])
    }

    func rescheduleKhatm(days: Int) {
        guard let plan = state.khatm else { return }
        state.khatm = Khatm.reschedule(plan, days: days)
    }

    func stopKhatm() {
        if let plan = state.khatm { Analytics.track(AnalyticsEvent.khatmStopped, ["pages_done": Khatm.pagesDone(plan)]) }
        state.khatm = nil
    }

    /// Next page of a wird surah, after ayah `after` (or after today's progress when nil).
    private func wirdSegment(_ id: Int, after: Int?) -> ReadingSegment? {
        guard let item = state.wird.first(where: { $0.id == id }),
              let surah = quran.surah(id: item.surahId) else { return nil }
        let verses = Wird.nextVerses(surah, after: max(after ?? 0, Wird.upTo(state, item)), for: state)
        return verses.isEmpty ? nil : ReadingSegment(surah: surah, wirdId: id, verses: verses)
    }

    // MARK: - Wird

    func addWird(surahId: Int, weekdays: Set<Int>, everyDays: Int, remindAt: Int? = nil) {
        guard Wird.canAdd(state) else { return }
        let id = (state.wird.map(\.id).max() ?? 0) + 1
        state.wird.append(WirdItem(id: id, surahId: surahId, weekdays: weekdays, everyDays: everyDays, remindAt: remindAt))
        Analytics.track(AnalyticsEvent.wirdAdded, [
            "every_days": everyDays, "weekdays": weekdays.count, "timed": remindAt != nil, "count": state.wird.count,
        ])
    }

    func updateWird(_ item: WirdItem) {
        guard let i = state.wird.firstIndex(where: { $0.id == item.id }) else { return }
        state.wird[i] = item
    }

    func removeWird(id: Int) {
        state.wird.removeAll { $0.id == id }
        state.wirdProgress[id] = nil
    }

    func moveWird(id: Int, by offset: Int) {
        guard let i = state.wird.firstIndex(where: { $0.id == id }) else { return }
        let j = min(max(0, i + offset), state.wird.count - 1)
        guard i != j else { return }
        var list = state.wird
        list.insert(list.remove(at: i), at: j)
        state.wird = list
    }
}

// MARK: - Reading reminders

/// Gentle reading reminders: every few hours inside the person's waking window, a notification with the next
/// few verses. iOS can't repeat "every 2 hours between 8 and 10", so the next few days are queued ahead and
/// rebuilt whenever the app opens or the person reads. If they stop opening the app, reminders end with the queue.
enum Reminders {
    static let idPrefix = "tilawa.reminder."
    /// How far ahead reminders are queued (iOS keeps at most 64 pending notifications per app).
    static let daysAhead = 3
    static let maxQueued = 48
    /// Ids 48..<64 are for wird reminders at their own time.
    static let maxWirdQueued = 16

    /// The next reminder after `from`, inside the window.
    static func nextAt(_ state: AppState, from: Date) -> Date {
        let cal = Calendar.current
        let candidate = from.addingTimeInterval(TimeInterval(state.remindEveryHours) * 3600)
        let day = cal.startOfDay(for: candidate)
        let start = cal.date(byAdding: .hour, value: min(max(state.remindFrom, 0), 23), to: day) ?? candidate
        let end = cal.date(byAdding: .hour, value: min(max(state.remindUntil, 1), 24), to: day) ?? candidate
        if candidate < start { return start }                                         // night: first thing in the morning
        if candidate >= end { return cal.date(byAdding: .day, value: 1, to: start) ?? start } // past the window: tomorrow
        return candidate
    }

    /// Replaces the queued reminders. Returns when the first one comes.
    @MainActor
    @discardableResult
    static func reschedule(state: AppState, now: Date = Date()) -> Date? {
        let center = UNUserNotificationCenter.current()
        // Fixed ids, removed in the same order as the adds below (a lookup first would race with them).
        center.removePendingNotificationRequests(withIdentifiers: (0..<64).map { "\(idPrefix)\($0)" })
        guard state.hasCompletedOnboarding else { return nil }

        let quran = QuranService.shared
        if quran.surahs.isEmpty { quran.load() }
        let horizon = now.addingTimeInterval(TimeInterval(daysAhead) * 24 * 3600)
        var times: [Date] = []
        if state.remindersOn {
            var t = nextAt(state, from: now)
            while t < horizon && times.count < maxQueued {
                times.append(t)
                t = nextAt(state, from: t)
            }
        }
        for (index, time) in times.enumerated() {
            guard let content = content(state: state, at: time, now: now, quran: quran) else { continue }
            add(center, id: index, at: time, content: content)
        }
        // A wird with its own time is reminded then, on its days, even with the regular reminders off.
        let wirdTimes = wirdTimes(state: state, now: now, horizon: horizon, quran: quran)
        for (index, entry) in wirdTimes.enumerated() {
            add(center, id: maxQueued + index, at: entry.time, content: entry.content)
        }
        return (times + wirdTimes.map { $0.time }).min()
    }

    private static func add(_ center: UNUserNotificationCenter, id: Int, at time: Date, content: UNMutableNotificationContent) {
        let parts = Calendar.current.dateComponents([.year, .month, .day, .hour, .minute], from: time)
        center.add(UNNotificationRequest(
            identifier: "\(idPrefix)\(id)",
            content: content,
            trigger: UNCalendarNotificationTrigger(dateMatching: parts, repeats: false)
        ))
    }

    /// Wird reminders at their own time over the next few days (skipping one already read today).
    private static func wirdTimes(state: AppState, now: Date, horizon: Date, quran: QuranService) -> [(time: Date, content: UNMutableNotificationContent)] {
        let cal = Calendar.current
        var result: [(time: Date, content: UNMutableNotificationContent)] = []
        for dayOffset in 0...daysAhead {
            guard let day = cal.date(byAdding: .day, value: dayOffset, to: cal.startOfDay(for: now)) else { continue }
            for item in Wird.activeItems(state) where item.isDue(on: day) {
                guard let time = item.scheduledTime(on: day, calendar: cal),
                      let surah = quran.surah(id: item.surahId),
                      time > now, time < horizon else { continue }
                let upTo = cal.isDate(day, inSameDayAs: now) ? Wird.upTo(state, item, now: now) : 0
                let verses = Wird.nextVerses(surah, after: upTo, for: state)
                guard !verses.isEmpty else { continue }
                let title = upTo == 0 ? tr("notif.wird_start", surah.title) : tr("notif.wird_continue", surah.title)
                result.append((time, reading(title: title, surah: surah, verses: verses, state: state)))
            }
        }
        return Array(result.sorted { $0.time < $1.time }.prefix(maxWirdQueued))
    }

    /// Clears reminders already showing (after the person reads).
    static func clearDelivered() {
        let center = UNUserNotificationCenter.current()
        center.getDeliveredNotifications { delivered in
            center.removeDeliveredNotifications(withIdentifiers: delivered.map(\.request.identifier).filter { $0.hasPrefix(idPrefix) })
        }
    }

    /// The verses a reminder offers: that day's wird first, else the main surah (a recall in muraja'ah).
    /// Queued ahead, so today's wird starts from today's progress and later days from the beginning.
    static func content(state: AppState, at time: Date, now: Date, quran: QuranService) -> UNMutableNotificationContent? {
        let sameDay = Calendar.current.isDate(time, inSameDayAs: now)
        for item in Wird.available(state, now: time) {
            guard let surah = quran.surah(id: item.surahId) else { continue }
            let upTo = sameDay ? Wird.upTo(state, item, now: now) : 0
            let verses = Wird.nextVerses(surah, after: upTo, for: state)
            if !verses.isEmpty {
                return reading(title: tr("notif.wird_today", surah.title), surah: surah, verses: verses, state: state)
            }
        }
        guard let surah = quran.surah(id: state.selectedSurahId), !surah.chunks.isEmpty else { return nil }
        if state.goal == .review {
            let content = UNMutableNotificationContent()
            content.title = tr("notif.quick_review", surah.title)
            if let verse = StatsService.shared.nextReviewVerse(in: surah, state: state, now: time) {
                content.body = tr("notif.recall", verse.id)
            } else {
                content.body = tr("remind.preview_recall")
            }
            content.sound = .default
            return content
        }
        let range = surah.pageChunks(from: state.currentChunkIndex, seconds: state.readingSessionLength.seconds, withMeaning: state.goal == .meaning)
        let verses = surah.verses(inChunks: range)
        guard !verses.isEmpty else { return nil }
        return reading(title: tr("notif.few_verses", surah.title), surah: surah, verses: verses, state: state)
    }

    private static func reading(title: String, surah: Surah, verses: [Verse], state: AppState) -> UNMutableNotificationContent {
        let first = verses[0]
        // The verse as the person reads it. The translation is shown as it is (QuranEnc asks it isn't changed).
        let line: String
        switch state.readIn {
        case .arabic: line = first.text
        case .transliteration: line = first.transliteration
        case .english: line = first.translation ?? first.transliteration
        }
        let range = verses.count == 1 ? "\(surah.id):\(first.id)" : "\(surah.id):\(first.id)–\(verses.last!.id)"
        let count = trp("count.verses", verses.count)
        let content = UNMutableNotificationContent()
        content.title = title
        content.body = "\(line)\n\(surah.title) \(range) · \(count)"
        content.sound = .default
        content.threadIdentifier = "tilawa.reminders"
        return content
    }
}

/// One page of reading in a pause: a few verses of the main surah, or of a wird surah.
struct ReadingSegment: Equatable {
    let surah: Surah
    let wirdId: Int?
    let verses: [Verse]

    /// Identifies the page (for resetting the timer and scroll position).
    var key: String { "\(surah.id)-\(wirdId ?? 0)-\(verses.first?.id ?? 0)" }

    static func == (a: ReadingSegment, b: ReadingSegment) -> Bool { a.key == b.key }
}

/// What the system shield (a separate extension) needs to know to word its message:
/// written to the shared App Group whenever the app state changes.
enum ShieldContext {
    static let suite = "group.com.tilawa.app"
    static let goalKey = "tilawa.shield.goal"
    static let surahNameKey = "tilawa.shield.surahName"
    static let detailKey = "tilawa.shield.detail"

    @MainActor
    static func write(from state: AppState) {
        guard Features.appPausing, let defaults = UserDefaults(suiteName: suite) else { return }
        defaults.set(state.goal.rawValue, forKey: goalKey)
        let quran = QuranService.shared
        if quran.surahs.isEmpty { quran.load() }
        // A wird due today comes first: the shield says so.
        if let item = Wird.current(state, quran: quran), let wirdSurah = quran.surah(id: item.surahId) {
            let verses = Wird.nextVerses(wirdSurah, after: Wird.upTo(state, item))
            let count = trp("count.verses", verses.count)
            defaults.set(ReadingGoal.familiar.rawValue, forKey: goalKey)
            defaults.set(wirdSurah.title, forKey: surahNameKey)
            defaults.set(tr("pause.wird", count, wirdSurah.title), forKey: detailKey)
            return
        }
        guard let surah = quran.surah(id: state.selectedSurahId) else { return }
        defaults.set(surah.title, forKey: surahNameKey)

        let detail: String
        switch state.goal {
        case .review:
            if let verse = StatsService.shared.nextReviewVerse(in: surah, state: state) {
                detail = tr("pause.review_ayah", surah.title, verse.id)
            } else {
                detail = tr("pause.review", surah.title)
            }
        case .familiar, .meaning:
            let index = min(state.currentChunkIndex, max(0, surah.chunks.count - 1))
            let chunk = surah.chunks.isEmpty ? nil : surah.chunks[index]
            let count = chunk?.ayahIds.count ?? 1
            var seconds = chunk?.durationSeconds ?? 20
            if state.goal == .meaning { seconds = Int(Double(seconds) * 1.6) }
            let verses = trp("count.verses", count)
            detail = tr(state.goal == .meaning ? "pause.read_meaning" : "pause.read", verses, surah.title, roundedSeconds(seconds))
        }
        defaults.set(detail, forKey: detailKey)
    }

    private static func roundedSeconds(_ s: Int) -> Int {
        max(5, Int((Double(s) / 5).rounded()) * 5)
    }
}
