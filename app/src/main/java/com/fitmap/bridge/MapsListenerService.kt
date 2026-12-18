package com.fitmap.bridge

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat

class MapsListenerService : NotificationListenerService() {

    private var lastAction: String = ""
    private var lastTitle: String = ""
    private var lastBody: String = ""

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName != MAPS_PACKAGE) return

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ENABLED, true)) return

        val extras = sbn.notification.extras
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val rawText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()

        if (rawTitle.isBlank() && rawText.isBlank()) return

        val singleLine = prefs.getBoolean(KEY_SINGLE_LINE, false)
        val parsed = MapParser.parse(rawTitle, rawText, singleLine)

        if (parsed.title == lastTitle && parsed.body == lastBody) return

        val shouldAlert = parsed.action != lastAction
        lastAction = parsed.action
        lastTitle = parsed.title
        lastBody = parsed.body

        postBridgeNotification(this, parsed.title, parsed.body, onlyAlertOnce = !shouldAlert)
    }

    companion object {
        const val MAPS_PACKAGE = "com.google.android.apps.maps"
        const val PREFS_NAME = "fitmap_prefs"
        const val KEY_ENABLED = "enabled"
        const val KEY_SINGLE_LINE = "single_line"
        const val CHANNEL_ID = "fitmap_nav_channel"
        const val NOTIFICATION_ID = 1001

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Chỉ dẫn FitMap Bridge",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Đẩy sơ đồ hướng rẽ sang Huawei Watch Fit SE"
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }

        fun postBridgeNotification(
            context: Context,
            title: String,
            body: String,
            onlyAlertOnce: Boolean = false
        ) {
            ensureChannel(context)
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
                .setOnlyAlertOnce(onlyAlertOnce)
                .setAutoCancel(false)
                .build()

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(NOTIFICATION_ID, notification)
        }

        fun sendTestNotification(context: Context, singleLine: Boolean) {
            val sample = MapParser.parse(
                rawTitle = "150 m",
                rawText = "Rẽ phải vào Phố Huế",
                singleLineMode = singleLine
            )
            postBridgeNotification(context, sample.title, sample.body, onlyAlertOnce = false)
        }
    }
}
