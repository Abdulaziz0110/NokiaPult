package uz.pult.engine

/** Ekrandagi bitta element (Accessibility tugunidan olingan, koordinatalar pikselda). */
data class ScreenItem(
    val text: String,
    val clickable: Boolean,
    val editable: Boolean,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
}

sealed interface TapTarget {
    data class Index(val number: Int) : TapTarget
    data class Text(val text: String) : TapTarget
}

enum class SwipeDir { UP, DOWN, LEFT, RIGHT }

/** Nokia uchun ekran ro'yxati va buyruq argumentlarini tahlil qilish (sof mantiq). */
object ScreenModel {
    const val MAX_ITEMS = 40
    const val MAX_TEXT = 48

    /** Matnni bitta qatorga keltiradi va qisqartiradi. */
    fun clean(s: String): String {
        val one = s.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ').trim()
            .split(' ').filter { it.isNotEmpty() }.joinToString(" ")
        return if (one.length <= MAX_TEXT) one else one.take(MAX_TEXT - 1) + "…"
    }

    /**
     * Ko'rinadigan elementlardan Nokia ro'yxati uchun tanlov: bo'sh matnlar va takrorlar tashlanadi,
     * tepadan pastga, chapdan o'ngga tartiblanadi.
     */
    fun select(raw: List<ScreenItem>): List<ScreenItem> {
        val seen = HashSet<String>()
        return raw.asSequence()
            .map { it.copy(text = clean(it.text)) }
            .filter { it.text.isNotEmpty() && it.right > it.left && it.bottom > it.top }
            .sortedWith(compareBy<ScreenItem>({ it.top / 20 }, { it.left }))
            .filter { seen.add(it.text + "@" + it.centerX / 40 + "," + it.centerY / 40) }
            .take(MAX_ITEMS)
            .toList()
    }

    /**
     * Matn ko'rinishi (Nokia "Ekran" rejimi shu formatni o'qiydi):
     *   <sarlavha>
     *   1. Заказать *        (* - bosiladigan, ✎ - yoziladigan maydon)
     */
    fun format(header: String, items: List<ScreenItem>): String {
        val sb = StringBuilder(header)
        items.forEachIndexed { i, it ->
            sb.append('\n').append(i + 1).append(". ").append(it.text)
            if (it.editable) sb.append(" \u270e") else if (it.clickable) sb.append(" *")
        }
        return sb.toString()
    }

    /** "3" -> Index(3); "Заказать" -> Text. Bo'sh -> null. */
    fun parseTap(v: String): TapTarget? {
        val t = v.trim()
        if (t.isEmpty()) return null
        val n = t.toIntOrNull()
        return if (n != null) (if (n >= 1) TapTarget.Index(n) else null) else TapTarget.Text(t)
    }

    /** "540 1200" yoki "540,1200" -> (540, 1200). */
    fun parseXY(v: String): Pair<Int, Int>? {
        val parts = v.trim().split(' ', ',', ':').filter { it.isNotEmpty() }
        if (parts.size != 2) return null
        val x = parts[0].toIntOrNull() ?: return null
        val y = parts[1].toIntOrNull() ?: return null
        return if (x in 0..10_000 && y in 0..10_000) x to y else null
    }

    fun parseSwipe(v: String): SwipeDir? = when (v.trim().lowercase().replace("'", "").replace("\u2019", "")) {
        "yuqori", "yuqoriga", "tepaga", "up", "u", "8" -> SwipeDir.UP
        "past", "pastga", "down", "d", "2" -> SwipeDir.DOWN
        "chap", "chapga", "left", "l", "4" -> SwipeDir.LEFT
        "ong", "ongga", "right", "r", "6" -> SwipeDir.RIGHT
        else -> null
    }

    /** Matn bo'yicha qidirish: avval aynan mos (katta-kichik harf farqsiz), keyin ichida bor. */
    fun findByText(items: List<ScreenItem>, query: String): Int {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return -1
        val exact = items.indexOfFirst { it.text.lowercase() == q }
        if (exact >= 0) return exact
        return items.indexOfFirst { it.text.lowercase().contains(q) }
    }
}
