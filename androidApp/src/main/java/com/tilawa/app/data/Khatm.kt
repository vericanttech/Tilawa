package com.tilawa.app.data

import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import kotlin.math.ceil

/**
 * A plan to read the whole Quran by [endDay], page after page in Mushaf order from [startPage].
 * Places are ayahs counted through the whole Quran from 0 (see [Mushaf.index]).
 */
data class KhatmPlan(
    val startPage: Int,
    val startDay: Long,
    val endDay: Long,
    /** The next ayah to read; [Mushaf.AYAH_COUNT] once the plan is finished. */
    val next: Int,
    /** Where [next] stood when [day] began, to tell how much was read that day. */
    val dayStartNext: Int,
    val day: Long,
)

object Khatm {
    /** Marks a khatm page in [com.tilawa.app.Segment.wirdId] (wird ids are never negative). */
    const val SEGMENT_ID = -1L

    fun start(startPage: Int, days: Int, today: Long = Stats.today()): KhatmPlan {
        val next = Mushaf.indices(startPage.coerceIn(1, Mushaf.PAGE_COUNT)).first
        return KhatmPlan(startPage, today, today + days.coerceAtLeast(1) - 1, next, next, today)
    }

    /** A new date for the same plan: progress and today's count stay. */
    fun reschedule(plan: KhatmPlan, days: Int, today: Long = Stats.today()): KhatmPlan =
        plan.copy(endDay = today + days.coerceAtLeast(1) - 1)

    fun isComplete(plan: KhatmPlan): Boolean = plan.next >= Mushaf.AYAH_COUNT

    /** Pages of the Mushaf wholly before place [next]. */
    private fun pagesBefore(next: Int): Int =
        if (next >= Mushaf.AYAH_COUNT) Mushaf.PAGE_COUNT
        else Mushaf.ref(next).let { Mushaf.page(it.surah, it.ayah) } - 1

    val KhatmPlan.totalPages: Int get() = Mushaf.PAGE_COUNT - startPage + 1
    val KhatmPlan.pagesDone: Int get() = (pagesBefore(next) - (startPage - 1)).coerceIn(0, totalPages)
    val KhatmPlan.pagesLeft: Int get() = totalPages - pagesDone

    /** The page and juz the plan is on. */
    fun currentPage(plan: KhatmPlan): Int = if (isComplete(plan)) Mushaf.PAGE_COUNT else pagesBefore(plan.next) + 1

    data class Today(
        /** Pages to read today to finish on time, worked out from what was left this morning. */
        val target: Int,
        val read: Int,
        val left: Int,
        /** Days left including today; 0 or less once the date has passed. */
        val daysLeft: Int,
    ) {
        val overdue: Boolean get() = daysLeft <= 0
    }

    fun today(plan: KhatmPlan, today: Long = Stats.today()): Today {
        val morning = if (plan.day == today) plan.dayStartNext else plan.next
        val doneThisMorning = pagesBefore(morning)
        val read = pagesBefore(plan.next) - doneThisMorning
        val daysLeft = (plan.endDay - today + 1).toInt()
        if (daysLeft <= 0) return Today(0, read, 0, daysLeft)
        val target = ceil((Mushaf.PAGE_COUNT - doneThisMorning).toDouble() / daysLeft).toInt()
        return Today(target, read, (target - read).coerceAtLeast(0), daysLeft)
    }

    /** Pages a day for [pages] over [days] days. */
    fun perDay(pages: Int, days: Int): Int = ceil(pages.toDouble() / days.coerceAtLeast(1)).toInt()

    /** Moves the plan on past [ayahs] of [surah], if they carry on from where it is. */
    fun record(plan: KhatmPlan, surah: Int, ayahs: List<Int>, today: Long = Stats.today()): KhatmPlan {
        val dayed = if (plan.day == today) plan else plan.copy(day = today, dayStartNext = plan.next)
        if (ayahs.isEmpty()) return dayed
        val first = Mushaf.index(surah, ayahs.min())
        val last = Mushaf.index(surah, ayahs.max())
        if (first > dayed.next || last < dayed.next) return dayed
        return dayed.copy(next = last + 1)
    }

    /** Days until the next Ramadan begins (counted to the day before), or null when it is too close or under way. */
    fun daysUntilRamadan(today: LocalDate = LocalDate.now()): Int? = runCatching {
        val hijri = HijrahDate.from(today)
        val year = hijri.get(ChronoField.YEAR_OF_ERA)
        val month = hijri.get(ChronoField.MONTH_OF_YEAR)
        if (month == 9) return null
        val ramadan = HijrahDate.of(if (month < 9) year else year + 1, 9, 1)
        val days = (LocalDate.from(ramadan).toEpochDay() - today.toEpochDay()).toInt()
        days.takeIf { it >= 7 }
    }.getOrNull()
}
