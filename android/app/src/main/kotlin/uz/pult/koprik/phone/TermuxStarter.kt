package uz.pult.koprik.phone

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import uz.pult.koprik.AppContainer
import uz.pult.koprik.R
import uz.pult.koprik.control.ControlBridge
import uz.pult.server.Extra

/**
 * Termux dagi server (ngrok bilan uzoqdan boshqarish uchun) ishlamayotgan bo'lsa, Termux ni ochib, bosh ekranga qaytadi.
 * Faqat "Termux o'zi ochilsin" yoqilgan bo'lsa. Fondan ilova ochish uchun ekran boshqaruvi kerak.
 */
class TermuxStarter(private val context: Context, private val container: AppContainer) {

    private fun rest(ms: Long): Boolean = try {
        Thread.sleep(ms)
        true
    } catch (e: InterruptedException) {
        Thread.currentThread().interrupt()
        false
    }

    fun startIfNeeded() {
        if (!container.settings.load().autoTermux) return
        val intent = context.packageManager.getLaunchIntentForPackage(PACKAGE) ?: return
        val server = Extra(LOCAL, "")
        if (server.alive()) return
        var waited = 0L
        while (ControlBridge.control == null && waited < 90_000L) {
            if (!rest(3_000L)) return
            waited += 3_000L
        }
        val c = ControlBridge.control ?: return
        if (server.alive() || !c.launch(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) || !rest(12_000L)) return
        c.global(AccessibilityService.GLOBAL_ACTION_HOME)
        container.log.add(context.getString(if (server.alive()) R.string.log_termux_ok else R.string.log_termux_down))
    }

    companion object {
        const val PACKAGE = "com.termux"
        const val LOCAL = "http://127.0.0.1:8080"
    }
}
