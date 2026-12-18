package uz.pult.koprik.sms

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.pult.engine.SmsParse
import uz.pult.engine.SmsProtocol
import uz.pult.engine.SmsVerdict
import uz.pult.koprik.PultApp
import uz.pult.koprik.R
import java.io.IOException

/** SMS buyrug'ini tekshiradi, pult.py da bajaradi va natijani SMS bilan qaytaradi. */
class SmsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val c = (applicationContext as PultApp).container
        val s = c.settings.load()
        val from = inputData.getString(K_FROM).orEmpty()
        val text = inputData.getString(K_TEXT).orEmpty()
        if (!s.smsEnabled || from.isEmpty()) return@withContext Result.success()

        if (!SmsProtocol.phoneMatches(from, s.allowedPhones)) {
            c.log.add(applicationContext.getString(R.string.log_sms_foreign, from))
            return@withContext Result.success()
        }
        // Ruxsat ro'yxati bo'sh bo'lsa, imzosi noto'g'ri SMS ga javob yozmaymiz (begona raqamlarga pul ketmasin)
        val trusted = s.allowedPhones.isNotBlank()

        when (val p = SmsProtocol.parse(text)) {
            SmsParse.NotOurs -> Unit
            SmsParse.Malformed -> {
                c.log.add(applicationContext.getString(R.string.log_sms_malformed, from))
                if (trusted) send(from, applicationContext.getString(R.string.sms_reply_malformed))
            }
            is SmsParse.Ok -> {
                val cmd = p.command
                when (SmsProtocol.verify(cmd, s.pin, s.lastCounter)) {
                    SmsVerdict.BAD_SIGNATURE -> {
                        c.log.add(applicationContext.getString(R.string.log_sms_bad_sig, from))
                        if (trusted) send(from, applicationContext.getString(R.string.sms_reply_bad_sig))
                    }
                    SmsVerdict.OLD_COUNTER -> {
                        c.log.add(applicationContext.getString(R.string.log_sms_old, cmd.counter, s.lastCounter))
                        send(from, applicationContext.getString(R.string.sms_reply_old, cmd.counter, s.lastCounter))
                    }
                    SmsVerdict.OK -> {
                        // Avval hisoblagich - takroriy SMS ikki marta bajarilmasin
                        if (!c.settings.advanceCounter(cmd.counter)) return@withContext Result.success()
                        c.log.add(applicationContext.getString(R.string.log_sms_run, cmd.counter, cmd.cmd))
                        val reply = if (cmd.cmd == SmsProtocol.PING) {
                            applicationContext.getString(R.string.sms_reply_ping)
                        } else {
                            val body = try {
                                c.client.run(s.pin, cmd.cmd, cmd.arg)
                            } catch (e: IOException) {
                                "ERR " + applicationContext.getString(
                                    R.string.err_server_unreachable, e.message ?: e.javaClass.simpleName
                                )
                            }
                            SmsProtocol.reply(
                                cmd.cmd, body,
                                applicationContext.getString(R.string.sms_ok_empty),
                                applicationContext.getString(R.string.sms_error_prefix)
                            )
                        }
                        send(from, reply)
                    }
                }
            }
        }
        Result.success()
    }

    @SuppressLint("MissingPermission")
    private fun send(to: String, text: String) {
        val c = (applicationContext as PultApp).container
        if (ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.SEND_SMS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            c.log.add(applicationContext.getString(R.string.log_sms_no_permission))
            return
        }
        val sms: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            applicationContext.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }
        try {
            val parts = sms.divideMessage(text)
            sms.sendMultipartTextMessage(to, null, parts, null, null)
            c.log.add(applicationContext.getString(R.string.log_sms_sent, to, parts.size))
        } catch (e: RuntimeException) {
            c.log.add(applicationContext.getString(R.string.log_sms_send_failed, e.message ?: e.javaClass.simpleName))
        }
    }

    /** Expedited ish Android 11 va undan past versiyalarda bildirishnoma talab qiladi. */
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, applicationContext.getString(R.string.notif_sms_channel), NotificationManager.IMPORTANCE_LOW)
        )
        val n = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_bridge)
            .setContentTitle(applicationContext.getString(R.string.notif_sms_title))
            .build()
        return ForegroundInfo(NOTIF_ID, n)
    }

    companion object {
        const val K_FROM = "from"
        const val K_TEXT = "text"
        private const val CHANNEL = "sms"
        private const val NOTIF_ID = 8
    }
}
