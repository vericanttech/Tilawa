package com.tilawa.app.data

import com.tilawa.app.i18n.trp
import com.tilawa.app.i18n.tr

data class Verse(
    val id: Int,
    val text: String,
    val transliteration: String,
    val wordCount: Int,
    val durationSeconds: Int,
    /** English meaning. Null until the bundled data includes a licensed translation. */
    val translation: String? = null,
    /** Translator's footnotes for this verse, e.g. "[2] Allāh is a proper name…". */
    val footnotes: String? = null,
) {
    /** Arabic words, used by the fading muraja'ah view. */
    val words: List<String> get() = text.split(' ').filter { it.isNotBlank() }
    /** Transliteration words, for muraja'ah by people who don't read the Arabic script. */
    val transliterationWords: List<String> get() = transliteration.split(' ').filter { it.isNotBlank() }
}

data class Chunk(val ayahIds: List<Int>, val durationSeconds: Int)

data class Surah(
    val id: Int,
    val name: String,
    val transliteration: String,
    val nameArabic: String,
    val type: String,
    val totalVerses: Int,
    val verses: List<Verse>,
    val chunks: List<Chunk>,
) {
    /** The name to show: Arabic in the Arabic app, else the transliterated name ("An-Nisa"). */
    val title: String get() = if (com.tilawa.app.i18n.L10n.isRtl) nameArabic else name

    /** "Meccan" / "Medinan". */
    val typeLabel: String get() = tr(if (type.startsWith("Medin", ignoreCase = true)) "surah.medinan" else "surah.meccan")

    /**
     * One session's page: consecutive chunks from [start], adding chunks until they fill about [seconds]
     * of reading (reading with meaning takes longer). Always at least one chunk; stops at the surah's end.
     */
    fun pageChunks(start: Int, seconds: Int, withMeaning: Boolean): IntRange {
        if (chunks.isEmpty()) return IntRange.EMPTY
        val first = start.coerceIn(0, chunks.size - 1)
        val scale = if (withMeaning) 1.6 else 1.0
        var end = first
        var total = 0.0
        do {
            total += chunks[end].durationSeconds * scale
            end += 1
        } while (end < chunks.size && total < seconds)
        return first until end
    }

    /** The page for [state]'s session length, from chunk [start]. */
    fun page(start: Int, state: AppState): IntRange =
        pageChunks(start, state.readingSessionLength.seconds, state.goal == ReadingGoal.MEANING)

    fun versesIn(range: IntRange): List<Verse> =
        range.flatMap { chunks[it].ayahIds }.mapNotNull { id -> verses.firstOrNull { it.id == id } }

    /** Index of the chunk holding ayah [id], or -1. */
    fun chunkIndexOf(id: Int): Int = chunks.indexOfFirst { id in it.ayahIds }
}

enum class Language { ENGLISH, FRENCH, ARABIC }

/** Switches for parts of the app that are built but not offered right now. */
object Features {
    /**
     * Pausing other apps until you read (Accessibility on Android, Screen Time on iOS). Off for now: reminders
     * come first, and pausing returns later as an option. The service is also left out of the manifest.
     */
    const val APP_PAUSING = false
}
/** A time goal for each reading session. People can finish whenever they're ready. */
enum class ReadingSessionLength(val minutes: Int) {
    TWO(2), FIVE(5), TEN(10);

    val seconds: Int get() = minutes * 60
    val label: String get() = tr("session.minutes", minutes)

    companion object {
        fun of(minutes: Int): ReadingSessionLength = entries.firstOrNull { it.minutes == minutes } ?: TWO
    }
}
enum class LockDelay(val millis: Long?) {
    FIFTEEN_MINUTES(15 * 60_000L),
    THIRTY_MINUTES(30 * 60_000L),
    SIXTY_MINUTES(60 * 60_000L),
    TWO_HOURS(2 * 60 * 60_000L),
    NONE(null),
}

/** Why the person uses Tilawa. Shapes every pause. */
enum class ReadingGoal(private val key: String) {
    /** Read one surah again and again until it feels familiar. */
    FAMILIAR("familiar"),
    /** Muraja'ah: keep a memorized surah fresh with fading-verse recall. */
    REVIEW("review"),
    /** English first, Arabic underneath. */
    MEANING("meaning");

    val title: String get() = tr("goal.$key.title")
    val summary: String get() = tr("goal.$key.summary")
    val nowLabel: String get() = tr("goal.$key.now")
    val actionTitle: String get() = tr(if (this == REVIEW) "action.review_now" else "action.read_now")
}

/** Which text a person reads: it's shown large, the others smaller underneath. */
enum class ReadIn(private val key: String) {
    /** Reads the Arabic script. */
    ARABIC("arabic"),
    /** Can't read the script, sounds it out in Latin letters. */
    TRANSLITERATION("translit"),
    /** Reads for the meaning. */
    ENGLISH("english");

    val label: String get() = tr("readin.$key")
    val short: String get() = tr("readin.$key.short")
}

/** Muraja'ah progress for one verse. Stage 0 = full text, 1 = some words faded, 2 = first word only, 3 = from memory. */
data class ReviewItem(
    val stage: Int = 0,
    val dueAt: Long = 0L,
    val timesReviewed: Int = 0,
) {
    val isStrong: Boolean get() = stage >= 3 && timesReviewed >= 4
}

/**
 * One surah in the person's wird (الورد), with the days it's read on.
 * Either [weekdays] (1 = Monday … 7 = Sunday; all seven = every day) or every [everyDays] days from [startDay].
 */
