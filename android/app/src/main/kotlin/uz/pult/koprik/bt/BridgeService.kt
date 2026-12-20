package uz.pult.koprik.bt

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uz.pult.engine.BtProtocol
import uz.pult.koprik.PultApp
import uz.pult.koprik.R
import uz.pult.koprik.control.ControlActions
import uz.pult.koprik.control.ControlBridge
import uz.pult.koprik.phone.LocalApiServer
import uz.pult.koprik.phone.PhoneActions
import uz.pult.koprik.ui.MainActivity
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Bluetooth ko'prik: Nokia (JSR-82) RFCOMM orqali ulanadi, so'rovlar pult.py ga HTTP orqali uzatiladi.
 * PIN tekshiruvi pult.py da (Nokia imzolaydi), ko'prik faqat /api/ yo'llarini o'tkazadi.
 */
class BridgeService : Service() {

    @Volatile
    private var serverSocket: BluetoothServerSocket? = null

    @Volatile
    private var running = false
    private var acceptThread: Thread? = null
    private val workers: ExecutorService = Executors.newCachedThreadPool()
    private var actions: PhoneActions? = null

    @Volatile
    private var termuxChecked = false
    private var api: LocalApiServer? = null

    private val container get() = (application as PultApp).container

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!goForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        state.value = true
        startLocalApi()
        if (!termuxChecked) {
            termuxChecked = true
            workers.execute { autoTermux() }
        }
        if (!running) {
            startServer()
        }
        return START_STICKY
    }

    private fun goForeground(): Boolean {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, BridgeService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_bridge)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setContentIntent(open)
            .addAction(0, getString(R.string.notif_stop), stop)
            .setOngoing(true)
            .build()
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(NOTIF_ID, n)
            }
            true
        } catch (e: SecurityException) {
            log(getString(R.string.log_bt_no_permission))
            false
        } catch (e: IllegalStateException) {
            log(getString(R.string.log_bt_error, e.message ?: e.javaClass.simpleName))
            false
        }
    }

    private fun serverAlive(): Boolean = try {
        container.client.get("/api/ping").startsWith("OK")
    } catch (e: IOException) {
        false
    }

    private fun sleepQuietly(ms: Long): Boolean = try {
        Thread.sleep(ms)
        true
    } catch (e: InterruptedException) {
        Thread.currentThread().interrupt()
        false
    }

    /**
     * Server (Termux) ishlamayotgan bo'lsa, Termux ni ochib beradi - Termux ochilganda server o'zi yonadi
     * (yangilash.sh ~/.bashrc ga avtostart qo'shgan). Fondan ilova ochish uchun ekran boshqaruvi kerak (Full).
     */
    private fun autoTermux() {
        if (!container.settings.load().autoTermux || serverAlive()) return
        var c = ControlBridge.control
        var waited = 0L
        while (c == null && waited < 90_000L) {
            if (!sleepQuietly(3_000L)) return
            waited += 3_000L
            c = ControlBridge.control
        }
        if (c == null) {
            log(getString(R.string.log_termux_need_manual))
            return
        }
        if (serverAlive()) return
        val intent = packageManager.getLaunchIntentForPackage(TERMUX)
        if (intent == null) {
            log(getString(R.string.log_termux_not_installed))
            return
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!c.launch(intent)) {
            log(getString(R.string.log_termux_need_manual))
            return
        }
        log(getString(R.string.log_termux_opening))
        if (!sleepQuietly(12_000L)) return
        c.global(AccessibilityService.GLOBAL_ACTION_HOME)
        log(getString(if (serverAlive()) R.string.log_termux_server_ok else R.string.log_termux_server_down))
    }

    /** Telefon amallari uchun lokal API (pult.py -> 127.0.0.1:8081). Bluetooth dan mustaqil ishlaydi. */
    private fun startLocalApi() {
        if (api != null) return
        val a = PhoneActions(this, ControlActions(this, container.settings))
        val server = LocalApiServer(
            actions = a,
            pin = { container.settings.load().pin },
            workers = workers,
            texts = LocalApiServer.Texts(
                badRequest = getString(R.string.api_err_bad_request),
                badPin = getString(R.string.api_err_pin),
                badAction = getString(R.string.api_err_action),
                needsValue = getString(R.string.api_err_value),
                started = { port -> getString(R.string.log_api_started, port) },
                error = { msg -> getString(R.string.log_api_error, msg) },
                run = { id -> getString(R.string.log_api_run, id) },
            ),
            log = { log(it) },
        )
        if (server.start()) {
            actions = a
            api = server
        } else {
            a.shutdown()
        }
    }

    private fun hasConnectPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun startServer() {
        if (!hasConnectPermission()) {
            log(getString(R.string.log_bt_no_permission))
            return
        }
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null) {
            log(getString(R.string.log_bt_no_adapter))
            return
        }
        if (!adapter.isEnabled) {
            log(getString(R.string.log_bt_disabled))
            return
        }
        val ss = try {
            adapter.listenUsingInsecureRfcommWithServiceRecord(
                BtProtocol.SERVICE_NAME, UUID.fromString(BtProtocol.SERVICE_UUID)
            )
        } catch (e: IOException) {
            log(getString(R.string.log_bt_error, e.message ?: e.javaClass.simpleName))
            return
        } catch (e: SecurityException) {
            log(getString(R.string.log_bt_no_permission))
            return
        }
        serverSocket = ss
        running = true
        log(getString(R.string.log_bt_started))
        acceptThread = Thread({ acceptLoop(ss) }, "bt-accept").also { it.start() }
    }

    private fun acceptLoop(ss: BluetoothServerSocket) {
        while (running) {
            val socket = try {
                ss.accept()
            } catch (e: IOException) {
                if (running) log(getString(R.string.log_bt_error, e.message ?: e.javaClass.simpleName))
                break
            }
            workers.execute { serve(socket) }
        }
        running = false
    }

    @SuppressLint("MissingPermission")
    private fun serve(socket: BluetoothSocket) {
        val who = try {
            socket.remoteDevice?.name ?: socket.remoteDevice?.address ?: "?"
        } catch (e: SecurityException) {
            "?"
        }
        log(getString(R.string.log_bt_connected, who))
        try {
            socket.use { s ->
                val input = s.inputStream
                val output = s.outputStream
                while (running) {
                    val line = readLine(input) ?: break
                    val path = BtProtocol.parseRequest(line)
                    val body = if (path == null) {
                        "ERR " + getString(R.string.err_bad_request)
                    } else {
                        BtProtocol.commandOf(path)?.let { log(getString(R.string.log_bt_run, it)) }
                        try {
                            container.client.get(path)
                        } catch (e: IOException) {
                            "ERR " + getString(R.string.err_server_unreachable, e.message ?: e.javaClass.simpleName)
                        }
                    }
                    output.write(BtProtocol.frame(body))
                    output.flush()
                }
            }
        } catch (e: IOException) {
            // Nokia ulanishni yopdi - odatiy holat
        }
    }

    private fun readLine(input: InputStream): String? {
        val buf = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return if (buf.size() == 0) null else buf.toString(Charsets.US_ASCII.name())
            if (b == '\n'.code) return buf.toString(Charsets.US_ASCII.name())
            if (buf.size() >= BtProtocol.MAX_LINE) throw IOException("line too long")
            buf.write(b)
        }
    }

    private fun log(text: String) {
        workers.execute { container.log.add(text) }
    }

    override fun onDestroy() {
        running = false
        state.value = false
        try {
            serverSocket?.close()
        } catch (e: IOException) {
            // yopilmoqda
        }
        serverSocket = null
        api?.stop()
        api = null
        actions?.shutdown()
        actions = null
        container.log.let { repo ->
            val msg = getString(R.string.log_bt_stopped)
            Thread { repo.add(msg) }.start()
        }
        workers.shutdown()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "uz.pult.koprik.STOP"
        const val TERMUX = "com.termux"
        private const val CHANNEL = "bridge"
        private const val NOTIF_ID = 7

        private val state = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = state.asStateFlow()

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, BridgeService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BridgeService::class.java))
        }
    }
}
