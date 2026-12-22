package uz.pult.engine

/** Nokia yuborgan SMS: "NP1 <ctr> <buyruq> <imzo>[ <arg>]". */
data class SmsCommand(val counter: Long, val cmd: String, val sig: String, val arg: String)

sealed interface SmsParse {
    data class Ok(val command: SmsCommand) : SmsParse
    data object Malformed : SmsParse
    data object NotOurs : SmsParse
}

enum class SmsVerdict { OK, BAD_SIGNATURE, OLD_COUNTER }

object SmsProtocol {

    const val PREFIX = "NP1 "
    const val PING = "ping"
    private const val SIG_LEN = 12

    fun sign(pin: String, counter: Long, cmd: String, arg: String): String =
        PultProtocol.sha1Hex("$pin|sms|$counter|$cmd|$arg").substring(0, SIG_LEN)

    fun build(pin: String, counter: Long, cmd: String, arg: String): String {
        val base = "$PREFIX$counter $cmd ${sign(pin, counter, cmd, arg)}"
        return if (arg.isEmpty()) base else "$base $arg"
    }

    fun parse(text: String): SmsParse {
        val t = text.trim()
        if (!t.startsWith(PREFIX)) return SmsParse.NotOurs
        val parts = t.substring(PREFIX.length).split(' ', limit = 4)
        if (parts.size < 3) return SmsParse.Malformed
        val counter = parts[0].toLongOrNull() ?: return SmsParse.Malformed
        val cmd = parts[1]
        val sig = parts[2]
        val arg = if (parts.size == 4) parts[3] else ""
        val sigOk = sig.length == SIG_LEN && sig.all { it in '0'..'9' || it in 'a'..'f' }
        if (counter <= 0 || !PultProtocol.isIdValid(cmd) || !sigOk || !PultProtocol.isArgValid(arg)) {
            return SmsParse.Malformed
        }
        return SmsParse.Ok(SmsCommand(counter, cmd, sig, arg))
    }

    fun verify(c: SmsCommand, pin: String, lastCounter: Long): SmsVerdict {
        if (pin.isEmpty() || sign(pin, c.counter, c.cmd, c.arg) != c.sig) return SmsVerdict.BAD_SIGNATURE
        if (c.counter <= lastCounter) return SmsVerdict.OLD_COUNTER
        return SmsVerdict.OK
    }

    /** Raqamning oxirgi 9 ta raqami (+998 / 8 / 998 farqini yo'qotish uchun). */
    fun normalizePhone(p: String): String = p.filter { it.isDigit() }.takeLast(9)

    /** allowed: vergul bilan ajratilgan raqamlar; bo'sh bo'lsa hamma qabul qilinadi (imzo baribir tekshiriladi). */
    fun phoneMatches(sender: String, allowed: String): Boolean {
        val list = allowed.split(',').map { normalizePhone(it) }.filter { it.isNotEmpty() }
        if (list.isEmpty()) return true
        val s = normalizePhone(sender)
        return s.isNotEmpty() && s in list
    }

    /**
     * Javob SMS: "<buyruq>: <natija>" maxLen belgigacha (3 ta SMS dan oshmasligi uchun).
     * okEmpty / errorPrefix - ilovaning strings.xml dan keladi.
     */
    fun reply(cmd: String, body: String, okEmpty: String, errorPrefix: String, maxLen: Int = 300): String {
        val text = if (PultProtocol.isOk(body)) {
            // rasm (IMG base64) SMS ga sig'maydi - tashlab yuboriladi
            PultProtocol.payload(body).lines()
                .filterNot { it.startsWith("IMG ") || it.startsWith("SCR ") }
                .joinToString("\n").ifBlank { okEmpty }
        } else {
            errorPrefix + PultProtocol.errorText(body)
        }
        val full = "$cmd: " + text.replace("\r", "").trim()
        return if (full.length <= maxLen) full else full.take(maxLen - 3) + "..."
    }
}
