package uz.pult.server

import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** Sayt nomi topilmadi. */
internal class NoSuchSite(message: String) : ToolError(message)

/**
 * Nokia brauzeri: saytni Redmi internetidan oladi va oddiy matn + havolalarga aylantiradi.
 *
 * So'rov: "" bosh sahifa · "kun.uz" sayt · "ob havo" qidiruv · "@7 3" 7-hujjatdagi 3-havola · "@7 p2" 7-hujjatning 2-qismi.
 * Javob: "W <hujjat> <qism> <jami qism> TAB <sarlavha> TAB <manzil>" + matn qatorlari.
 */
class Browser(private val rules: Rules = Rules()) {

    /** Qidiruv tizimlari va manzil tekshiruvi (sinovda almashtiriladi). */
    class Rules(
        val search: List<String> = listOf(
            "https://html.duckduckgo.com/html/?q=%s", "https://www.startpage.com/do/search?q=%s",
            "https://lite.duckduckgo.com/lite/?q=%s", "https://www.bing.com/search?q=%s",
        ),
        val check: (String) -> Unit = ::checkHost,
    )

    private val docs = LinkedHashMap<Int, Doc>()
    private var last = 0

    @Synchronized
    private fun keep(doc: Doc): Int {
        last++
        docs[last] = doc
        while (docs.size > KEEP_DOCS) docs.remove(docs.keys.first())
        return last
    }

    @Synchronized
    private fun find(n: Int): Doc {
        val doc = docs.remove(n) ?: throw ToolError(OLD)
        docs[n] = doc   // ishlatilgani oxiriga o'tadi
        return doc
    }

    private fun show(n: Int, part: Int): String {
        val doc = find(n)
        val p = part.coerceIn(1, doc.parts.size)
        return "W $n $p ${doc.parts.size}\t${doc.title}\t${doc.url}\n" + doc.parts[p - 1].joinToString("\n")
    }

    private fun home(sites: List<String>): Doc {
        val list = sites.filter { Urls.looksLikeUrl(it) }.ifEmpty { SITES }
        val lines = listOf("Qidirish yoki manzil yozish: 0 tugmasi.", HEAD + "Saytlar") + list.mapIndexed { i, s -> link(i + 1, s) }
        return Doc("Internet", lines, list)
    }

    fun run(text: String, sites: List<String> = emptyList()): String {
        val arg = text.trim()
        if (arg.isEmpty()) return show(keep(home(sites)), 1)
        STEP.find(arg)?.let { m ->
            val n = m.groupValues[1].toInt()
            val k = m.groupValues[3].toInt()
            if (m.groupValues[2].isNotEmpty()) return show(n, k)
            val to = find(n).links.getOrNull(k - 1) ?: throw ToolError(OLD)
            return show(keep(open(to)), 1)
        }
        val doc = if (!Urls.looksLikeUrl(arg)) {
            search(arg)
        } else {
            try {
                open(arg)
            } catch (e: NoSuchSite) {
                if ("://" in arg) throw e
                search(arg)   // nuqtali oddiy so'z bo'lishi mumkin
            }
        }
        return show(keep(doc), 1)
    }

    // ---------------- sahifani olish ----------------

    private class Loaded(val url: String, val kind: String, val text: String)

    private fun load(url: String): Loaded {
        val r = try {
            Net.get(url, HEADERS, 20_000, MAX_BYTES, next = { Urls.clean(it) }, allow = rules.check)
        } catch (e: HttpCode) {
            throw ToolError(
                when (e.code) {
                    404 -> "bunday sahifa yo'q (404)"
                    403 -> "sayt kirishga ruxsat bermadi (403)"
                    else -> "sayt xatosi HTTP ${e.code}"
                }
            )
        } catch (e: IOException) {
            throw NoAnswer(if (Net.isTimeout(e)) "sayt javob bermadi (vaqt tugadi)" else "saytga ulanib bo'lmadi (Redmi da internet bormi?)")
        }
        val kind = r.type.substringBefore(';').trim().lowercase()
        if (kind.isNotEmpty() && !(kind.startsWith("text/") || "html" in kind || "xml" in kind || "json" in kind)) {
            val size = r.length.toLongOrNull()?.let { ", ${it / 1024} KB" }.orEmpty()
            throw ToolError("bu sahifa emas, fayl ($kind$size)")
        }
        return Loaded(r.url, kind, decode(Net.unpack(r.body, r.encoding, MAX_BYTES * 2), r.type))
    }

