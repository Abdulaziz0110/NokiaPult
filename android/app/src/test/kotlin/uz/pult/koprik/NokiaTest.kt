package uz.pult.koprik

import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.InputStream
import java.io.OutputStream
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import uz.pult.engine.PultProtocol
import uz.pult.koprik.bt.BootReceiver
import uz.pult.koprik.bt.BridgeService
import uz.pult.koprik.bt.Trouble
import uz.pult.koprik.ui.Grants

/** Soxta Nokia: haqiqiy NokiaPult.jar yuboradigan baytlarni yuboradi va javobni o'qiydi. */
class FakeNokia(private val to: OutputStream, private val from: InputStream) {
    fun ask(path: String): String {
        to.write("GET $path\n".toByteArray(Charsets.US_ASCII))
        to.flush()
        return read()
    }

    fun read(): String {
        val size = StringBuilder()
        while (true) {
            val b = from.read()
            check(b >= 0) { "ulanish uzildi" }
            if (b == '\n'.code) break
            size.append(b.toChar())
        }
        val data = ByteArray(size.toString().toInt())
        var n = 0
        while (n < data.size) n += from.read(data, n, data.size - n)
        return String(data, Charsets.UTF_8)
    }

    fun code(): String = ask("/api/nonce").removePrefix("OK ")
    fun run(pin: String, id: String, arg: String = ""): String = code().let { n -> ask(PultProtocol.runPath(id, arg, n, PultProtocol.sign(pin, n, id, arg))) }
    fun list(pin: String): List<String> = code().let { n -> ask("/api/list?n=$n&s=" + PultProtocol.sign(pin, n, "list", "")) }.split('\n')
    fun hangUp() = to.close()
}

/** Ko'prik xizmati: Bluetooth holati, Nokia ulanishi, buyruqlar va holat ekrani. */
@RunWith(AndroidJUnit4::class)
@Config(application = TestApp::class)
class NokiaTest {
    private val app: TestApp = ApplicationProvider.getApplicationContext()
    private val c get() = app.container
    private val radio: BluetoothAdapter get() = app.getSystemService(BluetoothManager::class.java).adapter
    private var service: ServiceController<BridgeService>? = null
    private val pin get() = c.settings.load().pin

    @Before
    fun start() {
        shadowOf(app).grantPermissions(*Grants.bluetooth)
    }

    @After
    fun stop() {
        service?.destroy()
    }

    @Suppress("DEPRECATION")
    private fun radio(on: Boolean) {
        shadowOf(radio).setEnabled(on)
        app.sendBroadcast(Intent(BluetoothAdapter.ACTION_STATE_CHANGED).putExtra(BluetoothAdapter.EXTRA_STATE, if (on) BluetoothAdapter.STATE_ON else BluetoothAdapter.STATE_OFF))
        shadowOf(Looper.getMainLooper()).idle()
        // Haqiqiy telefonda yopilgan soket kutayotgan accept() ni o'zi uyg'otadi, soxtasi - yo'q
        if (!on) Thread.getAllStackTraces().filter { (t, s) -> t.name == "nokia-kutish" && s.any { it.methodName == "accept" } }.keys.forEach { it.interrupt() }
    }

    private fun run() {
        service = Robolectric.buildService(BridgeService::class.java, Intent(app, BridgeService::class.java)).create().startCommand(0, 1)
    }

