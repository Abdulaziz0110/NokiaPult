package uz.pult.server

/**
 * Kichik JSON o'quvchi va yozuvchi (qo'shimcha kutubxonasiz, telefonda ham, testda ham bir xil).
 * Qiymatlar: Map, List, String, Long, Double, Boolean, null.
 */
object Json {

    class Bad(message: String) : Exception(message)

    fun parse(text: String): Any? {
        val r = Reader(text)
        val v = r.value(0)
        r.space()
        if (r.i != text.length) throw Bad("ortiqcha matn: ${r.i}")
        return v
    }

    /** Buzuq matnda null. */
    fun parseOrNull(text: String): Any? = try {
        parse(text)
    } catch (e: Bad) {
        null
    }

    private class Reader(val s: String) {
        var i = 0

        fun space() {
            while (i < s.length && (s[i] == ' ' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t')) i++
        }

        private fun fail(): Nothing = throw Bad("JSON xato: $i")

        private fun take(word: String, v: Any?): Any? {
            if (!s.startsWith(word, i)) fail()
            i += word.length
            return v
        }

        fun value(depth: Int): Any? {
            if (depth > 100) fail()
            space()
            if (i >= s.length) fail()
            return when (s[i]) {
                '{' -> obj(depth)
                '[' -> list(depth)
                '"' -> string()
                't' -> take("true", true)
                'f' -> take("false", false)
                'n' -> take("null", null)
                else -> number()
            }
        }

        private fun obj(depth: Int): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            i++
            space()
            if (i < s.length && s[i] == '}') {
                i++
                return out
            }
            while (true) {
                space()
                if (i >= s.length || s[i] != '"') fail()
                val k = string()
                space()
                if (i >= s.length || s[i] != ':') fail()
                i++
                out[k] = value(depth + 1)
                space()
                if (i >= s.length) fail()
                if (s[i] == ',') {
                    i++
                    continue
                }
                if (s[i] != '}') fail()
                i++
                return out
            }
        }

        private fun list(depth: Int): List<Any?> {
            val out = ArrayList<Any?>()
            i++
            space()
            if (i < s.length && s[i] == ']') {
                i++
                return out
            }
            while (true) {
                out.add(value(depth + 1))
                space()
                if (i >= s.length) fail()
                if (s[i] == ',') {
                    i++
                    continue
                }
                if (s[i] != ']') fail()
                i++
                return out
            }
        }

        private fun string(): String {
            val sb = StringBuilder()
            i++
            while (true) {
                if (i >= s.length) fail()
                val c = s[i++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> {
                        if (i >= s.length) fail()
                        when (val e = s[i++]) {
                            '"', '\\', '/' -> sb.append(e)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000c')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) fail()
                                val code = s.substring(i, i + 4).toIntOrNull(16) ?: fail()
                                i += 4
                                sb.append(code.toChar())
                            }
                            else -> fail()
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }

        private fun number(): Any {
            val from = i
            while (i < s.length && (s[i] in '0'..'9' || s[i] in "+-.eE")) i++
            val t = s.substring(from, i)
            if (t.isEmpty()) fail()
            t.toLongOrNull()?.let { return it }
            return t.toDoubleOrNull() ?: fail()
        }
    }

    fun write(v: Any?): String = StringBuilder().also { put(it, v) }.toString()

    private fun put(out: StringBuilder, v: Any?) {
        when (v) {
            null -> out.append("null")
            is Boolean, is Int, is Long, is Double -> out.append(v.toString())
            is Map<*, *> -> {
                out.append('{')
                var first = true
                for ((k, x) in v) {
                    if (!first) out.append(',')
                    first = false
                    quote(out, k.toString())
                    out.append(':')
                    put(out, x)
                }
                out.append('}')
            }
            is Iterable<*> -> {
                out.append('[')
                var first = true
                for (x in v) {
                    if (!first) out.append(',')
                    first = false
                    put(out, x)
                }
                out.append(']')
            }
            else -> quote(out, v.toString())
        }
    }

    private fun quote(out: StringBuilder, s: String) {
        out.append('"')
        for (c in s) {
            when {
                c == '"' -> out.append("\\\"")
                c == '\\' -> out.append("\\\\")
                c == '\n' -> out.append("\\n")
                c == '\r' -> out.append("\\r")
                c == '\t' -> out.append("\\t")
                c < ' ' -> out.append("\\u").append(c.code.toString(16).padStart(4, '0'))
                else -> out.append(c)
            }
        }
        out.append('"')
    }
}

/** JSON ichidan ehtiyotkor o'qish: turi mos kelmasa null. */
internal fun Any?.at(key: String): Any? = (this as? Map<*, *>)?.get(key)
internal fun Any?.at(index: Int): Any? = (this as? List<*>)?.getOrNull(index)
internal fun Any?.text(): String? = this as? String
internal fun Any?.items(): List<*>? = this as? List<*>
internal fun Any?.double(): Double? = (this as? Number)?.toDouble()
internal fun Any?.int(): Int? = when (this) {
    is Long -> if (this in Int.MIN_VALUE..Int.MAX_VALUE) toInt() else null
    is Int -> this
    else -> null
}