    private fun open(raw: String): Doc {
        val url = Urls.clean(raw)
        val p = try {
            load(url)
        } catch (e: NoAnswer) {
            // "http://" yozilmagan manzil: ba'zi saytlar faqat https da ishlaydi
            if (!url.startsWith("http://")) throw e
            try {
                load("https://" + url.substring(7))
            } catch (again: NoAnswer) {
                throw e
            }
        }
        if ("html" in p.kind || PAGE.containsMatchIn(p.text.take(200))) return readHtml(p.url, p.text)
        if (FEED.containsMatchIn(p.text.take(2000))) return readFeed(p.url, p.text)
        val lines = p.text.split('\n').filter { it.isNotBlank() }.map { plain(it.replace('\t', ' ')).trimEnd() }
        return Doc(Url.split(p.url).path.substringAfterLast('/').ifEmpty { p.url }, lines, emptyList(), p.url)
    }

    // ---------------- qidiruv ----------------

    private fun search(q: String): Doc {
        var error: ToolError? = null
        for (engine in rules.search) {
            val p = try {
                load(engine.replace("%s", Urls.form(q)))
            } catch (e: ToolError) {
                error = e
                continue
            }
            val r = Results(p.url)
            Html.scan(p.text, r)
            val seen = HashSet<String>()
            val lines = ArrayList<String>()
            val links = ArrayList<String>()
            for (x in r.items) {
                val title = oneLine(plain(x.title.toString()))
                val about = oneLine(plain(x.about.toString()))
                if (title.isEmpty() || !seen.add(x.url)) continue
                if (links.size == MAX_RESULTS) break
                links.add(x.url)
                lines.add(link(links.size, title))
                lines.add(shortUrl(x.url) + if (about.isEmpty()) "" else ": " + about.take(180))
            }
            if (links.isNotEmpty()) return Doc(q, lines, links, q)
        }
        throw error ?: ToolError("hech narsa topilmadi: $q")
    }

    private fun shortUrl(u: String): String = Url.split(u).host.removePrefix("www.")

    internal companion object {
        private const val MAX_BYTES = 3 * 1024 * 1024
        private const val KEEP_DOCS = 20
        private const val MAX_RESULTS = 12
        private const val OLD = "sahifa eskirgan, qaytadan oching"
        private val STEP = Regex("^@([0-9]{1,9}) (p?)([0-9]{1,5})$")
        private val PAGE = Regex("^[ \t\r\n\uFEFF]*(<!doctype html|<html)", RegexOption.IGNORE_CASE)
        val SITES = listOf("kun.uz", "gazeta.uz", "daryo.uz", "uz.wikipedia.org")
        private val HEADERS = mapOf(
            "User-Agent" to "Mozilla/5.0 (Linux; Android 10; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36",
            "Accept" to "text/html,application/xhtml+xml,text/plain;q=0.9,*/*;q=0.5",
            "Accept-Language" to "uz,ru;q=0.8,en;q=0.6",
            "Accept-Encoding" to "gzip, deflate",
        )
        private val CHARSET = Regex("charset=[\"']?([A-Za-z0-9_\\-]+)", RegexOption.IGNORE_CASE)
        private val META = Regex("<meta[^>]+charset=[\"']?([A-Za-z0-9_\\-]+)", RegexOption.IGNORE_CASE)

        /** Uy tarmog'i va telefonning ichki xizmatlari brauzerdan ochilmaydi (begona sahifadagi havola orqali ham). */
        fun checkHost(url: String) {
            val host = Url.split(url).host
            val all = try {
                InetAddress.getAllByName(host)
            } catch (e: UnknownHostException) {
                throw NoSuchSite("sayt topilmadi: $host (Redmi da internet bormi?)")
            }
            if (all.any { !Urls.isPublic(it) }) throw ToolError("ichki manzil ochilmaydi")
        }

        private fun charset(name: String): Charset? = try {
            Charset.forName(name)
        } catch (e: IllegalArgumentException) {
            null
        }

        private fun strict(data: ByteArray, c: Charset): String? = try {
            c.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(data)).toString()
        } catch (e: CharacterCodingException) {
            null
        }

