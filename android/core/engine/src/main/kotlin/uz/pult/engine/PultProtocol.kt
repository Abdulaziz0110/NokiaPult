package uz.pult.engine

import java.security.MessageDigest

/**
 * NokiaPult server (pult.py) protokoli: imzo, URL kodlash, javoblarni tahlil qilish.
 * Nokia dagi PultCore bilan baytma-bayt bir xil bo'lishi shart (testlar umumiy vektorlar bilan).
 */
object PultProtocol {

    private const val HEX = "0123456789abcdef"

    fun sha1Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(text.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xff
            sb.append(HEX[v shr 4]).append(HEX[v and 0x0f])
        }
        return sb.toString()
    }

    /** imzo = sha1_hex(PIN|nonce|buyruq|arg) */
    fun sign(pin: String, nonce: String, cmd: String, arg: String): String =
        sha1Hex("$pin|$nonce|$cmd|$arg")

    /** RFC 3986: faqat A-Z a-z 0-9 - _ . ~ ochiq qoladi, qolgani %XX (UTF-8). */
    fun urlEncode(s: String): String {
        val sb = StringBuilder()
        for (b in s.toByteArray(Charsets.UTF_8)) {
            val c = b.toInt() and 0xff
            val plain = c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code || c in '0'.code..'9'.code ||
                c == '-'.code || c == '_'.code || c == '.'.code || c == '~'.code
            if (plain) {
                sb.append(c.toChar())
            } else {
                sb.append('%').append(HEX[c shr 4].uppercaseChar()).append(HEX[c and 0x0f].uppercaseChar())
            }
        }
        return sb.toString()
    }

    fun runPath(cmd: String, arg: String, nonce: String, sig: String): String =
        "/api/run?c=${urlEncode(cmd)}&a=${urlEncode(arg)}&n=${urlEncode(nonce)}&s=$sig"

    fun parseNonce(body: String): String? {
        val t = body.trim()
        return if (t.startsWith("OK ") && t.length > 3) t.substring(3).trim() else null
    }

    fun isOk(body: String): Boolean = body == "OK" || body.startsWith("OK\n") || body.startsWith("OK ")

    fun payload(body: String): String {
        val i = body.indexOf('\n')
        return if (i < 0) "" else body.substring(i + 1)
    }

    fun errorText(body: String): String = when {
        body.isEmpty() -> ""
        body.startsWith("ERR ") -> body.substring(4)
        else -> body.take(200)
    }

    /** Server bilan bir xil: harf, raqam, bo'sh joy va . , : + ' - _ (100 tagacha). */
    fun isArgValid(a: String): Boolean =
        a.length <= 100 && a.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in " _.,:+'-" }

    fun isIdValid(id: String): Boolean =
        id.length in 1..32 && id.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' || it == '-' }
}
