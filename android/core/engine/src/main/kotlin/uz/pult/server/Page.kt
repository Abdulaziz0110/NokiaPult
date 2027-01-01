package uz.pult.server

/*
 * Nokia uchun sahifa: matn qatorlari.
 * Havola: \u0001<raqam>\u0002<yozuv>\u0003, sarlavha qatori \u0004 bilan boshlanadi.
 */
internal const val L_ON = '\u0001'
internal const val L_SEP = '\u0002'
internal const val L_OFF = '\u0003'
internal const val HEAD = '\u0004'

private const val PART_CHARS = 3000   // bitta qismdagi matn (Nokia xotirasi va Bluetooth tezligi uchun)
private const val PART_LINKS = 60

internal fun link(n: Int, text: String): String = "$L_ON$n$L_SEP$text$L_OFF"

/** Sahifa bo'lagi: matn va havola raqami (0 - oddiy matn). */
internal class Bit(val text: String, val link: Int)

internal class Block(val head: Boolean, val bits: List<Bit>)

/** Nokia shriftida yo'q belgilarsiz matn. */
internal fun plain(s: String): String {
    val sb = StringBuilder(s.length)
    for (c in s) {
        when (c) {
            '\u2018', '\u2019', '\u02bb', '\u02bc', '\u201b' -> sb.append('\'')
            '\u201c', '\u201d', '\u201e' -> sb.append('"')
            '\u2010', '\u2011', '\u2012', '\u2013', '\u2014', '\u2212', '\u2022' -> sb.append('-')
            '\u2026' -> sb.append("...")
            '\u00a0', '\u2009', '\u202f' -> sb.append(' ')
            '\u203a' -> sb.append('>')
            '\u2039' -> sb.append('<')
            '\u2192' -> sb.append("->")
            '\u2190' -> sb.append("<-")
            '\t', '\n' -> sb.append(c)
            '\u007f', '\u00ad', '\u2060', '\ufeff' -> Unit
            in '\u0000'..'\u001f', in '\u200b'..'\u200f', in '\u2028'..'\u202e', in '\u2300'..'\u23ff', in '\u2460'..'\u24ff',
            in '\u25a0'..'\u27bf', in '\u2b00'..'\u2bff', in '\ue000'..'\uf8ff', in '\ufe00'..'\ufe0f', in '\ud800'..'\udfff' -> Unit
            else -> sb.append(c)
        }
    }
    return sb.toString()
}

/** Bo'laklarni bitta qatorga yig'adi: ortiqcha bo'shliqsiz, havolalar belgilangan. */
internal fun squash(bits: List<Bit>): String {
    val out = StringBuilder()
    var lastSpace = true
    var k = 0
    while (k < bits.size) {
        val n = bits[k].link
        val raw = StringBuilder()
        while (k < bits.size && bits[k].link == n) raw.append(bits[k++].text)   // bitta havolaning bo'laklari birga
        var text = squeeze(plain(raw.toString()))
        if (lastSpace) text = text.trimStart()
        if (text.isEmpty()) continue
        lastSpace = text.endsWith(' ')
        if (n > 0 && text.isNotBlank()) {
            if (text.startsWith(' ')) out.append(' ')
            out.append(link(n, text.trim()))
            if (text.endsWith(' ')) out.append(' ')
        } else {
            out.append(text)
        }
    }
    return out.toString().trim()
}

/** Ko'rinadigan matn: belgilar olib tashlanadi. */
internal fun visible(line: String): String {
    val sb = StringBuilder(line.length)
    var i = 0
    while (i < line.length) {
        val c = line[i++]
        when (c) {
            L_ON -> {
                var p = i
                while (p < line.length && line[p] in '0'..'9') p++
                if (p > i && p < line.length && line[p] == L_SEP) i = p + 1 else sb.append(c)
            }
            L_OFF, HEAD -> Unit
            else -> sb.append(c)
        }
    }
    return sb.toString()
}

private val ONE_LINK = Regex("^(\u0004?(?:- )?)\u0001([0-9]+)\u0002([^\u0003]*)\u0003$")

