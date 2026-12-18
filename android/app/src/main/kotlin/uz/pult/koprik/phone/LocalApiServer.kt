package uz.pult.koprik.phone

import uz.pult.engine.LocalApi
import uz.pult.engine.LocalParse
import uz.pult.engine.PhoneAction
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ExecutorService

/**
 * Faqat 127.0.0.1 da tinglaydigan kichik HTTP server: pult.py (Termux) shu orqali telefon amallarini so'raydi.
 * Har bir so'rov PIN bilan tekshiriladi (boshqa ilovalar PIN ni bilmaydi).
 */
class LocalApiServer(
    private val actions: PhoneActions,
    private val pin: () -> String,
    private val workers: ExecutorService,
    private val texts: Texts,
    private val log: (String) -> Unit,
) {
    /** Javob/jurnal matnlari (strings.xml dan, xizmat beradi). */
    data class Texts(
        val badRequest: String,
        val badPin: String,
        val badAction: String,
        val needsValue: String,
        val started: (Int) -> String,
        val error: (String) -> String,
        val run: (String) -> String,
    )

    @Volatile
    private var socket: ServerSocket? = null

    fun start(): Boolean {
        if (socket != null) return true
        val ss = try {
            ServerSocket(LocalApi.PORT, 8, InetAddress.getByName("127.0.0.1"))
        } catch (e: IOException) {
            log(texts.error(e.message ?: e.javaClass.simpleName))
            return false
        }
        socket = ss
        log(texts.started(LocalApi.PORT))
        Thread({ loop(ss) }, "local-api").start()
        return true
    }

    private fun loop(ss: ServerSocket) {
        while (!ss.isClosed) {
            val s = try {
                ss.accept()
            } catch (e: IOException) {
                break
            }
            workers.execute { handle(s) }
        }
    }

    private fun handle(s: Socket) {
        try {
            s.use { sock ->
                sock.soTimeout = 10_000
                val input = sock.getInputStream()
                val line = readLine(input) ?: return
                // sarlavhalarni o'tkazib yuboramiz (bo'sh qatorgacha)
                var headers = 0
                while (headers < 50) {
                    val h = readLine(input) ?: break
                    if (h.isEmpty()) break
                    headers++
                }
                val (status, body) = respond(line)
                sock.getOutputStream().apply {
                    write(LocalApi.httpResponse(status, body))
                    flush()
                }
            }
        } catch (e: IOException) {
            // mijoz uzildi
        }
    }

    private fun respond(line: String): Pair<Int, String> {
        return when (val p = LocalApi.parse(line)) {
            LocalParse.NotFound -> 404 to LocalApi.err(texts.badRequest)
            LocalParse.BadRequest -> 400 to LocalApi.err(texts.badRequest)
            is LocalParse.Ok -> {
                val r = p.request
                if (!LocalApi.pinMatches(r.pin, pin())) return 200 to LocalApi.err(texts.badPin)
                val action = PhoneAction.byId(r.action) ?: return 200 to LocalApi.err(texts.badAction)
                if (action.needsValue && r.value.isBlank()) return 200 to LocalApi.err(texts.needsValue)
                log(texts.run(action.id))
                200 to actions.run(action, r.value)
            }
        }
    }

    private fun readLine(input: InputStream): String? {
        val buf = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return if (buf.size() == 0) null else buf.toString(Charsets.UTF_8.name())
            if (b == '\n'.code) return buf.toString(Charsets.UTF_8.name()).trimEnd('\r')
            if (buf.size() >= MAX_LINE) throw IOException("line too long")
            buf.write(b)
        }
    }

    fun stop() {
        try {
            socket?.close()
        } catch (e: IOException) {
            // yopilmoqda
        }
        socket = null
    }

    companion object {
        private const val MAX_LINE = 2048
    }
}
