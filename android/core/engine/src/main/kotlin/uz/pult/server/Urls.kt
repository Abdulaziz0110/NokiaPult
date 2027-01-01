package uz.pult.server

import java.net.IDN
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

/** Manzil qismlari (ehtiyotkor: buzuq manzil ham xatosiz bo'linadi). */
internal data class Url(val scheme: String, val netloc: String, val path: String, val query: String, val fragment: String) {

    /** Kichik harfli nomi, portsiz. Yo'q bo'lsa bo'sh. */
    val host: String
        get() {
            val h = netloc.substringAfterLast('@')
            if (h.startsWith("[")) return h.substringAfter('[').substringBefore(']').lowercase()
            return h.substringBefore(':').lowercase()
        }

    /** Port: yo'q bo'lsa null, noto'g'ri yozilgan bo'lsa -1. */
    val port: Int?
        get() {
            val h = netloc.substringAfterLast('@').substringAfterLast(']')
            val t = h.substringAfter(':', "")
            if (t.isEmpty()) return null
            return t.toIntOrNull()?.takeIf { it in 0..65535 } ?: -1
        }

    override fun toString(): String {
        val sb = StringBuilder()
        if (scheme.isNotEmpty()) sb.append(scheme).append(':')
        if (netloc.isNotEmpty() || path.startsWith("//")) sb.append("//").append(netloc)
        if (path.isNotEmpty() && netloc.isNotEmpty() && !path.startsWith("/")) sb.append('/')
        sb.append(path)
        if (query.isNotEmpty()) sb.append('?').append(query)
        if (fragment.isNotEmpty()) sb.append('#').append(fragment)
        return sb.toString()
    }

    companion object {
        fun split(raw: String): Url {
            var s = raw.trimStart { it <= ' ' }.filter { it != '\t' && it != '\r' && it != '\n' }.trimEnd { it <= ' ' }
            var scheme = ""
            val colon = s.indexOf(':')
            if (colon > 0 && (s[0] in 'a'..'z' || s[0] in 'A'..'Z') &&
                s.substring(0, colon).all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in "+-." }
            ) {
                scheme = s.substring(0, colon).lowercase()
                s = s.substring(colon + 1)
            }
            var netloc = ""
            if (s.startsWith("//")) {
                val end = s.indexOfAny(charArrayOf('/', '?', '#'), 2).let { if (it < 0) s.length else it }
                netloc = s.substring(2, end)
                s = s.substring(end)
            }
            val fragment = s.substringAfter('#', "")
            s = s.substringBefore('#')
            val query = s.substringAfter('?', "")
            return Url(scheme, netloc, s.substringBefore('?'), query, fragment)
        }
    }
}

internal object Urls {

    /** Sahifadagi havolani to'liq manzilga aylantiradi (RFC 3986). */
    fun join(base: String, link: String): String {
        if (base.isEmpty()) return link
        if (link.isEmpty()) return base
        val b = Url.split(base)
        val u = Url.split(link)
        val scheme = u.scheme.ifEmpty { b.scheme }
        if (scheme != b.scheme || scheme != "http" && scheme != "https") return link
        if (u.netloc.isNotEmpty()) return u.copy(scheme = scheme).toString()
        if (u.path.isEmpty()) {
            return Url(scheme, b.netloc, b.path, u.query.ifEmpty { b.query }, u.fragment).toString()
        }
        val segments = if (u.path.startsWith("/")) {
            u.path.split('/')
        } else {
            val all = b.path.split('/').dropLast(1).ifEmpty { listOf("") } + u.path.split('/')
            all.filterIndexed { i, x -> i == 0 || i == all.size - 1 || x.isNotEmpty() }
        }
        val out = ArrayList<String>()
        for (x in segments) {
            if (x == "..") {
                if (out.isNotEmpty()) out.removeAt(out.size - 1)
            } else if (x != ".") {
                out.add(x)
            }
        }
        if (segments[segments.size - 1] == "." || segments[segments.size - 1] == "..") out.add("")
        return Url(scheme, b.netloc, out.joinToString("/").ifEmpty { "/" }, u.query, u.fragment).toString()
    }

    /** "kun.uz", "https://a.uz/x" - manzil; "ob havo", "salom" - qidiruv so'zi. */
    fun looksLikeUrl(s: String): Boolean {
        if (s.any { it.isWhitespace() }) return false
        if (s.startsWith("http://", true)) return s.length > 7
        if (s.startsWith("https://", true)) return s.length > 8
        val end = s.indexOfAny(charArrayOf('/', '?', '#')).let { if (it < 0) s.length else it }
        var host = s.substring(0, end)
        if (':' in host) {
            val port = host.substringAfter(':')
            if (port.length !in 1..5 || port.any { it !in '0'..'9' }) return false
            host = host.substringBefore(':')
        }
        val labels = host.split('.')
        if (labels.size < 2) return false
        if (labels.any { l -> l.isEmpty() || l.any { !it.isLetterOrDigit() && it != '-' && it != '_' } }) return false
        val last = labels[labels.size - 1]
        return last.length >= 2 && (last.all { it.isLetter() } || last.startsWith("xn--", true))
    }