internal fun linesOf(blocks: List<Block>): MutableList<String> {
    val out = ArrayList<String>()
    for (b in blocks) {
        val s = squash(b.bits)
        val v = visible(s).trim()
        if (v.isEmpty() || v == "-" || v == "|" || v == "\u00b7" || v == "\u2022") continue
        var line = if (b.head) HEAD + s else s
        val last = out.lastOrNull()
        if (last != null && last.trimStart(HEAD) == s) continue
        // sarlavha, rasm va vaqt bir xil havola bo'lsa, faqat eng uzuni bosiladigan qoladi (joystik ortiqcha bosilmasin)
        val m = ONE_LINK.find(line)
        val k = if (last == null) null else ONE_LINK.find(last)
        if (m != null && k != null && m.groupValues[2] == k.groupValues[2]) {
            if (k.groupValues[3].length < m.groupValues[3].length) {
                out[out.size - 1] = k.groupValues[1] + k.groupValues[3]
            } else {
                line = m.groupValues[1] + m.groupValues[3]
            }
        }
        out.add(line)
    }
    return out
}

/** Juda uzun abzasni bo'ladi (havola belgilari orasidan emas). */
internal fun splitLong(line: String, limit: Int): List<String> {
    if (line.length <= limit) return listOf(line)
    val out = ArrayList<String>()
    val cur = StringBuilder()
    var inside = false
    for (c in line) {
        if (c == ' ' && !inside && cur.length >= limit) {
            out.add(cur.toString())
            cur.setLength(0)
            continue
        }
        if (c == L_ON) inside = true
        if (c == L_OFF) inside = false
        cur.append(c)
    }
    if (cur.isNotBlank()) out.add(cur.toString())
    return out
}

private fun paginate(lines: List<String>): List<List<String>> {
    val parts = ArrayList<List<String>>()
    var cur = ArrayList<String>()
    var size = 0
    var links = 0
    for (raw in lines) {
        for (line in splitLong(raw, PART_CHARS)) {
            val n = visible(line).length
            val k = line.count { it == L_ON }
            if (cur.isNotEmpty() && (size + n > PART_CHARS || links + k > PART_LINKS)) {
                parts.add(cur)
                cur = ArrayList()
                size = 0
                links = 0
            }
            cur.add(line)
            size += n + 1
            links += k
        }
    }
    if (cur.isNotEmpty()) parts.add(cur)
    return parts.ifEmpty { listOf(listOf("(bo'sh sahifa)")) }
}

internal class Doc(title: String, lines: List<String>, val links: List<String>, url: String = "") {
    val title: String = oneLine(plain(title)).take(80).ifEmpty { "Sahifa" }
    val parts: List<List<String>> = paginate(lines)

    /** Nokia shu matn bilan sahifani qaytadan so'ray oladi. */
    val url: String = oneLine(url).let { if (it.length <= 300) it else "" }
}

/** Sahifa boshida turgan menyu (ketma-ket qisqa havolalar) necha qator. */
private fun menuFirst(lines: List<String>): Int {
    var n = 0
    var links = 0
    for (line in lines) {
        val rest = StringBuilder()
        var longLink = false
        var i = 0
        while (i < line.length) {
            if (line[i] != L_ON) {
                rest.append(line[i++])
                continue
            }
            val sep = line.indexOf(L_SEP, i)
            val end = line.indexOf(L_OFF, i).let { if (it < 0) line.length else it }
            if (sep in 0 until end && end - sep - 1 > 28) longLink = true
            i = end + 1
        }
        if (line.startsWith(HEAD) || rest.toString().trim { it in " -|\u00b7," }.length > 30 || longLink) break
        n++
        if (L_ON in line) links++
    }
    return if (links >= 5 && links * 10 >= n * 6 && n < lines.size) n else 0
}

// ---------------- HTML -> matn va havolalar ----------------

private val BLOCK = setOf(
    "p", "div", "section", "article", "main", "header", "footer", "aside", "nav", "ul", "ol", "li", "table", "tr", "form",
    "blockquote", "pre", "figure", "figcaption", "address", "dl", "dt", "dd", "hr", "fieldset", "details", "summary", "center",
    "h1", "h2", "h3", "h4", "h5", "h6",
)
private val SKIP = setOf(
    "script", "style", "noscript", "template", "svg", "iframe", "object", "video", "audio", "canvas", "select", "button", "textarea",
)
private val SIDE = setOf("nav", "header", "footer", "aside")
private val SIDE_ROLES = setOf("navigation", "banner", "contentinfo")
internal val VOID = setOf(
    "br", "img", "hr", "input", "meta", "link", "source", "wbr", "area", "base", "col", "embed", "track", "param",
)
private val HEADS = setOf("h1", "h2", "h3", "h4")
private val STREAMED = Regex("^S:[A-Za-z0-9_]+$")
private val NOT_SHOWN = Regex("display[ \t\r\n]*:[ \t\r\n]*none", RegexOption.IGNORE_CASE)

