package uz.pult.engine

import java.io.ByteArrayOutputStream
import java.security.MessageDigest

/** PultKoprik bajaradigan telefon amallari (pult-termux.json dagi "koprik" qiymatlari). */
enum class PhoneAction(val id: String, val needsValue: Boolean = false) {
    INFO("info"),
    BATTERY("battery"),
    TORCH_ON("torch_on"),
    TORCH_OFF("torch_off"),
    RING("ring"),
    RING_STOP("ring_stop"),
    VIBRATE("vibrate"),
    VOLUME_UP("volume_up"),
    VOLUME_DOWN("volume_down"),
    VOLUME_SET("volume_set", needsValue = true),
    MUTE("mute"),
    MEDIA_PLAY_PAUSE("media_play_pause"),
    MEDIA_NEXT("media_next"),
    MEDIA_PREV("media_prev"),
    NOTIFY("notify", needsValue = true),
    SAY("say", needsValue = true),

    // Ekran boshqaruvi (Accessibility, faqat Full versiya)
    SCREEN("screen"),
    TAP("tap", needsValue = true),
    TAP_XY("tap_xy", needsValue = true),
    SWIPE("swipe", needsValue = true),
    TYPE("type", needsValue = true),
    BACK("back"),
    HOME("home"),
    RECENTS("recents"),
    NOTIFICATIONS("notifications"),
    QUICK_SETTINGS("quick_settings"),
    LOCK("lock"),
    SCREENSHOT("screenshot"),
    WAKE("wake"),
    OPEN_APP("open_app", needsValue = true),
    APPS("apps"),

    // Yandex Go taksi
    TAXI("taxi", needsValue = true),
    TAXI_CONFIRM("taxi_confirm"),
    TAXI_STATUS("taxi_status"),
    TAXI_PLACES("taxi_places"),

    // Ekran rasmi (Nokia da ko'rish) va bildirishnomalar (Telegram, Instagram...)
    SCREEN_IMAGE("screen_image"),
    NOTIF_LIST("notif_list"),
    NOTIF_OPEN("notif_open", needsValue = true),
    NOTIF_REPLY("notif_reply", needsValue = true),
    NOTIF_GET("notif_get", needsValue = true),
    NOTIF_NEW("notif_new"),

    // Jonli pult (rasm + bosish), musiqa, kamera, joylashuv
    LIVE("live", needsValue = true),
    MUSIC("music", needsValue = true),
    CAMERA("camera"),
    LOCATION("location");

    companion object {
        fun byId(id: String): PhoneAction? = entries.firstOrNull { it.id == id }
    }
}

data class LocalRequest(val pin: String, val action: String, val value: String)

sealed interface LocalParse {
    data class Ok(val request: LocalRequest) : LocalParse
    data object NotFound : LocalParse
    data object BadRequest : LocalParse
}

/**
 * pult.py -> PultKoprik lokal API (faqat 127.0.0.1:8081):
 *   GET /act?k=<PIN>&a=<amal>&v=<qiymat> HTTP/1.x
 * Javob matni: "OK\n<matn>" yoki "ERR <sabab>".
 */
object LocalApi {
    const val PORT = 8081
    const val MAX_VALUE = 400

    fun parse(requestLine: String): LocalParse {
        val parts = requestLine.trim().split(' ')
        if (parts.size < 2 || parts[0] != "GET") return LocalParse.BadRequest
        val target = parts[1]
        val path = target.substringBefore('?')
        if (path != "/act") return LocalParse.NotFound
        val params = parseQuery(if ('?' in target) target.substringAfter('?') else "")
            ?: return LocalParse.BadRequest
        val value = params["v"].orEmpty()
        if (value.length > MAX_VALUE) return LocalParse.BadRequest
        return LocalParse.Ok(LocalRequest(params["k"].orEmpty(), params["a"].orEmpty(), value))
    }

    /** "a=1&b=x%20y+z" -> {a=1, b="x y z"}. Noto'g'ri %-kodlashda null. */
    fun parseQuery(q: String): Map<String, String>? {
        val out = LinkedHashMap<String, String>()
        if (q.isEmpty()) return out
        for (pair in q.split('&')) {
            if (pair.isEmpty()) continue
            val k = decode(pair.substringBefore('=')) ?: return null
            val v = decode(if ('=' in pair) pair.substringAfter('=') else "") ?: return null
            out[k] = v
        }
        return out
    }

    fun decode(s: String): String? {
        val bytes = ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '+' -> {
                    bytes.write(' '.code)
                    i++
                }
                c == '%' -> {
                    if (i + 2 >= s.length) return null
                    val hi = Character.digit(s[i + 1], 16)
                    val lo = Character.digit(s[i + 2], 16)
                    if (hi < 0 || lo < 0) return null
                    bytes.write(hi * 16 + lo)
                    i += 3
                }
                else -> {
                    val b = c.toString().toByteArray(Charsets.UTF_8)
                    bytes.write(b, 0, b.size)
                    i++
                }
            }
        }
        return bytes.toString(Charsets.UTF_8.name())
    }

    /** PIN ni vaqtga bog'liq bo'lmagan usulda solishtirish. Bo'sh PIN hech qachon to'g'ri emas. */
    fun pinMatches(given: String, expected: String): Boolean {
        if (expected.isEmpty()) return false
        return MessageDigest.isEqual(given.toByteArray(Charsets.UTF_8), expected.toByteArray(Charsets.UTF_8))
    }

    /** "0".."100" -> 0..100, aks holda null. */
    fun parsePercent(v: String): Int? = v.trim().toIntOrNull()?.takeIf { it in 0..100 }

    fun ok(text: String): String = if (text.isEmpty()) "OK" else "OK\n$text"

    fun err(reason: String): String = "ERR $reason"

    /** Oddiy HTTP/1.0 javob (matn UTF-8). */
    fun httpResponse(status: Int, body: String): ByteArray {
        val b = body.toByteArray(Charsets.UTF_8)
        val reason = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            else -> "Not Found"
        }
        val head = "HTTP/1.0 $status $reason\r\nContent-Type: text/plain; charset=utf-8\r\n" +
            "Content-Length: ${b.size}\r\nConnection: close\r\n\r\n"
        return head.toByteArray(Charsets.US_ASCII) + b
    }

    /** Hajmni o'qiladigan ko'rinishga: 1536 MB -> "1.5 GB" (butun sonli arifmetika). */
    fun formatMb(mb: Long): String =
        if (mb < 1024) "$mb MB" else "${mb / 1024}.${(mb % 1024) * 10 / 1024} GB"

    /** Uptime: millisekund -> "2 <dayWord> 3:05" yoki "3:05" (dayWord ilovaning strings.xml dan). */
    fun formatUptime(ms: Long, dayWord: String): String {
        val totalMin = ms / 60_000
        val days = totalMin / (60 * 24)
        val h = (totalMin / 60) % 24
        val m = totalMin % 60
        val hm = "$h:${m.toString().padStart(2, '0')}"
        return if (days > 0) "$days $dayWord $hm" else hm
    }
}