    private fun until(what: String, f: () -> Boolean) {
        val end = System.currentTimeMillis() + 8_000
        while (!f()) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
            if (System.currentTimeMillis() > end) throw AssertionError("$what: ${c.bridge.state.value}")
            Thread.sleep(10)
        }
    }

    private fun listener(): BluetoothServerSocket? =
        service?.get()?.let { s -> BridgeService::class.java.getDeclaredField("listener").apply { isAccessible = true }.get(s) as BluetoothServerSocket? }

    private fun connect(name: String = "Nokia C2-01"): FakeNokia {
        until("tinglash") { listener() != null && c.bridge.state.value.ready }
        val device = radio.getRemoteDevice("5C:40:71:4A:B2:F0")
        shadowOf(device).setName(name)
        val socket = shadowOf(listener()).deviceConnected(device)
        return FakeNokia(shadowOf(socket).inputStreamFeeder, shadowOf(socket).outputStreamSink)
    }

    @Test
    fun nokiaConnectsAndCommands() {
        radio(true)
        run()
        val nokia = connect()
        until("ulandi") { c.bridge.state.value.nokia == "Nokia C2-01" }
        assertEquals("OK NokiaPult 3.0", nokia.ask("/api/ping"))
        val rows = nokia.list(pin)
        assertTrue("${rows.size}", rows.size > if (BuildConfig.FULL) 60 else 35)
        assertEquals(BuildConfig.FULL, rows.any { it.startsWith("taksi\tTaksi chaqirish\t1\tTaksi\tuy|ish|bozor") })
        assertEquals("OK\nkod=0\nBatareya: 87%, quvvatlanmayapti, 31.4 °C", nokia.run(pin, "batareya"))
        assertEquals("OK\nkod=0\n200+15% = 230", nokia.run(pin, "hisob", "200+15%"))
        // Bluetooth versiyasida ekran buyruqlari umuman yo'q
        assertTrue(nokia.run(pin, "qulflash").startsWith(if (BuildConfig.FULL) "ERR Ekran boshqaruvi" else "ERR buyruq topilmadi"))
        assertEquals("ERR noto'g'ri so'rov", nokia.ask("/etc/passwd"))
        until("jurnal") { c.log.entries.value.size >= if (BuildConfig.FULL) 4 else 3 }
        val log = c.log.entries.value.map { it.text }.dropWhile { it.startsWith(if (BuildConfig.FULL) "\u2717 Ekranni qulflash - Ekran" else "\u2717 qulflash - buyruq") }
        assertEquals(log.toString(), listOf("\u2713 Kalkulyator (200+15%): 200+15%", "\u2713 Batareya"), log.take(2))
        nokia.hangUp()
        until("uzildi") { c.bridge.state.value.nokia == null }
        assertEquals("Nokia C2-01", c.settings.load().seenName)
        assertTrue(c.bridge.state.value.ready)
        // qaytadan ulanadi
        assertEquals("OK NokiaPult 3.0", connect().ask("/api/ping"))
    }

    @Test
    fun hiddenCommandsAndOwnModesReachNokia() {
        radio(true)
        run()
        c.settings.setShown("tebran", false)
        c.settings.setModes(c.commands.readyModes + uz.pult.koprik.data.Mode("rejim_1", "Uydan chiqish", listOf(uz.pult.server.Step("fonar_off", ""), uz.pult.server.Step("qulflash", ""))))
        val nokia = connect()
        val rows = nokia.list(pin)
        assertFalse(rows.any { it.startsWith("tebran\t") })
        assertEquals("ERR buyruq topilmadi", nokia.run(pin, "tebran"))
        assertTrue(rows.contains("rejim_1\tUydan chiqish\t0\tRejimlar\t"))
        assertTrue(nokia.run(pin, "rejim_1").startsWith("OK\nkod=0\n+ Fonar o'chir\nX " + if (BuildConfig.FULL) "Ekranni qulflash: " else ""))
        // Tayyor rejimlarda shu versiyada yo'q buyruq turmaydi
        for (m in c.commands.readyModes) for (s in m.steps) assertTrue("${m.id}: ${s.id}", c.commands.all().any { it.id == s.id })
    }

    @Test
    fun otherPinIsShownAndForgivenAfterTheChange() {
        radio(true)
        run()
        val nokia = connect()
        assertEquals("ERR PIN noto'g'ri yoki kod eskirgan", nokia.run("000", "batareya"))
        until("PIN boshqa") { c.bridge.state.value.wrongPinAt > 0 }
        // Nokia'da PIN to'g'rilansa, yozuv shu ulanishning o'zida yo'qoladi
        assertTrue(nokia.run(c.settings.load().pin, "batareya").startsWith("OK"))
        until("PIN to'g'rilandi") { c.bridge.state.value.wrongPinAt == 0L }
        repeat(5) { nokia.run("000", "batareya") }
        assertTrue(nokia.ask("/api/nonce").startsWith("ERR blok"))
        c.settings.setPin("4321")
        c.nokiaDoor.forgive()
        assertTrue(nokia.run("4321", "batareya").startsWith("OK"))
        assertTrue(app.phone.done.toString(), app.phone.done == listOf("battery", "battery"))
    }

    @Test
    fun bluetoothGoesOffAndComesBack() {
        radio(false)
        run()
        until("o'chiq") { c.bridge.state.value.trouble == Trouble.BLUETOOTH_OFF }
        radio(true)
        val nokia = connect()
        assertEquals("OK NokiaPult 3.0", nokia.ask("/api/ping"))
        radio(false)
        until("yana o'chiq") { c.bridge.state.value.trouble == Trouble.BLUETOOTH_OFF }
        radio(true)
        assertEquals("OK NokiaPult 3.0", connect().ask("/api/ping"))
    }

    @Test
    fun withoutPermissionNothingStarts() {
        shadowOf(app).denyPermissions(*Grants.bluetooth)
        assertFalse(BridgeService.start(app))
        assertEquals(null, shadowOf(app).nextStartedService)
        c.settings.setWanted(true)
        BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertEquals(null, shadowOf(app).nextStartedService)
    }

    @Test
    fun startsAgainAfterRebootAndUpdate() {
        fun started(action: String): Boolean {
            shadowOf(app).clearStartedServices()
            BootReceiver().onReceive(app, Intent(action))
            return shadowOf(app).nextStartedService?.component?.className == BridgeService::class.java.name
        }
        c.settings.setWanted(false)
        assertFalse(started(Intent.ACTION_BOOT_COMPLETED))
        c.settings.setWanted(true)
        assertTrue(started(Intent.ACTION_BOOT_COMPLETED))
        c.settings.setAutoStart(false)
        assertFalse(started(Intent.ACTION_BOOT_COMPLETED))
        assertTrue("yangilanish ko'prikni to'xtatib qo'ymasin", started(Intent.ACTION_MY_PACKAGE_REPLACED))
        assertFalse(started("boshqa"))
    }

    @Test
    fun stopFromTheNotification() {
        radio(true)
        run()
        until("tayyor") { c.bridge.state.value.ready }
        val n = shadowOf(app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).activeNotifications.single().notification
        assertEquals("Nokia ko'prigi yoqilgan", n.extras.getString("android.title"))
        assertEquals("To'xtatish", n.actions.single().title)
        c.settings.setWanted(true)
        service?.get()?.onStartCommand(Intent(BridgeService.ACTION_STOP), 0, 2)
        assertFalse(c.settings.load().wanted)
        assertTrue(shadowOf(service?.get()).isStoppedBySelf)
    }
}
