package uz.pult.server

import java.io.File
import java.io.IOException
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Kichik ro'yxat fayli (JSON). Yozish atomar: uzilib qolsa ham eskisi buzilmaydi. */
class ListFile(private val file: File) {
    fun load(): List<Any?> = try {
        if (file.exists()) Json.parseOrNull(file.readText()) as? List<*> ?: emptyList<Any?>() else emptyList()
    } catch (e: IOException) {
        emptyList()
    }

    fun save(items: List<Any?>) {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(Json.write(items))
        if (!tmp.renameTo(file)) {
            file.delete()
            if (!tmp.renameTo(file)) throw ToolError("yozib bo'lmadi: xotira to'lgan bo'lishi mumkin")
        }
    }
}

private fun number(arg: String, size: Int): Int {
    val n = arg.trim().toIntOrNull()
    if (n == null || n !in 1..size) throw ToolError(if (size > 0) "raqam yozing: 1 dan $size gacha" else "ro'yxat bo'sh")
    return n
}

/** Yozuvlar: Nokia dan ham, telefondan ham bir xil ro'yxat. */
class Notes(private val file: ListFile, private val changed: (List<String>) -> Unit = {}) {

    @Volatile
    private var items: List<String> = file.load().filterIsInstance<String>()

    fun all(): List<String> = items

    /** Ro'yxatni butunlay almashtirish (qaytarish va zaxiradan tiklash uchun). */
    @Synchronized
    fun set(list: List<String>) {
        file.save(list)
        items = list
        changed(list)
    }

    @Synchronized
    fun add(arg: String): String {
        val t = arg.trim()
        if (t.isEmpty()) throw ToolError("yozuv bo'sh")
        if (items.size >= MAX) throw ToolError("yozuvlar $MAX ta bo'ldi, eskilarini o'chiring")
        set(items + t)
        return "Yozildi (#${items.size}): $t"
    }

    fun list(): String = items.ifEmpty { return "Yozuv yo'q" }.mapIndexed { i, t -> "${i + 1}) $t" }.joinToString("\n")

    @Synchronized
    fun delete(arg: String): String {
        val n = number(arg, items.size)
        val t = items[n - 1]
        set(items.filterIndexed { i, _ -> i != n - 1 })
        return "O'chirildi: $t"
    }

    companion object {
        const val MAX = 100
    }
}

/** Eslatma: vaqti (ms), matni va har kuni takrorlanishi. */
data class Reminder(val at: Long, val text: String, val daily: Boolean = false)

/** Eslatmalar. Vaqtini telefon kuzatadi ([changed] da navbatdagisiga budilnik qo'yiladi), [due] vaqti kelganlarini beradi. */
class Reminders(
    private val file: ListFile,
    private val changed: (List<Reminder>) -> Unit = {},
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> TimeZone = TimeZone::getDefault,
) {
    @Volatile
    private var items: List<Reminder> = file.load().mapNotNull { x ->
        val at = x.at("at").double()?.toLong() ?: return@mapNotNull null
        Reminder(at, x.at("text").text() ?: return@mapNotNull null, x.at("daily") == true)
    }

    fun all(): List<Reminder> = items

    @Synchronized
    fun set(list: List<Reminder>) {
        val sorted = list.sortedBy { it.at }
        file.save(sorted.map { mapOf("at" to it.at, "text" to it.text, "daily" to it.daily) })
        items = sorted
        changed(sorted)
    }

    @Synchronized
    fun add(arg: String): String {
        val r = parse(arg)
        if (items.size >= MAX) throw ToolError("eslatmalar ko'p ($MAX ta)")
        set(items + r)
        return (if (r.daily) "Har kuni ${hour(r.at)} da eslataman: " else "${day(r.at)} da eslataman: ") + r.text
    }

    fun list(): String = items.ifEmpty { return "Eslatma yo'q" }.mapIndexed { i, r -> "${i + 1}) ${time(r)} ${r.text}" }.joinToString("\n")

    @Synchronized
    fun delete(arg: String): String {
        val n = number(arg, items.size)
        val t = items[n - 1]
        set(items.filterIndexed { i, _ -> i != n - 1 })
        return "O'chirildi: ${t.text}"
    }

    /** Vaqti kelganlar: bir martaligi ro'yxatdan chiqadi, har kungisi keyingi kunga o'tadi. */
    @Synchronized
    fun due(): List<Reminder> {
        val now = clock()
        val ready = items.filter { it.at <= now }
        if (ready.isEmpty()) return ready
        set(items.filter { it.at > now } + ready.filter { it.daily }.map { it.copy(at = nextDay(it.at, now)) })
        return ready
    }

    fun time(r: Reminder): String = if (r.daily) "har kuni ${hour(r.at)}" else day(r.at)

    private fun calendar(at: Long) = Calendar.getInstance(zone(), Locale.ROOT).apply { timeInMillis = at }
    private fun two(n: Int) = n.toString().padStart(2, '0')
    private fun hour(at: Long) = calendar(at).let { two(it[Calendar.HOUR_OF_DAY]) + ":" + two(it[Calendar.MINUTE]) }
    private fun day(at: Long) = calendar(at).let { two(it[Calendar.DAY_OF_MONTH]) + "." + two(it[Calendar.MONTH] + 1) } + " " + hour(at)

    private fun nextDay(at: Long, now: Long): Long {
        val c = calendar(at)
        while (c.timeInMillis <= now) c.add(Calendar.DAY_OF_MONTH, 1)
        return c.timeInMillis
    }

    private fun clockTime(h: Int, m: Int, tomorrow: Boolean): Long {
        val now = clock()
        val c = calendar(now)
        c[Calendar.HOUR_OF_DAY] = h
        c[Calendar.MINUTE] = m
        c[Calendar.SECOND] = 0
        c[Calendar.MILLISECOND] = 0
        if (tomorrow || c.timeInMillis <= now) c.add(Calendar.DAY_OF_MONTH, 1)
        return c.timeInMillis
    }

    /** "10 choy" 10 daqiqadan keyin · "2 soat dars" · "18:30 dorixona" · "ertaga 9:00 dars" · "har kuni 8:00 dori". */
    fun parse(arg: String): Reminder {
        val a = arg.trim()
        AT.find(a)?.let { m ->
            val h = m.groupValues[2].toInt()
            val min = m.groupValues[3].toInt()
            if (h < 24 && min < 60) {
                val word = m.groupValues[1].lowercase()
                return Reminder(clockTime(h, min, word.startsWith("ertaga")), m.groupValues[4].trim().ifEmpty { NO_TEXT }, word.startsWith("har"))
            }
        }
        AFTER.find(a)?.let { m ->
            val n = m.groupValues[1].toInt() * if (m.groupValues[2].lowercase() == "soat") 60 else 1
            if (n in 1..7 * 24 * 60) return Reminder(clock() + n * 60_000L, m.groupValues[3].trim().ifEmpty { NO_TEXT })
        }
        throw ToolError("masalan: 10 choy, 2 soat dars, 18:30 dorixona, har kuni 8:00 dori")
    }

    companion object {
        const val MAX = 30
        private const val NO_TEXT = "Vaqt bo'ldi"
        private val AT = Regex("^(har kuni +|ertaga +)?([0-9]{1,2}):([0-9]{2})(?![0-9A-Za-z_])(.*)$", RegexOption.IGNORE_CASE)
        private val AFTER = Regex("^([0-9]{1,4}) *(soat|daqiqa|daq|minut|min)?(?: +(.*))?$", RegexOption.IGNORE_CASE)
    }
}
