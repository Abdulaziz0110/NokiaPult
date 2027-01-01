package uz.pult.server

/** Buzuq sahifalarga chidamli HTML o'qigich: teglar, yozuvlar va &belgilar. */
internal interface HtmlEvents {
    fun open(tag: String, attrs: Map<String, String>)
    fun close(tag: String)
    fun text(s: String)

    /** <br/> kabi o'zi yopiladigan teg. */
    fun openClose(tag: String, attrs: Map<String, String>) {
        open(tag, attrs)
        close(tag)
    }
}

internal object Html {
    /** Ichidagi "<" teg hisoblanmaydigan elementlar. */
    private val RAW = setOf("script", "style", "xmp", "iframe", "noembed", "noframes")
    private val RAW_TEXT = setOf("title", "textarea")

    private fun letter(c: Char) = c in 'a'..'z' || c in 'A'..'Z'
    private fun blank(c: Char) = c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\u000c'

    fun scan(s: String, to: HtmlEvents) {
        val n = s.length
        var from = 0
        var i = 0
        fun flush(end: Int) {
            if (end > from) to.text(unescape(s.substring(from, end), false))
        }
        while (i < n) {
            val lt = s.indexOf('<', i)
            if (lt < 0) break
            val c = if (lt + 1 < n) s[lt + 1] else ' '
            if (c == '!' || c == '?') {
                flush(lt)
                i = skipNote(s, lt)
                from = i
            } else if (c == '/' && lt + 2 < n && letter(s[lt + 2])) {
                flush(lt)
                var p = lt + 2
                while (p < n && !blank(s[p]) && s[p] != '/' && s[p] != '>') p++
                val name = s.substring(lt + 2, p).lowercase()
                val gt = s.indexOf('>', p)
                i = if (gt < 0) n else gt + 1
                from = i
                to.close(name)
            } else if (c == '/' && lt + 2 < n) {
                flush(lt)
                val gt = s.indexOf('>', lt)
                i = if (gt < 0) n else gt + 1
                from = i
            } else if (letter(c)) {
                flush(lt)
                i = startTag(s, lt, to)
                from = i
            } else {
                i = lt + 1
            }
        }
        flush(n)
    }

    /** Izoh, <!doctype>, <![CDATA[ ]]> va <? ?> tugagan joy. */
    private fun skipNote(s: String, at: Int): Int {
        val close = when {
            s.startsWith("<!--", at) -> "-->"
            s.startsWith("<![CDATA[", at) -> "]]>"
            else -> ">"
        }
        val from = if (close == "-->") at + 4 else at + 2
        val e = s.indexOf(close, from)
        if (e >= 0) return e + close.length
        val gt = s.indexOf('>', from)   // yopilmagan izoh: shu teggacha
        return if (gt < 0) s.length else gt + 1
    }

    private fun startTag(s: String, at: Int, to: HtmlEvents): Int {
        val n = s.length
        var p = at + 1
        while (p < n && !blank(s[p]) && s[p] != '/' && s[p] != '>') p++
        val tag = s.substring(at + 1, p).lowercase()
        val attrs = LinkedHashMap<String, String>()
        var self = false
        while (true) {
            while (p < n && (blank(s[p]) || s[p] == '/')) {
                self = s[p] == '/' && p + 1 < n && s[p + 1] == '>'
                p++
            }
            if (p >= n) return n   // chala teg: sahifa shu yerda uzilgan
            if (s[p] == '>') {
                p++
                break
            }
            val from = p
            p++
            while (p < n && !blank(s[p]) && s[p] != '/' && s[p] != '=' && s[p] != '>') p++
            val name = s.substring(from, p).lowercase()
            var q = p
            while (q < n && blank(s[q])) q++
            var value = ""
            if (q < n && s[q] == '=') {
                while (q < n && s[q] == '=') q++
                while (q < n && blank(s[q])) q++
                val quote = if (q < n && (s[q] == '"' || s[q] == '\'')) s[q] else ' '
                val end = if (quote == ' ') -1 else s.indexOf(quote, q + 1)
                if (end >= 0) {
                    value = s.substring(q + 1, end)
                    p = end + 1
                } else {
                    if (quote != ' ') q++   // qo'shtirnoq yopilmagan: birinchi bo'shliqqacha
                    val b = q
                    while (q < n && !blank(s[q]) && s[q] != '>') q++
                    value = s.substring(b, q)
                    p = q
                }
            }
            attrs[name] = unescape(value, true)
        }
        if (self) {
            to.openClose(tag, attrs)
            return p
        }
        to.open(tag, attrs)
        if (tag in RAW || tag in RAW_TEXT) {
            val e = endOf(s, tag, p)
            if (e > p) {
                val body = s.substring(p, e)
                to.text(if (tag in RAW) body else unescape(body, false))
            }
            return e
        }
        return p
    }

