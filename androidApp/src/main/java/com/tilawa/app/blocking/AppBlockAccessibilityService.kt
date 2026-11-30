package com.tilawa.app.blocking

import com.tilawa.app.i18n.trp
import com.tilawa.app.i18n.tr
import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.tilawa.app.MainActivity
import com.tilawa.app.data.StateStore

class AppBlockAccessibilityService : AccessibilityService() {
    private val guard by lazy { AppGuardRepository(this) }
    private var lastIntercepted: String? = null
    private var lastInterceptedAt = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString() ?: return
        Log.d(TAG, "Foreground package changed to $packageName")
        if (packageName == this.packageName) return
        if (packageName !in guard.guardedPackages()) return
        if (guard.isTemporarilyAllowed(packageName)) {
            Log.d(TAG, "$packageName is inside its unlock window")
            return
        }

        val now = System.currentTimeMillis()
        if (lastIntercepted == packageName && now - lastInterceptedAt < 2_000) return
        lastIntercepted = packageName
        lastInterceptedAt = now

        Log.i(TAG, "Guarding $packageName and posting reading notification")
        sendHomeAndNotify(packageName)
    }

    /**
     * Android skins such as MIUI do not reliably allow an accessibility service
     * to open an Activity from the background. We therefore background the
     * guarded task and let the user open the reading gate from a notification.
     */
    private fun sendHomeAndNotify(packageName: String) {
        performGlobalAction(GLOBAL_ACTION_HOME)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createNotificationChannel(manager)

        val appLabel = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(tr("app.your_app"))
        val gateIntent = Intent(this, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_GATE_PACKAGE, packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (!manager.areNotificationsEnabled()) {
            Log.w(TAG, "Notifications are disabled; falling back to opening the gate directly")
            runCatching { startActivity(gateIntent) }
                .onFailure { Log.e(TAG, "Could not open reading gate fallback", it) }
            return
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            packageName.hashCode(),
            gateIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val prefs = getSharedPreferences(StateStore.PREFS, Context.MODE_PRIVATE)
        val isReview = prefs.getString(StateStore.KEY_PAUSE_GOAL, null) == "REVIEW"
        val detail = prefs.getString(StateStore.KEY_PAUSE_DETAIL, null)
            ?: tr("guard.default_detail")
        val title = tr("guard.paused", appLabel)
        val message = tr("guard.message", detail, appLabel)
        val actionLabel = tr(if (isReview) "action.review_now" else "action.read_now")
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(com.tilawa.app.R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(
                Notification.BigTextStyle()
                    .setBigContentTitle(title)
                    .bigText(message)
                    .setSummaryText("Tilawa"),
            )
            .setContentIntent(contentIntent)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setColor(0xFF1D6B62.toInt())
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, com.tilawa.app.R.drawable.ic_notification),
                    actionLabel,
                    contentIntent,
                ).build(),
            )
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun createNotificationChannel(manager: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    tr("guard.channel"),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = tr("guard.channel_desc")
                },
            )
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "Accessibility service connected")
    }

    override fun onInterrupt() = Unit

    companion object {
        private const val TAG = "TilawaGuard"
        private const val CHANNEL_ID = "tilawa_reading_gate"
        private const val NOTIFICATION_ID = 4107
    }
}
