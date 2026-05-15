package org.dhis2.mobile.realtime.domain

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import org.dhis2.mobile.realtime.model.EventSeverity
import org.dhis2.mobile.realtime.model.TriggeredAlert

class AndroidAlertNotifier(private val context: Context) {

    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        ensureChannel()
    }

    fun notify(alert: TriggeredAlert) {
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(alert.rule.name)
            .setContentText(alert.rule.description)
            .setPriority(alert.rule.severity.toPriority())
            .setAutoCancel(true)
        notificationManager.notify(alert.rule.id.hashCode(), builder.build())
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Realtime monitoring",
                NotificationManager.IMPORTANCE_HIGH,
            )
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun EventSeverity.toPriority(): Int = when (this) {
        EventSeverity.Info -> NotificationCompat.PRIORITY_LOW
        EventSeverity.Warning -> NotificationCompat.PRIORITY_DEFAULT
        EventSeverity.Error -> NotificationCompat.PRIORITY_HIGH
        EventSeverity.Critical -> NotificationCompat.PRIORITY_MAX
    }

    companion object {
        private const val CHANNEL_ID = "realtime_monitoring_alerts"
    }
}