/** Sahifaning o'qiladigan qismi: bloklar ro'yxati, har biri (matn, havola raqami) bo'laklaridan iborat. */
private class Reader(var base: String) : HtmlEvents {
    private class Open(val tag: String, val skip: Boolean, val side: Boolean)

    var title = ""
    val links = ArrayList<String>()
    private val known = HashMap<String, Int>()
    val body = ArrayList<Block>()
    val side = ArrayList<Block>()
    private val stack = ArrayList<Open>()
    private var skips = 0
    private var sides = 0
    private var cur = ArrayList<Bit>()
    private var head = false
    private var link = 0
    private var inTitle = false
    private var pre = 0
    private var alt = ""          // rasmli havola: matni bo'lmasa, rasm nomi ko'rsatiladi
    private var linked = false

    fun flush() {
        val bits = cur
        cur = ArrayList()
        if (bits.any { it.text.isNotBlank() }) (if (sides > 0) side else body).add(Block(head, bits))
    }

    private fun push(o: Open) {
        stack.add(o)
        if (o.skip) skips++
        if (o.side) sides++
    }

    override fun open(tag: String, attrs: Map<String, String>) {
        if (tag == "title" && title.isEmpty()) {
            inTitle = true
            return
        }
        if (tag == "base") attrs["href"]?.takeIf { it.isNotEmpty() }?.let { base = Urls.join(base, it) }
        if (tag in BLOCK) flush()
        if (tag !in VOID) {
            // "S:0" - sayt matni keyinroq yuborilgan qism (React): brauzerda skript uni joyiga qo'yadi, ko'rinadigan matn
            val hidden = "hidden" in attrs && !STREAMED.containsMatchIn(attrs["id"].orEmpty()) ||
                attrs["aria-hidden"].orEmpty().lowercase() == "true" || NOT_SHOWN.containsMatchIn(attrs["style"].orEmpty())
            var aside = tag in SIDE || attrs["role"].orEmpty().lowercase() in SIDE_ROLES
            if (tag == "header" && stack.any { it.tag == "article" || it.tag == "main" }) aside = false   // maqolaning o'z sarlavhasi
            push(Open(tag, tag in SKIP || hidden, aside))
        }
        if (skips > 0) return
        when {
            tag == "br" -> flush()
            tag in HEADS -> head = true
            tag == "pre" -> pre++
            tag == "li" -> cur.add(Bit("- ", 0))
            (tag == "td" || tag == "th") && cur.isNotEmpty() -> cur.add(Bit(" | ", 0))
            tag == "a" -> {
                link = addLink(attrs["href"].orEmpty())
                alt = ""
                linked = false
            }
            tag == "img" && link > 0 && alt.isEmpty() -> alt = attrs["alt"].orEmpty().trim()
        }
    }

    override fun openClose(tag: String, attrs: Map<String, String>) {
        open(tag, attrs)
        if (tag !in VOID) close(tag)
    }

    override fun close(tag: String) {
        if (tag == "title") {
            inTitle = false
            return
        }
        if (tag in VOID) return
        if (tag in BLOCK) flush()
        when (tag) {
            in HEADS -> head = false
            "pre" -> pre = maxOf(0, pre - 1)
            "a" -> {
                if (link > 0 && alt.isNotEmpty() && !linked && skips == 0) cur.add(Bit(alt, link))
                link = 0
            }
        }
        // yopilmagan teglarga chidamli: eng yaqin mos tegning ustidagilari ham yopiladi
        val at = stack.indexOfLast { it.tag == tag }
        while (at >= 0 && stack.size > at) {
            val o = stack.removeAt(stack.size - 1)
            if (o.skip) skips--
            if (o.side) sides--
        }
    }

    override fun text(s: String) {
        if (inTitle) {
            title += s
            return
        }
        if (skips > 0) return
        if (link > 0 && s.isNotBlank()) linked = true
        if (pre > 0) {
            s.split('\n').forEachIndexed { k, line ->
                if (k > 0) flush()
                cur.add(Bit(line, link))
            }
        } else {
            cur.add(Bit(s, link))
        }
    }