        fun decode(data: ByteArray, type: String): String {
            val names = ArrayList<Charset>()
            CHARSET.find(type)?.let { m -> charset(m.groupValues[1])?.let { names.add(it) } }
            val start = String(data, 0, minOf(data.size, 4096), Charsets.ISO_8859_1)
            META.find(start)?.let { m -> charset(m.groupValues[1])?.let { names.add(it) } }
            for (c in names + Charsets.UTF_8) strict(data, c)?.let { return it }
            return String(data, names.firstOrNull() ?: charset("windows-1251") ?: Charsets.ISO_8859_1)
        }
    }
}

/** Qidiruv natijalari: sarlavha + manzil + izoh (DuckDuckGo html/lite, Startpage, Bing). */
private class Results(private val base: String) : HtmlEvents {
    class Found(val url: String) {
        val title = StringBuilder()
        val about = StringBuilder()
    }

    val items = ArrayList<Found>()
    private var mode = 0      // 1 - sarlavha, 2 - izoh
    private var depth = 0
    private var bing = 0
    private var quiet = false
    private var href = ""

    private fun marked(cls: String, names: Set<String>) = cls.split(' ', '\n', '\t').any { it in names }

    override fun open(tag: String, attrs: Map<String, String>) {
        val cls = attrs["class"].orEmpty()
        if (tag == "style" || tag == "script") quiet = true
        if (tag == "li") {
            bing = if ("b_algo" in cls) 1 else 0
            href = ""
        }
        if (tag == "a") href = attrs["href"].orEmpty()
        // Bing: <h2><a> (kompyuter) yoki <a><h2> (telefon)
        if (tag == "h2" && bing == 1 && href.isEmpty()) {
            bing = 2
        } else if ((tag == "a" && (marked(cls, TITLE) || bing == 2) || tag == "h2" && bing == 1) && href.isNotEmpty()) {
            if (add(href)) {
                bing = if (bing > 0) 3 else 0
                return
            }
        }
        val last = items.lastOrNull()
        if (mode == 0 && last != null && (tag == "p" || marked(cls, TEXT)) && last.about.isEmpty()) {
            mode = 2
            depth = 0
        } else if (mode != 0 && tag !in VOID) {
            depth++
        }
    }

    private fun add(link: String): Boolean {
        val u = unwrap(Urls.join(base, link))
        val host = Url.split(u).host
        // reklama va qidiruv tizimining o'z havolalari
        if (!u.startsWith("http") || host == Url.split(base).host ||
            ENGINES.any { host == it || host.endsWith(".$it") }
        ) {
            return false
        }
        items.add(Found(u))
        mode = 1
        depth = 0
        return true
    }

    override fun close(tag: String) {
        if (tag == "a") href = ""
        if (tag == "style" || tag == "script") quiet = false
        if (mode != 0 && tag !in VOID) {
            if (depth == 0) mode = 0 else depth--
        }
    }

    override fun text(s: String) {
        val last = items.lastOrNull() ?: return
        if (mode == 0 || quiet) return
        (if (mode == 1) last.title else last.about).append(s)
    }

    private companion object {
        val TITLE = setOf("result__a", "result-link")
        val TEXT = setOf("result__snippet", "result-snippet", "b_caption") + (0..9).map { "b_lineclamp$it" }
        val ENGINES = listOf("duckduckgo.com", "startpage.com", "bing.com")
    }
}
