package uz.pult.koprik.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import uz.pult.engine.SmsProtocol
import uz.pult.koprik.PultApp

/** "NP1 ..." bilan boshlangan SMS larni ushlab, SmsWorker ga beradi. */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val app = context.applicationContext as? PultApp ?: return
        if (!app.container.settings.load().smsEnabled) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val bySender = LinkedHashMap<String, StringBuilder>()
        for (m in messages) {
            val from = m.displayOriginatingAddress ?: m.originatingAddress ?: continue
            bySender.getOrPut(from) { StringBuilder() }.append(m.displayMessageBody ?: "")
        }
        for ((from, body) in bySender) {
            val text = body.toString().trim()
            if (!text.startsWith(SmsProtocol.PREFIX)) continue
            val req = OneTimeWorkRequestBuilder<SmsWorker>()
                .setInputData(workDataOf(SmsWorker.K_FROM to from, SmsWorker.K_TEXT to text))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context).enqueue(req)
        }
    }
}
