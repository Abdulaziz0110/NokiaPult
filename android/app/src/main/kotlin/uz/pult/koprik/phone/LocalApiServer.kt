package uz.pult.koprik.phone

import android.content.Context
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ExecutorService
import java.util.concurrent.RejectedExecutionException
import uz.pult.engine.LocalApi
import uz.pult.engine.LocalParse
import uz.pult.engine.PhoneAction
import uz.pult.koprik.AppContainer
import uz.pult.koprik.R

/**
 * Termux dagi pult.py uchun eshik (faqat 127.0.0.1): Nokia uzoqdan, internet orqali ulanganda telefon amallari shu yerdan o'tadi.
 * Har bir so'rov PIN bilan tekshiriladi.
 */
class LocalApiServer(private val context: Context, private val container: AppContainer, private val workers: ExecutorService, private val port: Int = LocalApi.PORT) {

    @Volatile
    private var socket: ServerSocket? = null

    fun start() {
        val ss = try {
            ServerSocket(port, 8, InetAddress.getByName("127.0.0.1"))
        } catch (e: IOException) {
            return   // port band: Bluetooth orqali ishlash bunga bog'liq emas
        }
        socket = ss
        Thread({ loop(ss) }, "local-api").start()
    }

    private fun loop(ss: ServerSocket) {
        while (!ss.isClosed) {
            try {
                val s = ss.accept()
                workers.execute { handle(s) }
            } catch (e: IOException) {
                return
            } catch (e: RejectedExecutionException) {
                return
            }
        }
    }

    private fun handle(s: Socket) {
        try {
            s.use { sock ->
                sock.soTimeout = 10_000
                val input = sock.getInputStream()
                val line = readLine(input) ?: return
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
            // so'rovchi uzildi
        }
    }

    private fun respond(line: String): Pair<Int, String> = when (val p = LocalApi.parse(line)) {
        LocalParse.NotFound -> 404 to LocalApi.err(context.getString(R.string.err_bad_request))
        LocalParse.BadRequest -> 400 to LocalApi.err(context.getString(R.string.err_bad_request))
        is LocalParse.Ok -> {
            val r = p.request
            val action = PhoneAction.byId(r.action)
            200 to when {
                !LocalApi.pinMatches(r.pin, container.settings.load().pin) -> LocalApi.err(context.getString(R.string.api_err_pin))
                action == null -> LocalApi.err(context.getString(R.string.api_err_action))
                action.needsValue && r.value.isBlank() -> LocalApi.err(context.getString(R.string.api_err_value))
                else -> container.phone.act(action.id, r.value)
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

    private companion object {
        const val MAX_LINE = 4096
    }
}
