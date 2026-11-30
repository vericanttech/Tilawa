package com.tilawa.app.widget

import com.tilawa.app.i18n.trp
import com.tilawa.app.i18n.tr
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.tilawa.app.MainActivity
import com.tilawa.app.R
import com.tilawa.app.data.AppState
import com.tilawa.app.data.QuranRepository
import com.tilawa.app.data.ReadIn
import com.tilawa.app.data.ReadingGoal
import com.tilawa.app.data.StateStore
import kotlin.concurrent.thread

/**
 * "Continue reading" home screen widget: the next few verses of the main surah, shown the way the person
 * reads (Arabic, Latin letters or English). Tapping it opens the reading. Same content as the iOS widget.
 */
class ReadingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val result = goAsync()
        // Loading the Quran data takes a moment: off the main thread.
        thread {
            try {
                manager.updateAppWidget(ids, views(context))
            } finally {
                result.finish()
            }
        }
    }

    /** What the widget shows. */
    private data class Snapshot(
        val title: String,
        val text: String,
        val isArabic: Boolean,
        val footer: String,
        val footerIsAction: Boolean,
    )

    companion object {
        /** Redraws any widgets on the home screen (after reading, or when the surah or reading choice changes). */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ReadingWidget::class.java))
            if (ids.isEmpty()) return
            context.sendBroadcast(
                Intent(context, ReadingWidget::class.java)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
            )
        }

        private fun snapshot(state: AppState, quran: QuranRepository): Snapshot {
            val surah = quran.surah(state.selectedSurahId)
            if (!state.hasCompletedOnboarding || surah == null) {
                return Snapshot(tr("widget.continue"), tr("widget.choose"), false, tr("widget.open"), true)
            }
            if (state.goal == ReadingGoal.REVIEW) {
                return Snapshot(surah.title, tr("widget.review_moment"), false, tr("action.review_now"), true)
            }
            val chunk = surah.chunks.getOrNull(state.currentChunkIndex) ?: surah.chunks.firstOrNull()
            val verses = chunk?.ayahIds.orEmpty().mapNotNull { id -> surah.verses.firstOrNull { it.id == id } }.take(3)
            if (verses.isEmpty()) return Snapshot(surah.title, tr("widget.pick_up"), false, tr("widget.continue"), true)
            // The translation is shown as it is (QuranEnc asks it isn't changed); without it, the Arabic.
            val isArabic = state.readIn == ReadIn.ARABIC || (state.readIn == ReadIn.ENGLISH && verses.any { it.translation == null })
            val text = verses.joinToString("  ·  ") { verse ->
                when {
                    isArabic -> verse.text
                    state.readIn == ReadIn.TRANSLITERATION -> verse.transliteration
                    else -> verse.translation.orEmpty()
                }
            }
            val first = verses.first().id
            val last = verses.last().id
            val ref = if (first == last) tr("ref.ayah", "${surah.id}:$first") else tr("ref.ayahs", "${surah.id}:$first–$last")
            return Snapshot(surah.title, text, isArabic, ref, false)
        }

        private fun views(context: Context): RemoteViews {
            val snap = snapshot(StateStore(context).load(), QuranRepository(context))
            val open = PendingIntent.getActivity(
                context,
                7,
                Intent(context, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_WIDGET, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return RemoteViews(context.packageName, R.layout.widget_reading).apply {
                setTextViewText(R.id.widget_title, snap.title)
                setViewVisibility(R.id.widget_arabic, if (snap.isArabic) View.VISIBLE else View.GONE)
                setViewVisibility(R.id.widget_text, if (snap.isArabic) View.GONE else View.VISIBLE)
                setTextViewText(if (snap.isArabic) R.id.widget_arabic else R.id.widget_text, snap.text)
                setTextViewText(R.id.widget_footer, snap.footer)
                setTextColor(R.id.widget_footer, if (snap.footerIsAction) 0xFF1D6B62.toInt() else 0xFF56656A.toInt())
                setOnClickPendingIntent(R.id.widget_root, open)
            }
        }
    }
}
