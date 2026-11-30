package com.tilawa.app.data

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
    val label: String get() = "$minutes min"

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
enum class ReadingGoal(
    val title: String,
    val summary: String,
    val nowLabel: String,
    val actionTitle: String,
) {
    /** Read one surah again and again until it feels familiar. */
    FAMILIAR(
        "Get familiar",
        "Read one surah again and again, until it feels like yours.",
        "Getting familiar",
        "Read now",
    ),
    /** Muraja'ah: keep a memorized surah fresh with fading-verse recall. */
    REVIEW(
        "Muraja’ah",
        "You’ve memorized it. Keep it fresh with verses that fade so you recall them.",
        "Muraja’ah",
        "Review now",
    ),
    /** English first, Arabic underneath. */
    MEANING(
        "Read with meaning",
        "English first, with the Arabic underneath. No Arabic reading needed.",
        "Reading with meaning",
        "Read now",
    ),
}

/** Which text a person reads: it's shown large, the others smaller underneath. */
enum class ReadIn(val label: String, val short: String) {
    /** Reads the Arabic script. */
    ARABIC("Arabic", "Arabic"),
    /** Can't read the script, sounds it out in Latin letters. */
    TRANSLITERATION("Transliteration", "Latin"),
    /** Reads for the meaning. */
    ENGLISH("English", "English"),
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
    val fullLabel: String get() = remindAt?.let { "$scheduleLabel · ${timeLabel(it)}" } ?: scheduleLabel

    companion object {
        /** "9:00 AM". */
        fun timeLabel(minutes: Int): String =
            java.time.LocalTime.of(minutes / 60, minutes % 60)
                .format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT))
    }

    fun isDue(day: Long): Boolean =
        if (everyDays > 0) day >= startDay && (day - startDay) % everyDays == 0L
        else java.time.LocalDate.ofEpochDay(day).dayOfWeek.value in weekdays

    /** "Every Friday", "Every day", "Mon and Thu", "Every 2 days". */
    val scheduleLabel: String get() {
        if (everyDays > 0) return if (everyDays == 1) "Every day" else "Every $everyDays days"
        if (weekdays.size == 7) return "Every day"
        val names = weekdays.sorted().map {
            java.time.DayOfWeek.of(it).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
        }
        return when (names.size) {
            0 -> "No days chosen"
            1 -> "Every ${names.first()}"
            else -> names.map { it.take(3) }.let { it.dropLast(1).joinToString(", ") + " and " + it.last() }
        }
    }
}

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
    val surahsCompleted: Int = 0,
    val reviewItems: Map<Int, ReviewItem> = emptyMap(),
    val totalReviews: Int = 0,
    /** The person's wird, in the order it's read on a day with several. */
    val wird: List<WirdItem> = emptyList(),
    /** Today's progress per wird item id; older days are ignored. */
    val wirdProgress: Map<Long, WirdProgress> = emptyMap(),
    val wirdsCompleted: Int = 0,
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
