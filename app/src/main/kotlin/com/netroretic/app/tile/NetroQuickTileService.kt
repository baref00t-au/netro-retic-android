package com.netroretic.app.tile

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.netroretic.app.MainActivity
import com.netroretic.app.data.prefs.NetroPreferences
import com.netroretic.app.data.repository.NetroRepository
import com.netroretic.app.notification.WateringNotificationManager
import com.netroretic.app.widget.NetroWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Android Quick Settings Tile (Pixel pull-down shade).
 * Shows live Sprite status; tapping while WATERING immediately stops all zones,
 * otherwise opens Netro Retic.
 */
class NetroQuickTileService : TileService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        refreshTileState()
    }

    override fun onClick() {
        super.onClick()
        val isWatering = qsTile?.state == Tile.STATE_ACTIVE
        if (isWatering) {
            qsTile?.apply {
                state = Tile.STATE_INACTIVE
                label = "Stopping..."
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    subtitle = "Sending stop"
                }
                updateTile()
            }
            serviceScope.launch {
                val appContext = applicationContext
                val prefs = NetroPreferences(appContext)
                val settings = prefs.getCurrentSettings()
                val repo = NetroRepository()
                runCatching { repo.stopWatering(settings) }
                WateringNotificationManager.cancelActive(appContext)
                runCatching {
                    val snapshot = repo.fetchSnapshot(settings)
                    NetroWidgetProvider.updateAllWidgets(appContext, settings, snapshot)
                }
                refreshTileState()
            }
        } else {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pending = PendingIntent.getActivity(
                    this,
                    301,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pending)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        }
    }

    private fun refreshTileState() {
        serviceScope.launch {
            val tile = qsTile ?: return@launch
            val prefs = NetroPreferences(applicationContext)
            val settings = prefs.getCurrentSettings()
            val repo = NetroRepository()
            val snapshot = runCatching { repo.fetchSnapshot(settings) }.getOrNull()

            if (snapshot == null) {
                tile.state = Tile.STATE_INACTIVE
                tile.label = "Netro Retic"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Tap to open"
                }
            } else {
                val executing = snapshot.schedules.firstOrNull { it.isExecuting }
                val watering = snapshot.device.isWatering || executing != null
                tile.state = if (watering) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                tile.label = if (watering) "Stop Retic" else "Netro Retic"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = when {
                        executing != null -> {
                            val hw = snapshot.device.zones.firstOrNull { it.ith == executing.zone }?.name
                                ?: "Zone ${executing.zone}"
                            "Watering ${settings.displayZoneName(executing.zone, hw)}"
                        }
                        watering -> "Watering now"
                        snapshot.device.isStandby -> "Standby"
                        else -> "Online"
                    }
                }
            }
            tile.updateTile()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        fun requestTileSync(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, NetroQuickTileService::class.java)
                )
            }
        }
    }
}