    private fun addLink(raw: String): Int {
        val href = raw.trim()
        if (href.isEmpty() || href.startsWith("#")) return 0
        val full = Urls.join(base, href)
        val scheme = Url.split(full).scheme
        if (scheme != "http" && scheme != "https") return 0
        val u = unwrap(full)
        return known.getOrPut(u) {
            links.add(u)
            links.size
        }
    }
}

/** Qidiruv tizimining oraliq havolasidan haqiqiy manzilni oladi. */
internal fun unwrap(u: String): String {
    val p = Url.split(u)
    if (p.host.endsWith("duckduckgo.com") && p.path.startsWith("/l/")) {
        val t = Urls.parse(p.query)["uddg"].orEmpty()
        if (t.startsWith("http")) return t
    }
    if (p.host.endsWith("bing.com") && p.path.startsWith("/ck/")) {
        val t = Urls.parse(p.query)["u"].orEmpty().drop(2)
        val plain = try {
            String(java.util.Base64.getUrlDecoder().decode(t.trimEnd('=')), Charsets.UTF_8)
        } catch (e: IllegalArgumentException) {
            return u
        }
        if (plain.startsWith("http")) return plain
    }
    return u
}

internal fun readHtml(url: String, text: String): Doc {
    val r = Reader(url)
    Html.scan(text, r)
    r.flush()
    var body: List<String> = linesOf(r.body)
    var side: List<String> = linesOf(r.side)
    if (body.isEmpty() && side.isEmpty()) body = listOf("Bu sayt faqat zamonaviy brauzerda ochiladi, matni yo'q.")
    val n = menuFirst(body)
    side = body.take(n) + side
    body = body.drop(n)
    if (side.isNotEmpty()) body = body + (HEAD + "Sayt menyusi") + side
    return Doc(r.title.ifEmpty { Url.split(url).host.ifEmpty { url } }, body, r.links, url)
}

// ---------------- RSS / Atom ----------------

private val CDATA = Regex("<!\\[CDATA\\[(.*?)\\]\\]>", RegexOption.DOT_MATCHES_ALL)
private val TAG = Regex("<[^>]*>")
private val ITEM = Regex("<(item|entry)[ \t\r\n>](.*?)</\\1>", RegexOption.DOT_MATCHES_ALL)
private val ATOM_LINK = Regex("<link[^>]*href=[\"']([^\"']+)")
internal val FEED = Regex("<(rss|feed|rdf:RDF)[ \t\r\n>]")

private fun field(xml: String, names: String): String {
    val m = Regex("<(?:$names)(?:[ \t\r\n][^>]*)?>(.*?)</(?:$names)>", RegexOption.DOT_MATCHES_ALL).find(xml) ?: return ""
    var v = CDATA.replace(m.groupValues[1]) { it.groupValues[1] }
    repeat(2) { v = Html.unescape(TAG.replace(v, " "), false) }   // matn ichida HTML ham bo'lishi mumkin
    return oneLine(plain(v))
}

internal class FeedItem(val title: String, val link: String, val about: String)

internal fun feedItems(url: String, text: String): List<FeedItem> =
    ITEM.findAll(text).take(60).map { m ->
        val xml = m.groupValues[2]
        var to = field(xml, "link")
        if (to.isEmpty()) to = ATOM_LINK.find(xml)?.let { Html.unescape(it.groupValues[1], true) }.orEmpty()
        FeedItem(field(xml, "title"), Urls.join(url, to), field(xml, "description|summary"))
    }.toList()

/** Yangiliklar tasmasi: sarlavha (havola) va qisqa izoh. */
internal fun readFeed(url: String, text: String): Doc {
    val lines = ArrayList<String>()
    val links = ArrayList<String>()
    for (x in feedItems(url, text)) {
        if (x.title.isEmpty() || !x.link.startsWith("http")) continue
        links.add(x.link)
        lines.add(link(links.size, x.title))
        if (x.about.isNotEmpty() && x.about != x.title) lines.add(x.about.take(200))
    }
    val head = text.substring(0, ITEM.find(text)?.range?.first ?: text.length)
    return Doc(field(head, "title").ifEmpty { Url.split(url).host }, lines.ifEmpty { listOf("(yangiliklar yo'q)") }, links, url)
}
