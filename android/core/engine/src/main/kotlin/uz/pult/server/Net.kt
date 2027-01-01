package uz.pult.server

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.zip.GZIPInputStream
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import java.util.zip.ZipException

/** Sayt javob bermadi yoki ulanib bo'lmadi: boshqa yo'l bilan urinib ko'rish mumkin. */
internal class NoAnswer(message: String) : ToolError(message)

/** Server xato kodini qaytardi. */
internal class HttpCode(val code: Int, val body: String) : IOException("HTTP $code")

internal class Reply(val url: String, val type: String, val encoding: String, val length: String, val body: ByteArray)

/** Internetdan olish. Yo'naltirishlar qo'lda kuzatiladi: har birining manzili [allow] da tekshiriladi. */
@Suppress("DEPRECATION") // URL(...): URI ba'zi haqiqiy manzillarni qabul qilmaydi
internal object Net {
    private const val MAX_REDIRECTS = 10

    fun get(
        start: String,
        headers: Map<String, String>,
        timeoutMs: Int,
        maxBytes: Int,
        next: (String) -> String = { it },
        allow: (String) -> Unit = {},
    ): Reply {
        var url = start
        allow(url)
        repeat(MAX_REDIRECTS + 1) {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = timeoutMs
                c.readTimeout = timeoutMs
                for ((k, v) in headers) c.setRequestProperty(k, v)
                val code = c.responseCode
                val to = c.getHeaderField("Location")
                if (code in setOf(301, 302, 303, 307, 308) && !to.isNullOrEmpty()) {
                    url = next(Urls.join(url, to))
                    allow(url)
                    return@repeat
                }
                if (code >= 400) throw HttpCode(code, c.errorStream?.use { String(read(it, 64 * 1024), Charsets.UTF_8) }.orEmpty())
                return Reply(
                    url, c.contentType.orEmpty(), c.contentEncoding.orEmpty(), c.getHeaderField("Content-Length").orEmpty(),
                    c.inputStream.use { read(it, maxBytes) },
                )
            } finally {
                c.disconnect()
            }
        }
        throw IOException("yo'naltirish ko'p")
    }

    fun post(url: String, headers: Map<String, String>, body: String, timeoutMs: Int, maxBytes: Int): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.instanceFollowRedirects = false
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            for ((k, v) in headers) c.setRequestProperty(k, v)
            val data = body.toByteArray(Charsets.UTF_8)
            c.setFixedLengthStreamingMode(data.size)
            c.outputStream.use { it.write(data) }
            val code = c.responseCode
            if (code >= 300) throw HttpCode(code, c.errorStream?.use { String(read(it, 64 * 1024), Charsets.UTF_8) }.orEmpty())
            return String(c.inputStream.use { read(it, maxBytes) }, Charsets.UTF_8)
        } finally {
            c.disconnect()
        }
    }

    fun read(input: InputStream, max: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (out.size() < max) {
            val n = input.read(buf, 0, minOf(buf.size, max - out.size()))
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    /** gzip/deflate ni ochadi. Oxiri kesilgan bo'lsa, ochilgan qismi qaytadi. */
    fun unpack(data: ByteArray, encoding: String, max: Int): ByteArray {
        val enc = encoding.lowercase()
        val gzip = enc == "gzip" || data.size > 2 && data[0] == 0x1f.toByte() && data[1] == 0x8b.toByte()
        if (!gzip && enc != "deflate") return data
        if (gzip) return inflate(max) { GZIPInputStream(data.inputStream()) } ?: throw ToolError("sahifa buzilib keldi")
        return inflate(max) { InflaterInputStream(data.inputStream()) }
            ?: inflate(max) { InflaterInputStream(data.inputStream(), Inflater(true)) }
            ?: throw ToolError("sahifa buzilib keldi")
    }

    private fun inflate(max: Int, open: () -> InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        try {
            open().use { input ->
                val buf = ByteArray(16 * 1024)
                while (out.size() < max) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                }
            }
        } catch (e: EOFException) {
            if (out.size() == 0) return null
        } catch (e: ZipException) {
            return null
        }
        return out.toByteArray()
    }

    /** Oddiy xizmatlar (ob-havo, kurs...) uchun: matn yoki tushunarli xato. */
    fun text(url: String, params: List<Pair<String, String>> = emptyList()): String {
        val full = if (params.isEmpty()) url else url + (if ('?' in url) "&" else "?") + Urls.query(params)
        try {
            return String(get(full, mapOf("User-Agent" to AGENT, "Accept-Language" to "uz,en"), 15_000, 1024 * 1024).body, Charsets.UTF_8)
        } catch (e: HttpCode) {
            throw ToolError("sayt xatosi HTTP ${e.code}")
        } catch (e: IOException) {
            throw ToolError("saytga ulanib bo'lmadi (Redmi da internet bormi?)")
        }
    }

    fun json(url: String, params: List<Pair<String, String>> = emptyList()): Any? = try {
        Json.parse(text(url, params))
    } catch (e: Json.Bad) {
        throw ToolError("sayt javobini o'qib bo'lmadi")
    }

    fun isTimeout(e: IOException): Boolean = e is SocketTimeoutException

    const val AGENT = "PultKoprik/3.0 (Android)"
}
