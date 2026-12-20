package uz.pult.koprik.bt

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import uz.pult.koprik.PultApp

/** Telefon yonganda Ko'prik xizmatini avtomatik ishga tushiradi (sozlamada yoqilgan bo'lsa). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != ACTION_QUICKBOOT) return
        val app = context.applicationContext as? PultApp ?: return
        if (!app.container.settings.load().autoStart) return
        try {
            BridgeService.start(context)
        } catch (e: IllegalStateException) {
            // Fon cheklovi - foydalanuvchi ilovani ochganda ishga tushadi
        } catch (e: SecurityException) {
            // Bluetooth ruxsati yo'q - foydalanuvchi ilovani ochganda ishga tushadi
        }
    }

    companion object {
        private const val ACTION_QUICKBOOT = "android.intent.action.QUICKBOOT_POWERON"
    }
}
