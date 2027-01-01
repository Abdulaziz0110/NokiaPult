package uz.pult.koprik.outside

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import uz.pult.koprik.PultApp
import uz.pult.koprik.R
import uz.pult.koprik.bt.BridgeService
import uz.pult.koprik.ui.MainActivity

/** Tezkor sozlamalardagi plitka: ilovani ochmasdan ko'prikni yoqish va o'chirish. */
class BridgeTile : TileService() {
    private val container get() = (application as PultApp).container
    private var watching: Job? = null

    override fun onStartListening() {
        watching?.cancel()
        watching = container.scope.launch { container.bridge.state.collect { show(it.on, it.nokia) } }
    }

    override fun onStopListening() {
        watching?.cancel()
        watching = null
    }

    private fun show(on: Boolean, nokia: String?) {
        val tile = qsTile ?: return
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = nokia ?: getString(if (on) R.string.tile_on else R.string.tile_off)
        tile.updateTile()
    }

    override fun onClick() {
        if (container.bridge.state.value.on) {
            container.settings.setWanted(false)
            BridgeService.stop(this)
            return
        }
        container.settings.setWanted(true)
        if (!BridgeService.start(this)) openApp()   // ruxsat yetishmaydi: ilovaning o'zida beriladi
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 3, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
