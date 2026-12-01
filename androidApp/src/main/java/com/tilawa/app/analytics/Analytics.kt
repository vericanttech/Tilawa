package com.tilawa.app.analytics

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Bundle
import android.util.Log
import com.google.firebase.analytics.FirebaseAnalytics
import com.tilawa.app.i18n.L10n
import java.time.LocalDate
import java.util.UUID

/**
 * Anonymous usage counts, to learn how Tilawa is used: sessions finished, days read, plans started.
 *
 * What is sent: the event name, a few plain numbers or choices (minutes, verse count, goal, language), the app
 * version and platform, and a random install ID that is not tied to anything else.
 * What is never sent: names, emails, contacts, location, or which surahs and verses someone reads.
 *
 * The person can turn it off in Settings ("Share anonymous usage"); then nothing is sent at all.
 * Events go to [sink]: Google Firebase Analytics (project "tilawa-reading"), and also the debug log on test builds.
 * The switch also turns off what Firebase collects by itself (first open, app updates, time in the app).
 */
object Analytics {
    data class Event(
        val name: String,
        val props: Map<String, String>,
        val installId: String,
        val timeMillis: Long,
    )

    fun interface Sink {
        fun send(event: Event)
    }

    /** Sends to Firebase; on test builds also shows each event in Logcat (tag "TilawaAnalytics"). */
    private class FirebaseSink(private val firebase: FirebaseAnalytics, private val debug: Boolean) : Sink {
        override fun send(event: Event) {
            if (debug) Log.d("TilawaAnalytics", "${event.name} ${event.props}")
            val params = Bundle()
            for ((key, value) in event.props) {
                // Firebase adds platform, versions and language itself.
                if (key in setOf("platform", "app_version", "os_version", "language")) continue
                value.toLongOrNull()?.let { params.putLong(key, it) } ?: params.putString(key, value.take(100))
            }
            params.putString("app_language", event.props["language"])
            firebase.logEvent(event.name, params)
        }
    }

    private var firebase: FirebaseAnalytics? = null

    private const val PREFS = "tilawa_analytics"
    private const val KEY_ENABLED = "share_usage"
    private const val KEY_ID = "install_id"
    private const val KEY_LAST_OPEN = "last_open_day"

    private var prefs: SharedPreferences? = null
    private var sink: Sink = Sink { }
    private var base: Map<String, String> = emptyMap()

    fun init(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val debug = (app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        firebase = FirebaseAnalytics.getInstance(app).also { it.setAnalyticsCollectionEnabled(enabled) }
        sink = FirebaseSink(firebase!!, debug)
        val version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull().orEmpty()
        base = mapOf(
            "platform" to "android",
            "app_version" to version,
            "os_version" to Build.VERSION.RELEASE.orEmpty(),
            "build" to if (debug) "debug" else "release",
        )
    }

    /** "Share anonymous usage" in Settings. On by default; off sends nothing. */
    var enabled: Boolean
        get() = prefs?.getBoolean(KEY_ENABLED, true) ?: false
        set(value) {
            prefs?.edit()?.putBoolean(KEY_ENABLED, value)?.apply()
            firebase?.setAnalyticsCollectionEnabled(value)
        }

    private val installId: String
        get() {
            val p = prefs ?: return ""
            return p.getString(KEY_ID, null) ?: UUID.randomUUID().toString().also { p.edit().putString(KEY_ID, it).apply() }
        }

    fun track(name: String, vararg props: Pair<String, Any?>) {
        if (prefs == null || !enabled) return
        val all = base + ("language" to L10n.language.name.lowercase()) +
            props.mapNotNull { (k, v) -> v?.let { k to it.toString() } }
        runCatching { sink.send(Event(name, all, installId, System.currentTimeMillis())) }
    }

    /** Once a day, the first time the app comes to the front: how many days people come back. */
    fun trackDailyOpen() {
        val p = prefs ?: return
        val today = LocalDate.now().toEpochDay()
        if (p.getLong(KEY_LAST_OPEN, -1) == today) return
        p.edit().putLong(KEY_LAST_OPEN, today).apply()
        track(Events.DAILY_OPEN)
    }
}

/** Every event the app sends, in one place (the same names on iOS). */
object Events {
    // Firebase keeps "app_open" and "session_start" for itself, hence these names.
    const val DAILY_OPEN = "daily_open"
    const val ONBOARDING_DONE = "onboarding_done"
    const val SESSION_START = "reading_start"
    const val SESSION_DONE = "reading_done"
    const val GOAL_CHANGED = "goal_changed"
    const val WIRD_ADDED = "wird_added"
    const val KHATM_STARTED = "khatm_started"
    const val KHATM_DAY_DONE = "khatm_day_done"
    const val KHATM_FINISHED = "khatm_finished"
    const val KHATM_STOPPED = "khatm_stopped"
    const val REMINDERS_CHANGED = "reminders_changed"
    const val FEEDBACK_OPENED = "feedback_opened"
}