data class WirdItem(
    val id: Long,
    val surahId: Int,
    val weekdays: Set<Int> = emptySet(),
    val everyDays: Int = 0,
    val startDay: Long = 0,
    /** Minutes after midnight for its own reminder on its days (e.g. 540 = 9:00); null = only the regular reminders. */
    val remindAt: Int? = null,
) {
    /** When it becomes available on [day] (epoch day), or null when it's available all day. */
    fun scheduledAt(day: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Long? {
        val minutes = remindAt?.takeIf { it in 0 until 24 * 60 } ?: return null
        return java.time.LocalDate.ofEpochDay(day).atTime(minutes / 60, minutes % 60).atZone(zone).toInstant().toEpochMilli()
    }

    /** Due today and, when it has a time, that time has come. */
    fun isAvailable(now: Long = System.currentTimeMillis()): Boolean {
        val day = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()
        if (!isDue(day)) return false
        val at = scheduledAt(day) ?: return true
        return at <= now
    }

    /** "Every Friday · 9:00 AM". */
    val fullLabel: String get() = remindAt?.let { tr("schedule.with_time", scheduleLabel, timeLabel(it)) } ?: scheduleLabel

    companion object {
        /** "9:00 AM". */
        fun timeLabel(minutes: Int): String =
            java.time.LocalTime.of(minutes / 60, minutes % 60)
                .format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT).withLocale(com.tilawa.app.i18n.L10n.locale))
    }

    fun isDue(day: Long): Boolean =
        if (everyDays > 0) day >= startDay && (day - startDay) % everyDays == 0L
        else java.time.LocalDate.ofEpochDay(day).dayOfWeek.value in weekdays

    /** "Every Friday", "Every day", "Mon and Thu", "Every 2 days". */
    val scheduleLabel: String get() {
        if (everyDays > 0) return trp("schedule.every_n_days", everyDays)
        if (weekdays.size == 7) return tr("schedule.every_day")
        val locale = com.tilawa.app.i18n.L10n.locale
        val days = weekdays.sorted().map { java.time.DayOfWeek.of(it) }
        return when (days.size) {
            0 -> tr("schedule.no_days")
            1 -> tr("schedule.every_weekday", days.first().getDisplayName(java.time.format.TextStyle.FULL, locale))
            else -> days.map { it.getDisplayName(java.time.format.TextStyle.SHORT, locale) }
                .let { it.dropLast(1).joinToString(", ") + tr("schedule.and") + it.last() }
        }
    }
}

/** Where the person was in a surah they switched away from, so coming back carries on from there. */
data class SurahPlace(
    val chunk: Int = 0,
    val timesThrough: Int = 0,
    val reviews: Map<Int, ReviewItem> = emptyMap(),
)

/** How far into a wird surah the person got on [day] (highest ayah read). */
data class WirdProgress(val day: Long, val upTo: Int)

data class AppState(
    val selectedSurahId: Int = 67,
    val currentChunkIndex: Int = 0,
    val totalAyahsRead: Int = 0,
    val todayAyahsRead: Int = 0,
    val lastReadEpochDay: Long? = null,
    val streakDays: Int = 0,
    val longestStreak: Int = 0,
    val isFirstLaunch: Boolean = true,
    val hasCompletedOnboarding: Boolean = false,
    val goal: ReadingGoal = ReadingGoal.FAMILIAR,
    /** The main, large text on the reading screen. */
    val readIn: ReadIn = ReadIn.ARABIC,
    val language: Language = Language.ENGLISH,
    val readingSessionLength: ReadingSessionLength = ReadingSessionLength.TWO,
    /** Secondary lines under the main text (the one matching [readIn] is always shown). */
    val showArabic: Boolean = true,
    val showTransliteration: Boolean = true,
    val showMeaning: Boolean = true,
    val lockDelay: LockDelay = LockDelay.FIFTEEN_MINUTES,
    val timesThroughSurah: Int = 0,
    /** The place in each other surah read as the main surah before (the current one is above). */
    val surahPlaces: Map<Int, SurahPlace> = emptyMap(),
    val surahsCompleted: Int = 0,
    val reviewItems: Map<Int, ReviewItem> = emptyMap(),
    val totalReviews: Int = 0,
    /** The person's wird, in the order it's read on a day with several. */
    val wird: List<WirdItem> = emptyList(),
    /** Today's progress per wird item id; older days are ignored. */
    val wirdProgress: Map<Long, WirdProgress> = emptyMap(),
    val wirdsCompleted: Int = 0,
    /** The khatm plan, if one is set (see Khatm). */
    val khatm: KhatmPlan? = null,
    val khatmsCompleted: Int = 0,
    /** Tilawa Plus. Until billing is built, only switchable in debug builds. */
    val isPro: Boolean = false,
    /** Reading reminders: every [remindEveryHours] hours between [remindFrom] and [remindUntil] (hours, 24 = midnight). */
    val remindersOn: Boolean = true,
    val remindEveryHours: Int = 2,
    val remindFrom: Int = 8,
    val remindUntil: Int = 22,
    /** Ayahs read per day (epoch day → count), last ~90 days. */
    val dailyAyahs: Map<Long, Int> = emptyMap(),
    /** Every ayah read, one bit each in Quran order (see Mushaf.markRead): lights the Mushaf on Progress. */
    val readAyahs: ByteArray = ByteArray(0),
    /** Pages finished on [pagesLitDay] (epoch day), for "pages lit today". */
    val pagesLitToday: List<Int> = emptyList(),
    val pagesLitDay: Long? = null,
    /** Whether [readAyahs] was filled in from progress saved before it existed. */
    val readAyahsSeeded: Boolean = false,
)

data class GuardedApp(val packageName: String, val label: String)

/** What the done screen shows after a pause. */
data class DoneInfo(
    val headline: String,
    val chip: String,
    val cardLabel: String,
    val cardText: String,
    val cardTextIsArabic: Boolean,
    val cardRef: String,
)
