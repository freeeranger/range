package dev.freeranger.range.ui.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dev.freeranger.range.ui.R

/** The update notifications: one when an update is ready (on Ask first), one when Android needs a tap to install. */
internal object UpdateNotifications {
    private const val CHANNEL = "range_updates"
    private const val ID = 0x5a6e

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL, context.getString(R.string.range_updates_notification_channel), NotificationManager.IMPORTANCE_DEFAULT)
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** An update was found; tapping it downloads and installs it. */
    fun ready(context: Context, version: String, changes: List<String>) {
        val text = changes.joinToString("\n") { "• $it" }
        notify(
            context,
            title = context.getString(R.string.range_updates_notification_ready, appName(context), version),
            text = text.ifEmpty { null },
            tap = UpdateActivity.intent(context),
        )
    }

    /** The installer needs the user to confirm, and the app isn't showing to ask. */
    fun confirm(context: Context, confirm: Intent) {
        notify(
            context,
            title = context.getString(R.string.range_updates_notification_confirm, appName(context)),
            text = null,
            tap = UpdateActivity.intent(context, confirm),
        )
    }

    fun cancel(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(ID)

    private fun notify(context: Context, title: String, text: String?, tap: Intent) {
        val open = PendingIntent.getActivity(context, ID, tap, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.range_ic_update)
            .setContentTitle(title)
            .apply { if (text != null) setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)) }
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        // Without the notification permission this does nothing; Settings still shows the update.
        runCatching { context.getSystemService(NotificationManager::class.java).notify(ID, notification) }
    }

    fun appName(context: Context): String = context.applicationInfo.loadLabel(context.packageManager).toString()
}
