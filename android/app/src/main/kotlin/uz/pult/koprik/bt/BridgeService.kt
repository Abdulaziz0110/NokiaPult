package uz.pult.koprik.bt

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import uz.pult.engine.BtProtocol
import uz.pult.koprik.AppContainer
import uz.pult.koprik.PultApp
import uz.pult.koprik.R
import uz.pult.koprik.phone.LocalApiServer
import uz.pult.koprik.phone.TermuxStarter
import uz.pult.koprik.ui.MainActivity

/**
 * Nokia kutadigan xizmat. Nokia (JSR-82) RFCOMM orqali ulanadi, so'rovlariga ilovaning o'z serveri javob beradi.
 * Bluetooth o'chib-yonsa yoki xato bersa, o'zi qaytadan tinglaydi.
 */
class BridgeService : Service() {

    private val container: AppContainer get() = (application as PultApp).container
    private val workers: ExecutorService = Executors.newCachedThreadPool()

    @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
    private val signal = java.lang.Object()

    @Volatile
    private var alive = false

    @Volatile
    private var listener: BluetoothServerSocket? = null

    /** Ochiq ulanishlar: Nokia qayta ulanganda eskisi yangisidan keyin yopilishi mumkin. */
    private val links = AtomicInteger()
    private var api: LocalApiServer? = null

    private val adapter: BluetoothAdapter? by lazy { getSystemService(BluetoothManager::class.java)?.adapter }

    private val radio = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                val on = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0) == BluetoothAdapter.STATE_ON
                if (!on) closeListener()
                wake()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            container.settings.setWanted(false)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!foreground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        container.settings.boot = PultApp.boots(this)
        if (!alive) {
            alive = true
            container.bridge.set { BridgeState(on = true, visibleUntil = it.visibleUntil) }
            ContextCompat.registerReceiver(this, radio, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED)
            api = LocalApiServer(this, container, workers).also { it.start() }
            Thread({ listen() }, "nokia-kutish").start()
            workers.execute { TermuxStarter(this, container).startIfNeeded() }
        } else {
            wake()
        }
        return START_STICKY
    }

    private fun foreground(): Boolean {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, BridgeService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_bridge)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setContentIntent(open)
            .addAction(0, getString(R.string.stop), stop)
            .setOngoing(true)
            .setShowWhen(false)
            .build()
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(NOTIF_ID, n)
            }
            true
        } catch (e: SecurityException) {
            container.bridge.set { it.copy(trouble = Trouble.NO_PERMISSION) }
            false
        } catch (e: IllegalStateException) {
            container.problems.record(e)
            false
        }
    }

    // ---------------- tinglash ----------------

    private fun wake() = synchronized(signal) { signal.notifyAll() }

    private fun rest(ms: Long) = synchronized(signal) {
        try {
            if (alive) signal.wait(ms)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    private fun trouble(t: Trouble, detail: String = "") {
        if (container.bridge.state.value.trouble != t && t == Trouble.FAILED) container.log.add(getString(R.string.log_bt_error, detail))
        container.bridge.set { it.copy(trouble = t, detail = detail) }
    }

    private fun listen() {
        var pause = 2_000L
        while (alive) {
            val a = adapter
            when {
                a == null -> {
                    trouble(Trouble.NO_BLUETOOTH)
                    return
                }
                !allowed(this) -> {
                    trouble(Trouble.NO_PERMISSION)
                    rest(5_000)
                }
                !a.isEnabled -> {
                    trouble(Trouble.BLUETOOTH_OFF)
                    rest(60_000)
                }
                else -> {
                    val opened = System.currentTimeMillis()
                    val error = accept(a)
                    if (alive && error != null && a.isEnabled) {
                        if (System.currentTimeMillis() - opened > 60_000) pause = 2_000
                        trouble(Trouble.FAILED, error)
                        rest(pause)
                        pause = minOf(pause * 2, 30_000)
                    }
                }
            }
        }
    }

    /** Ulanishlarni qabul qiladi; to'xtagach sababini qaytaradi. */
    @SuppressLint("MissingPermission")
    private fun accept(a: BluetoothAdapter): String? {
        try {
            val s = a.listenUsingInsecureRfcommWithServiceRecord(BtProtocol.SERVICE_NAME, UUID.fromString(BtProtocol.SERVICE_UUID))
            listener = s
            trouble(Trouble.NONE)
            while (alive) {
                val nokia = s.accept()
                workers.execute { serve(nokia) }
            }
            return null
        } catch (e: IOException) {
            return e.message ?: e.javaClass.simpleName
        } catch (e: SecurityException) {
            return null   // ruxsat olib tashlandi: keyingi aylanishda aniqlanadi
        } finally {
            closeListener()
        }
    }

    private fun closeListener() {
        try {
            listener?.close()
        } catch (e: IOException) {
            // yopilmoqda
        }
        listener = null
    }

    @SuppressLint("MissingPermission")
    private fun serve(socket: BluetoothSocket) {
        val name = try {
            socket.remoteDevice?.name ?: socket.remoteDevice?.address
        } catch (e: SecurityException) {
            null
        } ?: getString(R.string.nokia)
        val before = container.settings.load().seenAt
        if (System.currentTimeMillis() - before > QUIET_MS) container.log.add(getString(R.string.log_bt_connected, name))
        container.settings.setSeen(name)
        links.incrementAndGet()
        container.bridge.set { it.copy(nokia = name, wrongPinAt = 0L, visibleUntil = 0L) }
        val awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pultkoprik:buyruq")
        try {
            socket.use { s ->
                val input = s.inputStream
                val output = s.outputStream
                while (alive) {
                    val line = readLine(input) ?: break
                    awake.acquire(AWAKE_MS)
                    val path = BtProtocol.parseRequest(line)
                    val body = if (path == null) "ERR " + getString(R.string.err_bad_request) else container.nokiaDoor.answer(path)
                    output.write(BtProtocol.frame(body))
                    output.flush()
                    if (awake.isHeld) awake.release()
                }
            }
        } catch (e: IOException) {
            // Nokia ulanishni yopdi yoki uzoqlashdi: odatiy holat
        } finally {
            if (awake.isHeld) awake.release()
            container.settings.setSeen(name)
            if (links.decrementAndGet() == 0) container.bridge.set { it.copy(nokia = null) }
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

    override fun onDestroy() {
        if (alive) {
            alive = false
            unregisterReceiver(radio)
        }
        closeListener()
        wake()
        api?.stop()
        api = null
        container.phone.rest()
        container.bridge.set { BridgeState() }
        workers.shutdown()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "uz.pult.koprik.STOP"
        private const val CHANNEL = "bridge"
        private const val NOTIF_ID = 7
        private const val AWAKE_MS = 90_000L
        private const val QUIET_MS = 10 * 60_000L

        /** Nokia bilan ishlash uchun Bluetooth ruxsati bormi (Android 12 dan boshlab so'raladi). */
        fun allowed(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

        /** Yoqish. Ruxsat bo'lmasa xizmat ochilmaydi: ruxsatsiz ochilgan xizmatni tizim qulatadi. */
        fun start(context: Context): Boolean {
            if (!allowed(context)) return false
            return try {
                ContextCompat.startForegroundService(context, Intent(context, BridgeService::class.java))
                true
            } catch (e: IllegalStateException) {
                false   // fondan ochishga ruxsat yo'q: ilova ochilganda yonadi
            } catch (e: SecurityException) {
                false
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BridgeService::class.java))
        }
    }
}
