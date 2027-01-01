package uz.pult.server

import java.io.IOException
import uz.pult.engine.PultProtocol

/**
 * Qo'shimcha server: kompyuterdagi yoki Termux dagi pult.py. Uning buyruqlari Nokia ro'yxatiga qo'shiladi.
 * Kompyuter o'chiq bo'lsa, ro'yxat kutib qolmaydi: telefonning o'z buyruqlari baribir keladi.
 */
class Extra(val url: String, private val pin: String, private val clock: () -> Long = System::currentTimeMillis) {

    private class Line(val id: String, val title: String, val arg: String, val group: String, val variants: String)

    private val base = url.trim().trimEnd('/')

    /** Shu telefonning o'zidagi Termux: bir xil buyruqlar takrorlanmaydi. */
    val here: Boolean = Url.split(base).host.let { it == "localhost" || it.startsWith("127.") }

    @Volatile
    private var known: List<Line> = emptyList()

    @Volatile
    private var downAt = Long.MIN_VALUE / 2

    @Throws(IOException::class)
    private fun get(path: String, timeoutMs: Int): String =
        String(Net.get(base + path, mapOf("User-Agent" to Net.AGENT, "ngrok-skip-browser-warning" to "1"), timeoutMs, MAX).body, Charsets.UTF_8)

    /** Yangi kod olib, imzolab so'raydi. */
    @Throws(IOException::class)
    private fun signed(timeoutMs: Int, path: (String) -> String): String {
        val code = PultProtocol.parseNonce(get("/api/nonce", QUICK)) ?: throw IOException("server javobi tushunarsiz")
        return get(path(code), timeoutMs)
    }

    private fun fetch(): List<Line> {
        val body = signed(QUICK) { n -> "/api/list?n=${PultProtocol.urlEncode(n)}&s=${PultProtocol.sign(pin, n, "list", "")}" }
        if (!PultProtocol.isOk(body)) throw ToolError(PultProtocol.errorText(body))
        return PultProtocol.payload(body).split('\n').mapNotNull { row ->
            val p = row.split('\t')
            if (p.size < 3 || p[0].isEmpty()) null else Line(p[0], p[1], p[2], p.getOrElse(3) { "" }, p.getOrElse(4) { "" })
        }
    }

    /** Server umuman javob beradimi (PIN siz). */
    fun alive(): Boolean = try {
        get("/api/ping", QUICK).startsWith("OK")
    } catch (e: IOException) {
        false
    } catch (e: IllegalArgumentException) {
        false
    }

    /** Ulanishni tekshirish: buyruqlar soni yoki tushunarli xato. */
    fun check(): Int = try {
        known = fetch()
        known.size
    } catch (e: IOException) {
        throw ToolError("javob bermadi: manzil va Wi-Fi ni tekshiring, kompyuterda pult.py ochiq tursin")
    } catch (e: IllegalArgumentException) {
        throw ToolError("manzil noto'g'ri")
    }

    private class Shown(val shownId: String, val line: Line)

    private fun shown(own: List<Command>): List<Shown> {
        val mine = own.associateBy { it.id }
        return known.filter { it.group != Command.INNER }.mapNotNull { l ->
            val same = mine[l.id]
            when {
                same == null -> Shown(l.id, l)
                here || same.phone == null -> null          // bir xil xizmat: ikki marta ko'rsatilmaydi
                else -> Shown(("pc_" + l.id).take(32), l)
            }
        }
    }

    internal fun lines(own: List<Command>): List<String> {
        if (clock() - downAt < REST) return emptyList()
        try {
            known = fetch()
        } catch (e: IOException) {
            downAt = clock()
            return emptyList()
        } catch (e: ToolError) {
            downAt = clock()
            return emptyList()
        } catch (e: IllegalArgumentException) {
            return emptyList()
        }
        return shown(own).map { s ->
            val g = s.line.group
            val group = if (here || g.startsWith("Kompyuter")) g else if (g.isEmpty() || g == "Boshqa") "Kompyuter" else "PC $g".take(20)
            listOf(s.shownId, s.line.title, s.line.arg, group, s.line.variants).joinToString("\t")
        }
    }

    /** Shu serverning buyrug'i bo'lsa bajaradi, aks holda null. */
    internal fun run(id: String, arg: String, own: List<Command>): String? {
        val real = (shown(own).firstOrNull { it.shownId == id } ?: return null).line.id
        return try {
            signed(RUN) { n -> PultServer.runPath(pin, n, real, arg) }
        } catch (e: IOException) {
            "ERR kompyuter javob bermadi (yoniqmi, shu Wi-Fi dami?)"
        } catch (e: IllegalArgumentException) {
            "ERR kompyuter manzili noto'g'ri"
        }
    }

    private companion object {
        const val QUICK = 2_500
        const val RUN = 75_000
        const val REST = 30_000L
        const val MAX = 512 * 1024
    }
}
