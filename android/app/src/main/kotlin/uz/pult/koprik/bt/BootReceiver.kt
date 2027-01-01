package uz.pult.koprik.bt

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import uz.pult.koprik.PultApp

/** Telefon yonganda va ilova yangilanganda: ko'prik va eslatmalar o'zi davom etadi. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? PultApp ?: return
        val updated = intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        if (!updated && intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != QUICKBOOT) return
        app.container.alarms.plan(app.container.reminders.all())
        val s = app.container.settings.load()
        if (s.wanted && (updated || s.autoStart)) BridgeService.start(context)
    }

    private companion object {
        const val QUICKBOOT = "android.intent.action.QUICKBOOT_POWERON"
    }
}
