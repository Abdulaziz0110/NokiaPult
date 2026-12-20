package uz.pult.koprik.notif

import android.app.Notification
import android.content.pm.PackageManager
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
            activeNotifications?.forEach { handle(it) }
        } catch (e: SecurityException) {
            // ruxsat endi olib tashlangan
        }
    }

    override fun onListenerDisconnected() {
        NotifStore.setConnected(false)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn != null) handle(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn != null) NotifStore.remove(sbn.key)
    }

    private fun label(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        pkg
    }

    private fun handle(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        val ex = n.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (lastMessage(ex) ?: ex.getCharSequence(Notification.EXTRA_BIG_TEXT)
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
            NotifItem(sbn.key, label(sbn.packageName), title, text, sbn.postTime, replyIntent != null),
            NotifHandles(n.contentIntent, replyIntent, inputs),
        )
    }

    /** MessagingStyle (Telegram, WhatsApp): oxirgi xabar matni. */
    private fun lastMessage(ex: android.os.Bundle): CharSequence? {
        @Suppress("DEPRECATION")
        val msgs = ex.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return null
        val last = msgs.lastOrNull() as? android.os.Bundle ?: return null
        return last.getCharSequence("text")
    }
}
