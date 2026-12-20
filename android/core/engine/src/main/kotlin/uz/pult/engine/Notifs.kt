package uz.pult.engine

/** Bildirishnoma (Telegram, Instagram, WhatsApp, SMS...) - Nokia ro'yxati uchun. */
data class NotifItem(
    val key: String,
    val app: String,
    val title: String,
    val text: String,
    val time: Long,
    val canReply: Boolean,
)

object Notifs {
    const val MAX_KEEP = 30
    const val MAX_SHOW = 20

    /** Yangi bildirishnoma: shu kalitlisi bo'lsa almashtiriladi, eng yangisi boshida, MAX_KEEP tagacha. */
    fun upsert(list: List<NotifItem>, n: NotifItem): List<NotifItem> =
        (listOf(n) + list.filter { it.key != n.key }).take(MAX_KEEP)

    fun remove(list: List<NotifItem>, key: String): List<NotifItem> = list.filter { it.key != key }

    /** "HH:MM" (mahalliy vaqt sozlamasi ilovada beriladi: offsetMs). */
    fun hhmm(time: Long, offsetMs: Long): String {
        val m = ((time + offsetMs) / 60_000) % (24 * 60)
        val mm = if (m < 0) m + 24 * 60 else m
        return "${mm / 60}:${(mm % 60).toString().padStart(2, '0')}"
    }

    /** "1. [Telegram] Ali: salom (21:40) ↩"  (↩ - javob yozish mumkin). */
    fun format(items: List<NotifItem>, offsetMs: Long): String {
        val sb = StringBuilder()
        items.take(MAX_SHOW).forEachIndexed { i, n ->
            if (i > 0) sb.append('\n')
            val body = ScreenModel.clean(
                if (n.title.isNotEmpty() && n.text.isNotEmpty()) "${n.title}: ${n.text}" else n.title + n.text
            )
            sb.append(i + 1).append(". [").append(n.app).append("] ").append(body)
                .append(" (").append(hhmm(n.time, offsetMs)).append(')')
            if (n.canReply) sb.append(" \u21a9")
        }
        return sb.toString()
    }

    /** "3 Salom, kelyapman" -> (3, "Salom, kelyapman"). */
    fun parseReply(v: String): Pair<Int, String>? {
        val t = v.trim()
        val sp = t.indexOf(' ')
        if (sp <= 0) return null
        val n = t.substring(0, sp).toIntOrNull() ?: return null
        val text = t.substring(sp + 1).trim()
        if (n < 1 || text.isEmpty()) return null
        return n to text
    }

    fun parseIndex(v: String): Int? = v.trim().toIntOrNull()?.takeIf { it >= 1 }
}
