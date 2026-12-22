package uz.pult.engine

enum class LiveOp { LOOK, TAP, LONG, SWIPE, BACK, HOME, RECENTS, WAKE }

/** Piksel to'rtburchak. */
data class Crop(val left: Int, val top: Int, val width: Int, val height: Int)

/**
 * Jonli pult so'rovi: "<amal> <a> <b> <x> <y> <w> <h> <maxW> <maxH>".
 * a, b va x, y, w, h - ekranning mingdan bir ulushlarida (0..1000); maxW/maxH - Nokia ekrani pikselda.
 * tap/long: a, b - nuqta. swipe: a - 1 tepaga, 2 pastga, 3 chapga, 4 o'ngga (barmoq harakati).
 */
data class LiveRequest(
    val op: LiveOp,
    val a: Int,
    val b: Int,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
    val maxW: Int,
    val maxH: Int,
) {
    val swipe: SwipeDir?
        get() = when (a) {
            1 -> SwipeDir.UP
            2 -> SwipeDir.DOWN
            3 -> SwipeDir.LEFT
            4 -> SwipeDir.RIGHT
            else -> null
        }
}

object LiveView {
    private const val FULL = 1000
    private const val MIN_PART = 50
    private const val MAX_PX = 1280

    fun parse(v: String): LiveRequest? {
        val p = v.trim().split(' ')
        if (p.size != 9) return null
        val op = LiveOp.entries.firstOrNull { it.name.lowercase() == p[0] } ?: return null
        val n = p.drop(1).map { it.toIntOrNull() ?: return null }
        if (n.take(6).any { it !in 0..FULL }) return null
        if (n[4] < MIN_PART || n[5] < MIN_PART || n[6] !in 32..MAX_PX || n[7] !in 32..MAX_PX) return null
        val r = LiveRequest(op, n[0], n[1], n[2], n[3], n[4], n[5], n[6], n[7])
        return if (op == LiveOp.SWIPE && r.swipe == null) null else r
    }

    /** So'ralgan qism -> piksellar; chetdan chiqib ketsa ichkariga suriladi. */
    fun crop(r: LiveRequest, screenW: Int, screenH: Int): Crop {
        val w = (screenW * r.w / FULL).coerceIn(1, screenW)
        val h = (screenH * r.h / FULL).coerceIn(1, screenH)
        val left = (screenW * r.x / FULL).coerceIn(0, screenW - w)
        val top = (screenH * r.y / FULL).coerceIn(0, screenH - h)
        return Crop(left, top, w, h)
    }

    /** Bosish nuqtasi pikselda. */
    fun point(r: LiveRequest, screenW: Int, screenH: Int): Pair<Int, Int> =
        (screenW * r.a / FULL).coerceIn(0, screenW - 1) to (screenH * r.b / FULL).coerceIn(0, screenH - 1)

    /** maxW x maxH ga sig'adigan o'lcham (kattalashtirilmaydi, nisbat saqlanadi). */
    fun fit(w: Int, h: Int, maxW: Int, maxH: Int): Pair<Int, Int> {
        if (w <= maxW && h <= maxH) return w to h
        return if (w.toLong() * maxH >= h.toLong() * maxW) {
            maxW to (h.toLong() * maxW / w).toInt().coerceAtLeast(1)
        } else {
            (w.toLong() * maxH / h).toInt().coerceAtLeast(1) to maxH
        }
    }

    fun response(screenW: Int, screenH: Int, base64: String): String = "SCR $screenW $screenH\nIMG $base64"
}

/** Kamera so'rovi: "", "orqa", "old", "orqa 720". */
data class CameraRequest(val front: Boolean, val maxW: Int, val maxH: Int) {
    companion object {
        fun parse(v: String): CameraRequest? {
            val p = v.trim().lowercase().split(' ').filter { it.isNotEmpty() }
            if (p.size > 2) return null
            val front = when (p.getOrNull(0)) {
                null, "orqa" -> false
                "old" -> true
                else -> return null
            }
            val px = if (p.size == 2) (p[1].toIntOrNull()?.takeIf { it in 100..1280 } ?: return null) else 0
            return if (px == 0) CameraRequest(front, 240, 300) else CameraRequest(front, px, px)
        }
    }
}

enum class MusicOp { INFO, TOGGLE, NEXT, PREV, UP, DOWN }

/** Musiqa pulti javobi: "ST <1|0|-> <ovoz foizi>" + nom, ijrochi, ilova. */
object MusicInfo {
    fun parseOp(v: String): MusicOp? = MusicOp.entries.firstOrNull { it.name.lowercase() == v.trim() }

    private fun line(s: String?): String =
        s.orEmpty().split(' ', '\n', '\r', '\t').filter { it.isNotEmpty() }.joinToString(" ").take(80)

    fun format(playing: Boolean?, volume: Int, title: String?, artist: String?, app: String?): String {
        val st = when (playing) {
            true -> "1"
            false -> "0"
            null -> "-"
        }
        return "ST $st $volume\n${line(title)}\n${line(artist)}\n${line(app)}"
    }
}