    private const val KEEP = "/%:=&?~#+!$,;'@()*[]_.-"

    fun quote(s: String, keep: String = KEEP): String {
        val sb = StringBuilder(s.length)
        for (b in s.toByteArray(Charsets.UTF_8)) {
            val c = b.toInt() and 0xff
            if (c < 128 && (c.toChar() in 'a'..'z' || c.toChar() in 'A'..'Z' || c.toChar() in '0'..'9' || c.toChar() in keep)) {
                sb.append(c.toChar())
            } else {
                sb.append('%').append("0123456789ABCDEF"[c shr 4]).append("0123456789ABCDEF"[c and 15])
            }
        }
        return sb.toString()
    }

    /** So'rov parametri uchun: bo'shliq "+" bo'ladi. */
    fun form(s: String): String = quote(s, "_.-~ ").replace(' ', '+')

    fun query(params: List<Pair<String, String>>): String = params.joinToString("&") { form(it.first) + "=" + form(it.second) }

    /** To'liq, faqat ASCII manzil: kirill yoki o'zbek harfli yo'l va domenlar ham. */
    fun clean(raw: String): String {
        var u = raw
        val head = u.substringBefore(':', "")
        val scheme = head.isNotEmpty() && (head[0] in 'a'..'z' || head[0] in 'A'..'Z') &&
            head.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in "+-." }
        val portNext = head.isNotEmpty() && head.all { it.isLetterOrDigit() || it in "_.-" } &&
            u.getOrNull(head.length + 1)?.let { it in '0'..'9' } == true
        if (!scheme || portNext) u = "http://$u"
        val p = Url.split(u)
        if (p.scheme != "http" && p.scheme != "https" || p.host.isEmpty()) throw ToolError("bunday manzilni ochib bo'lmaydi")
        val port = p.port
        val host = ascii(p.host)
        if (host == null || port == -1) throw ToolError("manzil noto'g'ri")
        val netloc = (if (':' in host) "[$host]" else host) + if (port != null && port != 0) ":$port" else ""
        return Url(p.scheme, netloc, quote(p.path.ifEmpty { "/" }), quote(p.query), "").toString()
    }

    private fun ascii(host: String): String? {
        if (':' in host) return host
        val h = host.removeSuffix(".")
        if (h.split('.').any { it.isEmpty() || it.length > 63 }) return null
        if (h.all { it < '\u0080' }) return h
        return try {
            IDN.toASCII(h)
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    fun parse(query: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (pair in query.split('&')) {
            val k = uz.pult.engine.LocalApi.decode(pair.substringBefore('=')) ?: continue
            val v = uz.pult.engine.LocalApi.decode(pair.substringAfter('=', "")) ?: continue
            if (k.isNotEmpty() && k !in out) out[k] = v
        }
        return out
    }

    /** Uy tarmog'i, telefonning ichki manzillari va boshqa maxsus manzillar emasmi. */
    fun isPublic(a: InetAddress): Boolean {
        if (a.isAnyLocalAddress || a.isLoopbackAddress || a.isLinkLocalAddress || a.isSiteLocalAddress || a.isMulticastAddress) return false
        val b = a.address.map { it.toInt() and 0xff }
        if (a is Inet4Address) {
            return !(b[0] == 0 || b[0] == 100 && b[1] in 64..127 || b[0] == 192 && b[1] == 0 && b[2] == 0 ||
                b[0] == 192 && b[1] == 0 && b[2] == 2 || b[0] == 198 && b[1] in 18..19 || b[0] == 198 && b[1] == 51 && b[2] == 100 ||
                b[0] == 203 && b[1] == 0 && b[2] == 113 || b[0] >= 240)
        }
        if (a is Inet6Address) {
            if (b[0] and 0xfe == 0xfc || b[0] == 0x20 && b[1] == 0x01 && b[2] == 0x0d && b[3] == 0xb8) return false
            // ichida IPv4 turgan manzillar (64:ff9b:: - ba'zi operatorlar mobil internetda shuni ishlatadi)
            if (b.subList(0, 10).all { it == 0 } || b[0] == 0 && b[1] == 0x64 && b[2] == 0xff && b[3] == 0x9b) {
                return isPublic(InetAddress.getByAddress(a.address.copyOfRange(12, 16)))
            }
        }
        return true
    }
}
