package com.tilawa.app.data

import com.tilawa.app.i18n.trp
import com.tilawa.app.i18n.tr

/** Wird (الورد) rules: what's due today, how far the person got, and recording reading. */
object Wird {
    /** Free users keep one wird; more is Tilawa Plus. */
    const val FREE_LIMIT = 1

    /** One-tap suggestions for the common ones. */
    /** [remindAt]: suggested reminder time, minutes after midnight. */
    data class Preset(val surahId: Int, val weekdays: Set<Int> = emptySet(), val everyDays: Int = 0, private val noteKey: String, val remindAt: Int = 9 * 60) {
        val note: String get() = tr(noteKey)
    }

    val presets = listOf(
        Preset(18, weekdays = setOf(5), noteKey = "preset.kahf", remindAt = 9 * 60),
        Preset(67, everyDays = 1, noteKey = "preset.mulk", remindAt = 21 * 60),
        Preset(36, everyDays = 2, noteKey = "preset.yasin", remindAt = 7 * 60),
        Preset(56, everyDays = 1, noteKey = "preset.waqiah", remindAt = 21 * 60),
        Preset(32, everyDays = 1, noteKey = "preset.sajdah", remindAt = 21 * 60),
    )

    // Tilawa Plus is off for now: every wird is free and as many as you like. To bring it back, restore
    // these two and the commented-out pieces in WirdScreens.kt (the test-build switch).
    // fun canAdd(state: AppState): Boolean = state.isPro || state.wird.size < FREE_LIMIT
    // fun activeItems(state: AppState): List<WirdItem> =
    //     if (state.isPro) state.wird else state.wird.take(FREE_LIMIT)
    @Suppress("UNUSED_PARAMETER")
    fun canAdd(state: AppState): Boolean = true

    /** Items that count: all of them (with Tilawa Plus back, only the first [FREE_LIMIT] without it). */
    fun activeItems(state: AppState): List<WirdItem> = state.wird

    /** Due today and, for a wird with a time, from that time on. */
    fun available(state: AppState, now: Long = System.currentTimeMillis()): List<WirdItem> =
        activeItems(state).filter { it.isAvailable(now) }

    /** Highest ayah read today for [item]; 0 if not started. */
    fun upTo(state: AppState, item: WirdItem, day: Long = Stats.today()): Int =
        state.wirdProgress[item.id]?.takeIf { it.day == day }?.upTo ?: 0

    fun isFinished(state: AppState, item: WirdItem, surah: Surah, day: Long = Stats.today()): Boolean =
        upTo(state, item, day) >= surah.totalVerses

    /** The wird pauses read right now: the first one due today that isn't finished, in list order. */
    fun current(state: AppState, quran: QuranRepository, day: Long = Stats.today()): WirdItem? =
        available(state).firstOrNull { item -> quran.surah(item.surahId)?.let { !isFinished(state, item, it, day) } == true }

    /** The next small piece of [surah] after ayah [upTo], using the same chunks as normal pauses. */
    fun nextVerses(surah: Surah, upTo: Int, state: AppState? = null): List<Verse> {
        // From the chunk holding the next unread ayah, starting at that ayah, so nothing is skipped;
        // with [state], filled out to that person's session length.
        val start = surah.chunks.indexOfFirst { (it.ayahIds.lastOrNull() ?: 0) > upTo }
        if (start < 0) return emptyList()
        val range = state?.let { surah.page(start, it) } ?: start..start
        return surah.versesIn(range).filter { it.id > upTo }
    }

    /** The person read [verses] of [item]'s surah. Returns the new state and whether that finished today's wird for it. */
    fun record(state: AppState, item: WirdItem, surah: Surah, verses: List<Verse>, day: Long = Stats.today()): Pair<AppState, Boolean> {
        val before = upTo(state, item, day)
        val after = maxOf(before, verses.maxOfOrNull { it.id } ?: before)
        val finished = before < surah.totalVerses && after >= surah.totalVerses
        val progress = (state.wirdProgress.filterValues { it.day == day } + (item.id to WirdProgress(day, after)))
        val updated = Stats.recordVerses(state, verses.size).copy(
            wirdProgress = progress,
            wirdsCompleted = state.wirdsCompleted + if (finished) 1 else 0,
        )
        return updated to finished
    }

    /** Next day [item] is due after today, for "Next: Friday". */
    fun nextDueDay(item: WirdItem, from: Long = Stats.today()): Long? =
        (1L..60L).map { from + it }.firstOrNull { item.isDue(it) }
}
