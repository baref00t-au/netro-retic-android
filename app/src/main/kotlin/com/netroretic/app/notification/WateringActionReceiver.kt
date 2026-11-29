package com.netroretic.app.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.netroretic.app.data.prefs.NetroPreferences
import com.netroretic.app.data.repository.NetroRepository
import com.netroretic.app.widget.NetroWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class WateringActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_STOP_WATERING) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = NetroPreferences(appContext)
                val settings = prefs.getCurrentSettings()
                val repo = NetroRepository()
                runCatching { repo.stopWatering(settings) }
                WateringNotificationManager.cancelActive(appContext)
                runCatching {
                    val snapshot = repo.fetchSnapshot(settings)
                    NetroWidgetProvider.updateAllWidgets(appContext, settings, snapshot)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_STOP_WATERING = "com.netroretic.app.ACTION_STOP_WATERING"
    }
}
