package uz.pult.koprik.remind

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import uz.pult.koprik.PultApp
import uz.pult.koprik.R
import uz.pult.koprik.ui.MainActivity
import uz.pult.server.Reminder

/** Navbatdagi eslatmaga budilnik: telefon uxlab yotgan bo'lsa ham vaqtida uyg'otadi. */
class Alarms(private val context: Context) {

    private fun intent(): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, ReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun plan(list: List<Reminder>) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val next = list.minOfOrNull { it.at }
        if (next == null) {
            manager.cancel(intent())
            return
        }
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        try {
            if (exact) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, intent())
                return
            }
        } catch (e: SecurityException) {
            // aniq budilnikka ruxsat olib tashlangan: pastdagisi bir necha daqiqa kechikishi mumkin
        }
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, intent())
    }
}

/** Eslatma vaqti keldi: bildirishnoma, tebranish, ovoz; Nokia kuzatuvi yoqilgan bo'lsa unga ham boradi. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? PultApp ?: return
        val wait = goAsync()
        Thread({
            try {
                fire(app)
            } finally {
                wait.finish()
            }
        }, "eslatma").start()
    }

    private fun fire(app: PultApp) {
        val c = app.container
        val due = c.reminders.due()
        for (r in due) {
            c.server.event(app.getString(R.string.remind_event, r.text))
            c.log.add(app.getString(R.string.remind_event, r.text))
            show(app, r)
        }
        if (due.isEmpty()) return
        c.phone.act("vibrate", "")
        if (c.settings.load().sayReminders) c.phone.act("say", due.joinToString(". ") { it.text })
    }

    private fun show(app: PultApp, r: Reminder) {
        val nm = NotificationManagerCompat.from(app)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, app.getString(R.string.remind_channel), NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(
            app, 2, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_bridge)
            .setContentTitle(app.getString(R.string.remind_title))
            .setContentText(r.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(r.text))
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .build()
        try {
            nm.notify((SystemClock.elapsedRealtime() % 100_000).toInt() + 200_000, n)
        } catch (e: SecurityException) {
            // bildirishnomaga ruxsat yo'q: ovoz va tebranish baribir ishlaydi
        }
    }

    private companion object {
        const val CHANNEL = "remind"
    }
}
