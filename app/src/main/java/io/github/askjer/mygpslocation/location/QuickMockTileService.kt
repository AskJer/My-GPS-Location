package io.github.askjer.mygpslocation.location

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.askjer.mygpslocation.MainActivity
import io.github.askjer.mygpslocation.MyGpsLocationApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Android Quick Settings Tile allowing one-tap start/stop of the last mocked GPS location
 * directly from the system notification shade.
 */
class QuickMockTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTileUi()
    }

    override fun onClick() {
        super.onClick()
        val mockState = MockLocationStateHolder.state.value
        if (mockState.isMocking) {
            MockLocationService.stop(this)
            syncTileUi()
            return
        }

        val app = application as MyGpsLocationApp
        val ready = MockLocationChecker.isMockLocationAllowed(this) &&
            DeviceLocationReader.hasLocationPermission(this)
        val lastTarget = runBlocking { app.preferencesRepository.getLastMockedTarget() }

        if (ready && lastTarget != null) {
            val config = runBlocking { app.preferencesRepository.configFlow.first() }
            MockLocationService.startOrUpdate(
                context = this,
                target = lastTarget.point,
                label = lastTarget.label,
                config = config
            )
            syncTileUi()
        } else {
            openMainApp()
        }
    }

    private fun syncTileUi() {
        val tile = qsTile ?: return
        val mockState = MockLocationStateHolder.state.value
        val app = application as MyGpsLocationApp

        if (mockState.isMocking) {
            tile.state = Tile.STATE_ACTIVE
            tile.label = "Mock GPS On"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = mockState.activeLabel
                    ?: mockState.activeTarget?.formatCoordinates(4)
                    ?: "Active"
            }
        } else {
            val lastTarget = runBlocking { app.preferencesRepository.getLastMockedTarget() }
            tile.state = Tile.STATE_INACTIVE
            tile.label = "Mock GPS"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = lastTarget?.label ?: "Open app to set"
            }
        }
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openMainApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                20,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        fun requestSync(context: Context) {
            try {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, QuickMockTileService::class.java)
                )
            } catch (_: Exception) {
            }
        }
    }
}
