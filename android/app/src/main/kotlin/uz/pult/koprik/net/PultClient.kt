package uz.pult.koprik.net

import uz.pult.engine.PultProtocol
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** pult.py serveriga oddiy HTTP so'rovlar (Termux 127.0.0.1:8080 yoki kompyuter LAN manzili). */
class PultClient(private val baseUrl: () -> String) {

    /** path: "/api/..." - javob matni. Tarmoq xatosida IOException. */
    @Throws(IOException::class)
    fun get(path: String): String {
        val conn = URL(baseUrl() + path).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 5_000
            conn.readTimeout = 75_000
            conn.setRequestProperty("User-Agent", "PultKoprik/1.0")
            conn.setRequestProperty("ngrok-skip-browser-warning", "1")
            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            val body = stream?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0 || total > MAX_BODY) break
                    out.write(buf, 0, n)
                    total += n
                }
                out.toString(Charsets.UTF_8.name())
            } ?: ""
            return if (code == HttpURLConnection.HTTP_OK) body else "ERR HTTP $code"
        } finally {
            conn.disconnect()
        }
    }

    /** nonce olib, imzolab buyruqni bajaradi (SMS uchun - ko'prik PIN ni biladi). */
    @Throws(IOException::class)
    fun run(pin: String, cmd: String, arg: String): String {
        val nb = get("/api/nonce")
        val nonce = PultProtocol.parseNonce(nb) ?: return nb
        val sig = PultProtocol.sign(pin, nonce, cmd, arg)
        return get(PultProtocol.runPath(cmd, arg, nonce, sig))
    }

    companion object {
        private const val MAX_BODY = 256 * 1024
    }
}
