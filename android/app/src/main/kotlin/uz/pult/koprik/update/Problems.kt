package uz.pult.koprik.update

import android.content.Context
import android.os.Build
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import uz.pult.koprik.BuildConfig

/** Oxirgi xatoni saqlaydi: foydalanuvchi uni nusxalab yubora oladi. PIN, kalit, raqam va xabar matnlari kirmaydi. */
class Problems(context: Context) {
    private val file = File(context.filesDir, "problem.txt")

    fun watchCrashes() {
        val system = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            record(error)
            system?.uncaughtException(thread, error)
        }
    }

    fun record(error: Throwable) {
        try {
            val time = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
            file.writeText("$time  ${BuildConfig.VERSION_NAME}\n" + error.stackTraceToString().lineSequence().take(MAX_LINES).joinToString("\n"))
        } catch (e: IOException) {
            // ilova yopilmoqda: boshqa hech narsa qilib bo'lmaydi
        }
    }

    /** [parts]: ilovaning boshqa qismlari o'zi haqida aytganlari. */
    fun report(parts: List<String>): String {
        val last = try {
            if (file.isFile) file.readText() else ""
        } catch (e: IOException) {
            ""
        }
        val head = "PultKoprik ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}"
        return (listOf(head) + parts + last.ifEmpty { "Xato yozilmagan" }).joinToString("\n")
    }

    private companion object {
        const val MAX_LINES = 40
    }
}
