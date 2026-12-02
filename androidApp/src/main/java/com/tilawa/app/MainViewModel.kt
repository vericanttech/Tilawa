package com.tilawa.app

import com.tilawa.app.data.SurahPlace
import com.tilawa.app.i18n.trp
import com.tilawa.app.i18n.tr
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.tilawa.app.blocking.AppBlockAccessibilityService
import com.tilawa.app.blocking.AppGuardRepository
import com.tilawa.app.data.AppState
import com.tilawa.app.data.DoneInfo
import com.tilawa.app.data.Features
import com.tilawa.app.data.GuardedApp
import com.tilawa.app.data.QuranRepository
import com.tilawa.app.data.ReadIn
import com.tilawa.app.data.ReadingGoal
import com.tilawa.app.data.StateStore
import com.tilawa.app.data.Stats
import com.tilawa.app.data.Surah
import com.tilawa.app.data.Verse
import com.tilawa.app.data.Wird
import com.tilawa.app.data.Mushaf
import com.tilawa.app.data.Khatm
import com.tilawa.app.analytics.Analytics
import com.tilawa.app.analytics.Events
import com.tilawa.app.data.WirdItem
import com.tilawa.app.reminders.Reminders

/** One page of reading in a pause: a few verses of the main surah, or of a wird surah. */
data class Segment(val surah: Surah, val wirdId: Long?, val verses: List<Verse>)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val stateStore = StateStore(application)
    val quran = QuranRepository(application)
    val appGuard = AppGuardRepository(application)

    var state by mutableStateOf(stateStore.load())
        private set
    /** Package that sent the person here (or [MANUAL_GATE]); null when no pause is showing. */
    var gatePackage by mutableStateOf<String?>(null)
        private set
    /** The wird this pause reads, or null for the main surah. */
    var gateWirdId by mutableStateOf<Long?>(null)
        private set
    /** Set after a pause is finished: shows the done screen. */
    var done by mutableStateOf<DoneInfo?>(null)
        private set
    var installedApps by mutableStateOf<List<GuardedApp>>(emptyList())
        private set
    var guardedPackages by mutableStateOf(appGuard.guardedPackages())
        private set

    init {
        Analytics.init(application)
        writePauseText()
        if (!state.readAyahsSeeded) update { Mushaf.seedIfNeeded(it, quran) }
    }

    val surah: Surah? get() = quran.surah(state.selectedSurahId)

    fun update(transform: (AppState) -> AppState) {
        val before = state
        state = transform(state)
        stateStore.save(state)
        writePauseText()
        val reminderChanged = before.remindersOn != state.remindersOn || before.remindEveryHours != state.remindEveryHours ||
            before.remindFrom != state.remindFrom || before.remindUntil != state.remindUntil ||
            before.hasCompletedOnboarding != state.hasCompletedOnboarding ||
            before.wird != state.wird || before.isPro != state.isPro
        if (reminderChanged) rescheduleReminders()
        if (before.hasCompletedOnboarding && before.remindersOn != state.remindersOn) {
            Analytics.track(Events.REMINDERS_CHANGED, "on" to state.remindersOn, "every_hours" to state.remindEveryHours)
        }
        val widgetChanged = before.hasCompletedOnboarding != state.hasCompletedOnboarding ||
            before.selectedSurahId != state.selectedSurahId || before.currentChunkIndex != state.currentChunkIndex ||
            before.readIn != state.readIn || before.goal != state.goal
        if (widgetChanged) com.tilawa.app.widget.ReadingWidget.refresh(getApplication())
    }

    /** When the next reminder comes (epoch millis), or null when they're off. */
    var nextReminderAt by mutableStateOf<Long?>(null)
        private set

    fun rescheduleReminders() {
        val app = getApplication<Application>()
        Reminders.reschedule(app, state)
        nextReminderAt = Reminders.nextTime(app)
    }

    fun refreshNextReminder() {
        val app = getApplication<Application>()
        Reminders.ensureScheduled(app)
        nextReminderAt = Reminders.nextTime(app)
    }

    /** Debug builds: shows a reminder right away. */
    fun testReminder() {
        val app = getApplication<Application>()
        kotlin.concurrent.thread { Reminders.post(app) }
    }

    fun completeOnboarding() {
        update { it.copy(hasCompletedOnboarding = true, isFirstLaunch = false) }
        Analytics.track(
            Events.ONBOARDING_DONE, "goal" to state.goal.name.lowercase(), "read_in" to state.readIn.name.lowercase(),
            "reminders" to state.remindersOn, "session_minutes" to state.readingSessionLength.seconds / 60,
        )
    }
    /** Read with meaning starts in English; leaving it goes back to Arabic. A reader who picked transliteration keeps it. */
    fun setGoal(goal: ReadingGoal) = update {
        if (goal != it.goal && it.hasCompletedOnboarding) Analytics.track(Events.GOAL_CHANGED, "goal" to goal.name.lowercase())
        val readIn = when {
            goal == ReadingGoal.MEANING -> ReadIn.ENGLISH
            it.readIn == ReadIn.ENGLISH -> ReadIn.ARABIC
            else -> it.readIn
        }
        it.copy(goal = goal, readIn = readIn)
    }

    /** Makes [id] the main surah. The place in the one left is kept, and coming back to a surah carries on there. */
    fun selectSurah(id: Int) {
        if (id == state.selectedSurahId) return
        update {
            val places = it.surahPlaces + (it.selectedSurahId to SurahPlace(it.currentChunkIndex, it.timesThroughSurah, it.reviewItems))
            val back = places[id] ?: SurahPlace()
            val chunks = quran.surah(id)?.chunks?.size ?: 1
            it.copy(
                selectedSurahId = id,
                currentChunkIndex = back.chunk.coerceIn(0, (chunks - 1).coerceAtLeast(0)),
                timesThroughSurah = back.timesThrough,
                reviewItems = back.reviews,
                surahPlaces = places - id,
            )
        }
    }

    /**
     * Reads from ayah [index] (its place in the Quran), page after page: a juz or page picked on Progress.
     * The main surah, wird and khatm stay where they are.
     */
    fun readFrom(index: Int, source: String) {
        readHereFrom = index.coerceIn(0, Mushaf.AYAH_COUNT - 1)
        showGate(null, wirdId = Mushaf.READ_HERE_ID, source = source)
    }

    private var readHereFrom = 0

    /**
     * Counts a whole Mushaf page as read, from the page reader on Progress: it lights on the map, counts
     * toward today and the streak, and moves a khatm on if this is where it was. The main surah stays put.
     */
    fun markPageRead(page: Int) {
        if (page !in 1..Mushaf.PAGE_COUNT) return
        val refs = Mushaf.indices(page).map { Mushaf.ref(it) }
        update { s ->
            var next = s
            for ((surah, ayahs) in refs.groupBy { it.surah }) {
                val ids = ayahs.map { it.ayah }
                next = Mushaf.markRead(next, surah, ids)
                next = next.copy(khatm = next.khatm?.let { Khatm.record(it, surah, ids) })
            }
            Stats.recordVerses(next, refs.size)
        }
        Analytics.track(Events.SESSION_DONE, "source" to "juz", "kind" to "mushaf_page", "verses" to refs.size, "pages" to 1)
        rescheduleReminders()
    }

    /**
     * Opens a pause. Pauses from a paused app (or its notification) read today's wird first, if one is due;
     * "Read now" on Today reads the main surah, and a wird card passes its own [wirdId].
     */
    fun showGate(packageName: String?, wirdId: Long? = null, useWird: Boolean = packageName != null, source: String? = null) {
        done = null
        gatePackage = packageName ?: MANUAL_GATE
        gateWirdId = wirdId ?: if (useWird) Wird.current(state, quran)?.id else null
        gateSource = source ?: when {
            packageName != null -> "pause"
            wirdId == Khatm.SEGMENT_ID -> "khatm_card"
            wirdId != null -> "wird_card"
            else -> "today"
        }
        gateOpenedAt = System.currentTimeMillis()
        Analytics.track(Events.SESSION_START, "source" to gateSource, "kind" to kindOf(gateWirdId))
    }

    /** Where the open pause came from, and when it opened (for the usage counts). */
    private var gateSource = "today"
    private var gateOpenedAt = 0L

    private fun kindOf(wirdId: Long?): String = when (wirdId) {
        null -> "main"
        Khatm.SEGMENT_ID -> "khatm"
        Mushaf.READ_HERE_ID -> "mushaf"
        else -> "wird"
    }

    fun dismissGate() { gatePackage = null; gateWirdId = null }
    fun refreshApps() { installedApps = appGuard.launcherApps() }

    fun toggleGuard(packageName: String, enabled: Boolean) {
        appGuard.setGuarded(packageName, enabled)
        guardedPackages = appGuard.guardedPackages()
    }

    val isManualGate: Boolean get() = gatePackage == MANUAL_GATE
    val targetApp: String? get() = gatePackage?.takeUnless { it == MANUAL_GATE }

    fun appLabel(packageName: String): String = runCatching {
        val pm = getApplication<Application>().packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    }.getOrDefault(tr("app.your_app"))

    // MARK: Reading sessions (a pause, plus any "Keep reading")

    /** The first page of this pause. */
    fun firstSegment(): Segment? =
        if (gateWirdId == Khatm.SEGMENT_ID) khatmSegment()
        else if (gateWirdId == Mushaf.READ_HERE_ID) mushafSegment(readHereFrom, Mushaf.READ_HERE_ID)
        else gateWirdId?.let { wirdSegment(it, after = null) } ?: mainSegment(state.currentChunkIndex)

    /**
     * What "Keep reading" shows after [after]: the rest of that wird surah, then the next wird due today,
     * then the main surah (not in Muraja'ah, which reviews one verse at a time).
     */
    fun nextSegment(after: Segment, partial: Boolean = false): Segment? {
        val lastId = after.verses.lastOrNull()?.id ?: 0
        // A khatm carries on through the Mushaf, page after page.
        if (after.wirdId == Khatm.SEGMENT_ID) return khatmSegment(after = Mushaf.index(after.surah.id, lastId))
        if (after.wirdId == Mushaf.READ_HERE_ID) return mushafSegment(Mushaf.index(after.surah.id, lastId) + 1, Mushaf.READ_HERE_ID)
        if (after.wirdId != null) {
            wirdSegment(after.wirdId, after = lastId)?.let { return it }
            Wird.available(state)
                .filter { it.id != after.wirdId }
                .firstNotNullOfOrNull { wirdSegment(it.id, after = null) }
                ?.let { return it }
        }
        if (state.goal == ReadingGoal.REVIEW) return null
        val main = surah ?: return null
        if (after.wirdId != null) return mainSegment(state.currentChunkIndex)
        if (partial && after.surah.id == main.id) {
            // Stopped partway: the place stays on the chunk they were in, so carry on from the next verse.
            mainSegment(state.currentChunkIndex)
                ?.let { seg -> seg.copy(verses = seg.verses.filter { it.id > lastId }) }
                ?.takeIf { it.verses.isNotEmpty() }
                ?.let { return it }
        }
        val index = main.chunks.indexOfFirst { lastId in it.ayahIds }
        return mainSegment(if (index < 0) state.currentChunkIndex else (index + 1) % main.chunks.size.coerceAtLeast(1))
    }

    /** Counts [segment] as read. Returns the surah name if this finished it (a pass, or today's wird). */
    fun recordSegment(segment: Segment): String? {
        update { Mushaf.markRead(it, segment.surah.id, segment.verses.map { v -> v.id }) }
        if (segment.wirdId == Mushaf.READ_HERE_ID) {
            // Counts as reading, and moves a khatm on if this is where it was.
            update { s -> Stats.recordVerses(s, segment.verses.size).copy(khatm = s.khatm?.let { Khatm.record(it, segment.surah.id, segment.verses.map { v -> v.id }) }) }
            return null
        }
        if (segment.wirdId == Khatm.SEGMENT_ID) {
            val plan = state.khatm ?: return null
            val moved = Khatm.record(plan, segment.surah.id, segment.verses.map { it.id })
            val finished = !Khatm.isComplete(plan) && Khatm.isComplete(moved)
            update { Stats.recordVerses(it, segment.verses.size).copy(khatm = moved, khatmsCompleted = it.khatmsCompleted + if (finished) 1 else 0) }
            val dayBefore = Khatm.today(plan)
            if (dayBefore.left > 0 && Khatm.today(moved).left == 0 && !dayBefore.overdue) {
                Analytics.track(Events.KHATM_DAY_DONE, "days_left" to dayBefore.daysLeft)
            }
            if (finished) Analytics.track(Events.KHATM_FINISHED, "days_taken" to (Stats.today() - plan.startDay + 1))
            return tr("khatm.the_quran").takeIf { finished }
        }
        if (segment.wirdId != null) {
            val item = state.wird.firstOrNull { it.id == segment.wirdId } ?: return null
            val (updated, finished) = Wird.record(state, item, segment.surah, segment.verses)
            update { updated }
            return segment.surah.title.takeIf { finished }
        }
        // Move past the chunks read to their end. Someone who stopped partway through one starts there again
        // next time (the verses they did read are counted all the same).
        val lastId = segment.verses.lastOrNull()?.id ?: 0
        val chunksRead = segment.verses.map { segment.surah.chunkIndexOf(it.id) }.filter { it >= 0 }.distinct()
            .count { (segment.surah.chunks[it].ayahIds.lastOrNull() ?: 0) <= lastId }
        if (chunksRead == 0) {
            update { Stats.recordVerses(it, segment.verses.size) }
            return null
        }
        val (updated, finishedPass) = Stats.recordRead(state, segment.verses.size, segment.surah.chunks.size, chunksRead)
        update { updated }
        return segment.surah.title.takeIf { finishedPass }
    }

    /** Ends the pause after [read] pages (already recorded) and shows the done screen. */
    fun finishSession(read: List<Segment>, finished: List<String>) {
        val last = read.lastOrNull() ?: return dismissGate()
        val count = read.sumOf { it.verses.size }
        Analytics.track(
            Events.SESSION_DONE,
            "source" to gateSource, "kind" to kindOf(last.wirdId), "goal" to state.goal.name.lowercase(),
            "read_in" to state.readIn.name.lowercase(), "verses" to count, "pages" to read.size,
            "minutes" to ((System.currentTimeMillis() - gateOpenedAt) / 60_000).coerceIn(0, 120),
            "finished_surah" to finished.isNotEmpty(),
        )
        val chip = when {
            finished.isNotEmpty() -> tr("done.finished", finished.last())
            last.wirdId == Khatm.SEGMENT_ID || last.wirdId == Mushaf.READ_HERE_ID -> last.verses.last().id.let { id ->
                val page = Mushaf.page(last.surah.id, id)
                tr("mushaf.page_juz", page, Mushaf.juz(page))
            }
            last.wirdId != null -> {
                val item = state.wird.firstOrNull { it.id == last.wirdId }
                val upTo = item?.let { Wird.upTo(state, it) } ?: last.verses.last().id
                tr("done.progress", last.surah.title, upTo, last.surah.totalVerses)
            }
            state.goal == ReadingGoal.FAMILIAR -> tr("done.time_through", last.surah.title, Stats.ordinal(state.timesThroughSurah + 1))
            else -> tr("done.progress", last.surah.title, last.verses.last().id, last.surah.totalVerses)
        }
        val keep = last.verses.lastOrNull { it.translation != null } ?: last.verses.lastOrNull()
        finish(
            DoneInfo(
                headline = trp("done.verses_read", count),
                chip = chip,
                cardLabel = tr("done.take_with_you"),
                cardText = keep?.translation?.let { "“$it”" } ?: keep?.text.orEmpty(),
                cardTextIsArabic = keep?.translation == null,
                cardRef = keep?.let { "${last.surah.title} ${last.surah.id}:${it.id}" }.orEmpty(),
            ),
        )
    }

    private fun mainSegment(chunkIndex: Int): Segment? {
        val main = surah ?: return null
        // Enough verses to fill the session length.
        val verses = main.versesIn(main.page(chunkIndex, state))
        return Segment(main, null, verses).takeIf { verses.isNotEmpty() }
    }

    /**
     * The next pages of the khatm: from where the plan is, whole Mushaf pages until the session length is
     * filled, within one surah (the next surah is the next page of reading).
     */
    private fun khatmSegment(after: Int? = null): Segment? {
        val plan = state.khatm?.takeUnless { Khatm.isComplete(it) } ?: return null
        return mushafSegment(maxOf(plan.next, (after ?: -1) + 1), Khatm.SEGMENT_ID)
    }

    /** Whole Mushaf pages from ayah [start] (its place in the Quran) until the session length is filled, within one surah. */
    private fun mushafSegment(start: Int, id: Long): Segment? {
        if (start !in 0 until Mushaf.AYAH_COUNT) return null
        val from = Mushaf.ref(start)
        val surah = quran.surah(from.surah) ?: return null
        val scale = if (state.goal == ReadingGoal.MEANING) 1.6 else 1.0
        val rest = surah.verses.filter { it.id >= from.ayah }
        val verses = mutableListOf<Verse>()
        var seconds = 0.0
        for (verse in rest) {
            // Stop at the end of a page once there's enough to read.
            if (seconds >= state.readingSessionLength.seconds && verses.isNotEmpty() &&
                Mushaf.page(surah.id, verse.id) != Mushaf.page(surah.id, verses.last().id)) break
            verses += verse
            seconds += verse.durationSeconds * scale
        }
        return Segment(surah, id, verses).takeIf { verses.isNotEmpty() }
    }

    fun startKhatm(startPage: Int, days: Int) {
        update { it.copy(khatm = Khatm.start(startPage, days)) }
        Analytics.track(Events.KHATM_STARTED, "days" to days, "start_juz" to Mushaf.juz(startPage))
    }

    fun rescheduleKhatm(days: Int) = update { s -> s.copy(khatm = s.khatm?.let { Khatm.reschedule(it, days) }) }

    fun stopKhatm() {
        state.khatm?.let { Analytics.track(Events.KHATM_STOPPED, "pages_done" to with(Khatm) { it.pagesDone }) }
        update { it.copy(khatm = null) }
    }

    /** Next page of a wird surah, after ayah [after] (or after today's progress when null). */
    private fun wirdSegment(id: Long, after: Int?): Segment? {
        val item = state.wird.firstOrNull { it.id == id } ?: return null
        val wirdSurah = quran.surah(item.surahId) ?: return null
        val from = maxOf(after ?: 0, Wird.upTo(state, item))
        val verses = Wird.nextVerses(wirdSurah, from, state)
        return Segment(wirdSurah, id, verses).takeIf { verses.isNotEmpty() }
    }

    // MARK: Wird

    fun addWird(surahId: Int, weekdays: Set<Int>, everyDays: Int, remindAt: Int? = null) {
        if (!Wird.canAdd(state)) return
        val item = WirdItem(System.currentTimeMillis(), surahId, weekdays, everyDays, Stats.today(), remindAt)
        update { it.copy(wird = it.wird + item) }
        Analytics.track(Events.WIRD_ADDED, "every_days" to everyDays, "weekdays" to weekdays.size, "timed" to (remindAt != null), "count" to state.wird.size)
    }

    fun updateWird(item: WirdItem) = update { s -> s.copy(wird = s.wird.map { if (it.id == item.id) item else it }) }

    fun removeWird(id: Long) = update { s -> s.copy(wird = s.wird.filterNot { it.id == id }, wirdProgress = s.wirdProgress - id) }

    fun moveWird(id: Long, by: Int) = update { s ->
        val list = s.wird.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = (i + by).coerceIn(0, list.lastIndex)
        if (i >= 0 && i != j) list.add(j, list.removeAt(i))
        s.copy(wird = list)
    }

    /** Muraja'ah: the person recalled (or asked to see again) one verse. */
    /** Records one muraja'ah verse (several can be reviewed in one sitting). */
    fun recordReview(verse: Verse, recalled: Boolean) {
        update { Stats.recordReview(it, verse.id, recalled) }
    }

    /** Ends a muraja'ah sitting: [reviewed] holds (ayah, recalled), already recorded. */
    fun finishReviews(reviewed: List<Pair<Int, Boolean>>) {
        val surah = surah ?: return
        val (lastId, lastRecalled) = reviewed.lastOrNull() ?: return dismissGate()
        val now = System.currentTimeMillis()
        val upcoming = state.reviewItems.entries
            .filter { it.value.dueAt > now }
            .sortedBy { it.value.dueAt }
            .take(2)
            .joinToString("\n") { tr("done.ayah_due", it.key, Stats.relativeDue(it.value.dueAt)) }
        finish(
            DoneInfo(
                headline = when {
                    reviewed.size > 1 -> trp("done.ayahs_reviewed", reviewed.size)
                    lastRecalled -> tr("done.ayah_reviewed", lastId)
                    else -> tr("done.bring_back", lastId)
                },
                chip = tr("done.strong", Stats.strongVerseCount(surah, state), surah.totalVerses),
                cardLabel = tr("done.coming_up"),
                cardText = upcoming.ifEmpty { tr("done.ayah_soon", lastId) },
                cardTextIsArabic = false,
                cardRef = tr("done.spaced"),
            ),
        )
    }

    private fun finish(info: DoneInfo) {
        if (Features.APP_PAUSING) appGuard.beginUnlock(targetApp, state.lockDelay.millis)
        // Just read: the next reminder comes a full interval from now, and the current one is gone.
        val app = getApplication<Application>()
        Reminders.clear(app)
        rescheduleReminders()
        done = info
    }

    /** Done screen button: open the app that was paused (if any) and go back to Today. */
    fun closeDone() {
        val target = targetApp
        done = null
        gatePackage = null
        if (target != null) {
            val app = getApplication<Application>()
            app.packageManager.getLaunchIntentForPackage(target)?.let {
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                app.startActivity(it)
            }
        }
    }

    fun resetProgress() {
        state = stateStore.resetProgress(state)
        writePauseText()
    }

    fun accessibilityEnabled(): Boolean {
        val context = getApplication<Application>()
        val globallyEnabled = Settings.Secure.getInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1
        if (!globallyEnabled) return false
        val expected = ComponentName(context, AppBlockAccessibilityService::class.java).flattenToString()
        return Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.split(':')
            ?.any { it.equals(expected, ignoreCase = true) } == true
    }

    fun currentVerses(): List<Verse> {
        val surah = surah ?: return emptyList()
        val chunk = surah.chunks.getOrNull(state.currentChunkIndex) ?: surah.chunks.firstOrNull() ?: return emptyList()
        return chunk.ayahIds.mapNotNull { id -> surah.verses.firstOrNull { it.id == id } }
    }

    private fun writePauseText() {
        Wird.current(state, quran)?.let { item ->
            val wirdSurah = quran.surah(item.surahId) ?: return@let
            val verses = Wird.nextVerses(wirdSurah, Wird.upTo(state, item))
            stateStore.savePauseText(ReadingGoal.FAMILIAR, tr("pause.wird", trp("count.verses", verses.size), wirdSurah.title))
            return
        }
        val surah = surah ?: return
        val detail = when (state.goal) {
            ReadingGoal.REVIEW -> Stats.nextReviewVerse(surah, state)
                ?.let { tr("pause.review_ayah", surah.title, it.id) }
                ?: tr("pause.review", surah.title)
            else -> {
                val verses = currentVerses()
                val count = trp("count.verses", verses.size)
                // About 0.65 seconds a word.
                val seconds = (verses.sumOf { it.wordCount } * 0.65 / 5.0).let { Math.round(it).toInt() * 5 }.coerceAtLeast(5)
                tr(if (state.goal == ReadingGoal.MEANING) "pause.read_meaning" else "pause.read", count, surah.title, seconds)
            }
        }
        stateStore.savePauseText(state.goal, detail)
    }

    companion object { const val MANUAL_GATE = "__manual__" }
}
