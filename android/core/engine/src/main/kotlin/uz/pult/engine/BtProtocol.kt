package uz.pult.engine

/**
 * Nokia <-> PultKoprik Bluetooth protokoli.
 * So'rov: "GET /api/...\n" (ASCII). Javob: "<uzunlik>\n" + UTF-8 baytlar.
 */
object BtProtocol {

    /** Nokia: "6e6f6b6961706f6c7400000000000001" (BtLink.SERVICE_UUID). */
    const val SERVICE_UUID = "6e6f6b69-6170-6f6c-7400-000000000001"
    const val SERVICE_NAME = "NokiaPult"
    const val MAX_LINE = 1024

    private val PATH_RE = Regex("^/api/(ping|nonce|list|run)(\\?[A-Za-z0-9%._~&=+\\-]*)?$")

    /** To'g'ri so'rov bo'lsa server yo'lini qaytaradi, aks holda null. */
    fun parseRequest(line: String): String? {
        val t = line.trimEnd('\r', '\n')
        if (!t.startsWith("GET ")) return null
        val path = t.substring(4)
        return if (PATH_RE.matches(path)) path else null
    }

    fun frame(body: String): ByteArray {
        val b = body.toByteArray(Charsets.UTF_8)
        val head = "${b.size}\n".toByteArray(Charsets.US_ASCII)
        return head + b
    }

    /** Jurnal uchun: run so'rovidan buyruq nomi ("c=" parametri), boshqa so'rovlar uchun null. */
    fun commandOf(path: String): String? {
        if (!path.startsWith("/api/run?")) return null
        return path.substringAfter('?').split('&')
            .firstOrNull { it.startsWith("c=") }
            ?.substring(2)
            ?.takeIf { PultProtocol.isIdValid(it) }
    }
}
