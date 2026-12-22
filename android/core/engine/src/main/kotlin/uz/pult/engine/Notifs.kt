package uz.pult.engine

/** Bildirishnoma (Telegram, Instagram, WhatsApp, SMS...) - Nokia ro'yxati uchun. */
data class NotifItem(
    val key: String,
    val app: String,
    val title: String,
    val text: String,
    val time: Long,
    val canReply: Boolean,
    /** To'liq matn (Telegram/WhatsApp da oxirgi bir nechta xabar). Bo'sh bo'lsa text ishlatiladi. */
    val full: String = "",
    /** Kelish raqami (ms, o'sib boradi) - Nokia kuzatuvi uchun. */
    val seq: Long = 0L,
)

object Notifs {
    const val MAX_KEEP = 30
    const val MAX_SHOW = 20
    const val MAX_FULL = 1500
    private const val MAX_NEW = 5
    private const val MAX_NEW_TEXT = 120
    private val SYSTEM = setOf("android", "com.android.systemui")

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

    /**
     * Yangi bildirishnomaga raqam: matni o'zgarmagan yangilanish eski raqamida qoladi (qayta signal bo'lmaydi).
     * fresh=false (xizmat qayta ulanganda ro'yxatni o'qish) - kelgan vaqti raqam bo'ladi.
     */
    fun nextSeq(list: List<NotifItem>, n: NotifItem, last: Long, now: Long, fresh: Boolean): Long {
        val old = list.firstOrNull { it.key == n.key }
        return when {
            old != null && old.title == n.title && old.text == n.text -> old.seq
            fresh -> maxOf(last + 1, now)
            else -> n.time
        }
    }

    /** since dan keyin kelganlar, eskisidan yangisiga (tizim bildirishnomalarisiz), ko'pi bilan 5 ta oxirgisi. */
    fun newer(list: List<NotifItem>, since: Long): List<NotifItem> =
        list.filter { it.seq > since && it.key.split('|').getOrNull(1) !in SYSTEM }
            .sortedBy { it.seq }
            .takeLast(MAX_NEW)

    private fun oneLine(s: String, max: Int): String {
        val t = s.split(' ', '\n', '\r', '\t').filter { it.isNotEmpty() }.joinToString(" ")
        return if (t.length <= max) t else t.take(max - 1) + "…"
    }

    /** "SEQ <raqam>" + har bir yangi xabar alohida qatorda. */
    fun formatNew(seq: Long, items: List<NotifItem>): String {
        val sb = StringBuilder("SEQ ").append(seq)
        for (n in items) {
            val body = if (n.title.isNotEmpty() && n.text.isNotEmpty()) "${n.title}: ${n.text}" else n.title + n.text
            sb.append("\n[").append(n.app).append("] ").append(oneLine(body, MAX_NEW_TEXT))
        }
        return sb.toString()
    }

    /** Bitta xabarning to'liq matni. */
    fun formatFull(n: NotifItem, offsetMs: Long): String {
        val body = n.full.ifBlank { n.text }.trim()
        val cut = if (body.length <= MAX_FULL) body else "…" + body.takeLast(MAX_FULL - 1)
        return "[${n.app}] ${oneLine(n.title, 80)} (${hhmm(n.time, offsetMs)})\n$cut"
    }

    fun parseIndex(v: String): Int? = v.trim().toIntOrNull()?.takeIf { it >= 1 }
}