    private fun endOf(s: String, tag: String, from: Int): Int {
        var i = from
        while (true) {
            i = s.indexOf("</", i)
            if (i < 0) return s.length
            val e = i + 2 + tag.length
            if (s.regionMatches(i + 2, tag, 0, tag.length, ignoreCase = true) &&
                (e >= s.length || blank(s[e]) || s[e] == '>' || s[e] == '/')
            ) {
                return i
            }
            i += 2
        }
    }

    // ---------------- &belgilar ----------------

    private const val CP1252 =
        "\u20ac\u0081\u201a\u0192\u201e\u2026\u2020\u2021\u02c6\u2030\u0160\u2039\u0152\u008d\u017d\u008f" +
            "\u0090\u2018\u2019\u201c\u201d\u2022\u2013\u2014\u02dc\u2122\u0161\u203a\u0153\u009d\u017e\u0178"

    /** attr - teg xususiyati ichida: "?a=1&copy=2" dagi &copy belgi emas. */
    fun unescape(s: String, attr: Boolean): String {
        if (s.indexOf('&') < 0) return s
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c != '&') {
                out.append(c)
                i++
                continue
            }
            val used = if (i + 1 < s.length && s[i + 1] == '#') number(s, i, out) else name(s, i, out, attr)
            if (used == 0) {
                out.append('&')
                i++
            } else {
                i += used
            }
        }
        return out.toString()
    }

    private fun number(s: String, at: Int, out: StringBuilder): Int {
        var p = at + 2
        val hex = p < s.length && (s[p] == 'x' || s[p] == 'X')
        if (hex) p++
        val from = p
        while (p < s.length && Character.digit(s[p], if (hex) 16 else 10) >= 0 && s[p] < '\u0080') p++
        if (p == from) return 0
        val code = s.substring(from, p).toLongOrNull(if (hex) 16 else 10) ?: Long.MAX_VALUE
        if (p < s.length && s[p] == ';') p++
        when {
            code == 0L || code in 0xD800..0xDFFF || code > 0x10FFFF -> out.append('\uFFFD')
            code in 0x80..0x9F -> out.append(CP1252[(code - 0x80).toInt()])
            code < 32 && code != 9L && code != 10L && code != 12L && code != 13L || code == 0x7fL -> Unit
            else -> out.appendCodePoint(code.toInt())
        }
        return p - at
    }

    private fun name(s: String, at: Int, out: StringBuilder, attr: Boolean): Int {
        var p = at + 1
        while (p < s.length && p - at <= 32 && (letter(s[p]) || s[p] in '0'..'9')) p++
        if (p == at + 1) return 0
        val word = s.substring(at + 1, p)
        if (p < s.length && s[p] == ';') {
            val ch = HtmlNames.all[word]
            if (ch != null) {
                out.append(ch)
                return p + 1 - at
            }
        }
        for (k in word.length downTo 2) {
            val ch = HtmlNames.old[word.substring(0, k)] ?: continue
            if (attr && (k < word.length || p < s.length && s[p] == '=')) return 0
            out.append(ch)
            return 1 + k
        }
        return 0
    }
}
