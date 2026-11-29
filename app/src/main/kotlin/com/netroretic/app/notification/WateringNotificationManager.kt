package com.netroretic.app.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.netroretic.app.MainActivity
import com.netroretic.app.R

object WateringNotificationManager {

    private const val CHANNEL_ACTIVE_ID = "netro_watering_active"
    private const val CHANNEL_ALERTS_ID = "netro_watering_alerts"
    private const val NOTIFICATION_ACTIVE_ID = 4101
    private const val NOTIFICATION_COMPLETE_ID = 4102

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val activeChannel = NotificationChannel(
                CHANNEL_ACTIVE_ID,
                "Active Watering",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows the currently running reticulation zone with a quick Stop button"
            }
            val alertsChannel = NotificationChannel(
                CHANNEL_ALERTS_ID,
                "Watering Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifies when watering finishes or stops"
            }
            manager.createNotificationChannel(activeChannel)
            manager.createNotificationChannel(alertsChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showWateringActive(
        context: Context,
        zoneName: String,
        endTimeLabel: String?,
        source: String?
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(context, WateringActionReceiver::class.java).apply {
            action = WateringActionReceiver.ACTION_STOP_WATERING
        }
        val stopPending = PendingIntent.getBroadcast(
            context,
            101,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = buildString {
            append(zoneName)
            if (!endTimeLabel.isNullOrBlank()) append(" · ends $endTimeLabel")
            if (!source.isNullOrBlank()) append(" ($source)")
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ACTIVE_ID)
            .setSmallIcon(R.drawable.ic_stat_water_drop)
            .setContentTitle("Watering Active")
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(
                R.drawable.ic_stat_water_drop,
                "Stop Watering",
                stopPending
            )
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ACTIVE_ID, notification)
        }
    }

    fun showWateringFinished(context: Context, zoneName: String) {
        cancelActive(context)
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            102,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS_ID)
            .setSmallIcon(R.drawable.ic_stat_water_drop)
            .setContentTitle("Watering Complete")
            .setContentText("Finished watering $zoneName.")
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_COMPLETE_ID, notification)
        }
    }

    fun cancelActive(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ACTIVE_ID)
        }
    }
}
