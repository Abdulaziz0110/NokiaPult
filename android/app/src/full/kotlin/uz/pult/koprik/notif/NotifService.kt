package uz.pult.koprik.notif

import android.app.Notification
import android.content.pm.PackageManager
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import uz.pult.engine.NotifItem

/**
 * Bildirishnomalarni o'qish (Sozlamalar > Bildirishnomalarga kirish > PultKoprik).
 * Faqat xotirada saqlanadi (oxirgi 30 ta), Nokia so'raganda ko'rsatiladi.
 */
class NotifService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        NotifStore.setConnected(true)
        try {
            activeNotifications?.forEach { handle(it, fresh = false) }
        } catch (e: SecurityException) {
            // ruxsat endi olib tashlangan
        }
    }

    override fun onListenerDisconnected() {
        NotifStore.setConnected(false)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn != null) handle(sbn, fresh = true)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn != null) NotifStore.remove(sbn.key)
    }

    private fun label(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        pkg
    }

    private fun handle(sbn: StatusBarNotification, fresh: Boolean) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        val ex = n.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (messages(ex).lastOrNull()?.second ?: ex.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        var replyIntent: android.app.PendingIntent? = null
        var inputs: Array<android.app.RemoteInput>? = null
        n.actions?.forEach { a ->
            val ri = a.remoteInputs
            if (replyIntent == null && ri != null && ri.any { it.allowFreeFormInput }) {
                replyIntent = a.actionIntent
                inputs = ri
            }
        }
        NotifStore.put(
            NotifItem(
                sbn.key, label(sbn.packageName), title, text, sbn.postTime, replyIntent != null,
                full = messages(ex).takeLast(6).joinToString("\n") { (who, t) -> if (who.isEmpty()) t else "$who: $t" },
            ),
            NotifHandles(n.contentIntent, replyIntent, inputs),
            fresh,
        )
    }

    /** MessagingStyle (Telegram, WhatsApp): (kim, matn) ro'yxati, eskisidan yangisiga. */
    private fun messages(ex: Bundle): List<Pair<String, String>> {
        @Suppress("DEPRECATION")
        val raw = ex.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return emptyList()
        return raw.mapNotNull { p ->
            val b = p as? Bundle ?: return@mapNotNull null
            val text = b.getCharSequence("text")?.toString().orEmpty()
            if (text.isBlank()) null else b.getCharSequence("sender")?.toString().orEmpty() to text
        }
    }
}
