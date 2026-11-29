package com.netroretic.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.netroretic.app.MainActivity
import com.netroretic.app.R
import com.netroretic.app.data.model.ControllerSnapshot
import com.netroretic.app.data.prefs.NetroPreferences
import com.netroretic.app.data.prefs.UserSettings
import com.netroretic.app.data.repository.NetroRepository
import com.netroretic.app.notification.WateringNotificationManager
import com.netroretic.app.ui.util.NetroTimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NetroWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                refreshFromNetwork(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WIDGET_REFRESH -> {
                val pendingResult = goAsync()
                val appContext = context.applicationContext
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        refreshFromNetwork(appContext)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            ACTION_WIDGET_STOP -> {
                val pendingResult = goAsync()
                val appContext = context.applicationContext
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val prefs = NetroPreferences(appContext)
                        val settings = prefs.getCurrentSettings()
                        val repo = NetroRepository()
                        runCatching { repo.stopWatering(settings) }
                        WateringNotificationManager.cancelActive(appContext)
                        refreshFromNetwork(appContext)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    private suspend fun refreshFromNetwork(context: Context) {
        val prefs = NetroPreferences(context)
        val settings = prefs.getCurrentSettings()
        val repo = NetroRepository()
        runCatching { repo.fetchSnapshot(settings) }
            .onSuccess { snapshot ->
                updateAllWidgets(context, settings, snapshot)
            }
            .onFailure { err ->
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, NetroWidgetProvider::class.java))
                ids.forEach { id ->
                    val views = buildBaseViews(context)
                    views.setTextViewText(R.id.widget_title, settings.activeController.label)
                    views.setTextViewText(R.id.widget_status_badge, "OFFLINE")
                    views.setTextViewText(
                        R.id.widget_subtitle,
                        err.message ?: "Tap Refresh to reconnect"
                    )
                    mgr.updateAppWidget(id, views)
                }
            }
    }

    companion object {
        const val ACTION_WIDGET_REFRESH = "com.netroretic.app.WIDGET_REFRESH"
        const val ACTION_WIDGET_STOP = "com.netroretic.app.WIDGET_STOP"

        fun updateAllWidgets(
            context: Context,
            settings: UserSettings,
            snapshot: ControllerSnapshot
        ) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, NetroWidgetProvider::class.java))
            if (ids.isEmpty()) return

            val device = snapshot.device
            val executing = snapshot.schedules.firstOrNull { it.isExecuting }
            val nextRun = snapshot.schedules
                .filter { it.isUpcoming }
                .minWithOrNull(compareBy<com.netroretic.app.data.model.NetroSchedule> { it.localDate }.thenBy { it.localStartTime })

            val zoneNameFor: (Int) -> String = { ith ->
                val hw = device.zones.firstOrNull { it.ith == ith }?.name ?: "Zone $ith"
                settings.displayZoneName(ith, hw)
            }

            val subtitle = when {
                executing != null -> {
                    val end = NetroTimeUtils.formatShortTime(executing.localEndTime)
                    "Watering ${zoneNameFor(executing.zone)} · ends $end"
                }
                device.isStandby -> "Standby — schedules paused"
                nextRun != null -> {
                    val day = NetroTimeUtils.friendlyDateHeader(nextRun.localDate)
                    val time = NetroTimeUtils.formatShortTime(nextRun.localStartTime)
                    val mins = NetroTimeUtils.durationMinutes(nextRun)
                    "Next: ${zoneNameFor(nextRun.zone)} · $day $time (${mins}m)"
                }
                else -> "Online · No upcoming runs scheduled"
            }

            val title = device.name.replaceFirstChar { it.uppercase() }
            val badge = device.status.uppercase()

            ids.forEach { widgetId ->
                val views = buildBaseViews(context)
                views.setTextViewText(R.id.widget_title, title)
                views.setTextViewText(R.id.widget_status_badge, badge)
                views.setTextViewText(R.id.widget_subtitle, subtitle)
                mgr.updateAppWidget(widgetId, views)
            }
        }

        private fun buildBaseViews(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_netro)

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val launchPending = PendingIntent.getActivity(
                context,
                200,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, launchPending)

            val refreshIntent = Intent(context, NetroWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_REFRESH
            }
            val refreshPending = PendingIntent.getBroadcast(
                context,
                201,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_refresh, refreshPending)

            val stopIntent = Intent(context, NetroWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_STOP
            }
            val stopPending = PendingIntent.getBroadcast(
                context,
                202,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_stop, stopPending)

            return views
        }
    }
}
