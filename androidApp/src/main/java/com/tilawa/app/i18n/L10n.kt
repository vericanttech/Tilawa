package com.tilawa.app.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tilawa.app.data.Language
import java.util.Locale

/**
 * The app's own wording in English, French and Arabic (the language chosen in Settings, not the phone's).
 * Texts live in [En], [Fr] and [Ar], under the same keys as the iOS app's Localizable.strings; a key missing
 * in French or Arabic falls back to English.
 *
 * The Quran translation shown with the verses is separate: it is used exactly as published.
 */
object L10n {
    /** Read by [tr], so screens redraw when it changes. Set from the saved state (see StateStore). */
    var language by mutableStateOf(Language.ENGLISH)

    val locale: Locale get() = locale(language)

    val isRtl: Boolean get() = language == Language.ARABIC

    fun locale(language: Language): Locale = when (language) {
        Language.ENGLISH -> Locale.ENGLISH
        Language.FRENCH -> Locale.FRENCH
        Language.ARABIC -> Locale("ar")
    }

    private fun table(language: Language): Map<String, String> = when (language) {
        Language.ENGLISH -> En
        Language.FRENCH -> Fr
        Language.ARABIC -> Ar
    }

    fun text(key: String, language: Language = this.language): String =
        table(language)[key] ?: En[key] ?: key

    /** CLDR plural category for [n]: English one/other, French one (0 and 1)/other, Arabic all six. */
    fun category(n: Int, language: Language = this.language): String = when (language) {
        Language.ENGLISH -> if (n == 1) "one" else "other"
        Language.FRENCH -> if (n == 0 || n == 1) "one" else "other"
        Language.ARABIC -> when {
            n == 0 -> "zero"
            n == 1 -> "one"
            n == 2 -> "two"
            n % 100 in 3..10 -> "few"
            n % 100 in 11..99 -> "many"
            else -> "other"
        }
    }

    /** "1st", "1re", "1". */
    fun ordinal(n: Int): String = when (language) {
        Language.ENGLISH -> n.toString() + when {
            n % 100 in 11..13 -> "th"
            n % 10 == 1 -> "st"
            n % 10 == 2 -> "nd"
            n % 10 == 3 -> "rd"
            else -> "th"
        }
        Language.FRENCH -> if (n == 1) "1re" else "${n}e"
        Language.ARABIC -> n.toString()
    }
}

/** The text for [key], with [args] filled in (%1$s, %1$d …). Digits stay Western in every language. */
fun tr(key: String, vararg args: Any?): String {
    val text = L10n.text(key)
    return if (args.isEmpty()) text else String.format(Locale.ROOT, text, *args)
}

/** The plural form of [key] for [n] ("key.one", "key.other", …); [n] is %1$d, then [args]. */
fun trp(key: String, n: Int, vararg args: Any?): String {
    val table = L10n.text("$key.${L10n.category(n)}").takeIf { it != "$key.${L10n.category(n)}" }
        ?: L10n.text("$key.other")
    return String.format(Locale.ROOT, table, n, *args)
}
