package uz.pult.koprik

import android.os.Looper
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.lang.reflect.Proxy
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.Executors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import uz.pult.koprik.bt.BridgeService
import uz.pult.koprik.bt.BridgeState
import uz.pult.koprik.outside.BridgeTile
import uz.pult.koprik.phone.LocalApiServer
import uz.pult.koprik.ui.Grants

/** Ilovadan tashqaridagi joylar: tezkor sozlamalar plitkasi va Termux uchun ichki eshik. */
@RunWith(AndroidJUnit4::class)
@Config(application = TestApp::class)
class OutsideTest {
    private val app: TestApp = ApplicationProvider.getApplicationContext()
    private val c get() = app.container

    @Test
    fun tileShowsAndSwitches() {
        val tile = Robolectric.setupService(BridgeTile::class.java)
        tile.onStartListening()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(Tile.STATE_INACTIVE, tile.qsTile.state)
        shadowOf(app).grantPermissions(*Grants.bluetooth)
        tile.onClick()
        assertEquals(BridgeService::class.java.name, shadowOf(app).nextStartedService?.component?.className)
        assertTrue(c.settings.load().wanted)
        c.bridge.set { BridgeState(on = true, nokia = "Nokia C2-01") }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(Tile.STATE_ACTIVE, tile.qsTile.state)
        assertEquals("Nokia C2-01", tile.qsTile.subtitle)
        tile.onClick()
        assertNotNull(shadowOf(app).nextStoppedService)
        assertFalse(c.settings.load().wanted)
    }

    @Test
    fun tileOpensTheAppWhenPermissionIsMissing() {
        val tile = Robolectric.setupService(BridgeTile::class.java)
        val asked = ArrayList<String>()
        val system = Class.forName("android.service.quicksettings.IQSService")
        ReflectionHelpers.setField(TileService::class.java, tile, "mService", Proxy.newProxyInstance(system.classLoader, arrayOf(system)) { _, m, _ ->
            asked.add(m.name)
            null
        })
        tile.onClick()
        assertEquals(null, shadowOf(app).nextStartedService)
        assertEquals("ilova ochiladi, ruxsat o'sha yerda so'raladi", listOf("startActivity"), asked)
        assertTrue(c.settings.load().wanted)
    }

    /** Xotira yetmay yopilgan ilova qaytib ochilganda ko'prik ham yonadi; qayta yoqilgan telefonda esa sozlama hal qiladi. */
    @Test
    fun killedBridgeComesBack() {
        shadowOf(app).grantPermissions(*Grants.bluetooth)
        fun started() = generateSequence { shadowOf(app).nextStartedService }.map { it.component?.className }.toList()
        started()
        c.settings.setWanted(true)
        app.revive()
        assertEquals("hali bir marta ham ishlamagan", emptyList<String>(), started())
        c.settings.boot = PultApp.boots(app)
        app.revive()
        assertEquals(listOf(BridgeService::class.java.name), started())
        Settings.Global.putInt(app.contentResolver, Settings.Global.BOOT_COUNT, 41)
        app.revive()
        assertEquals("telefon qayta yoqilgan", emptyList<String>(), started())
        c.settings.boot = 41
        c.settings.setWanted(false)
        app.revive()
        assertEquals("foydalanuvchi to'xtatgan", emptyList<String>(), started())
    }

    @Test
    fun termuxDoorChecksThePin() {
        val port = ServerSocket(0).use { it.localPort }
        val pool = Executors.newCachedThreadPool()
        val server = LocalApiServer(app, c, pool, port).also { it.start() }
        fun get(path: String): Pair<Int, String> = (URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection).run {
            responseCode to (if (responseCode == 200) inputStream else errorStream).bufferedReader().readText()
        }
        try {
            val pin = c.settings.load().pin
            assertEquals(200 to "OK\nBatareya: 87%, quvvatlanmayapti, 31.4 °C", get("/act?k=$pin&a=battery"))
            assertEquals(200 to "ERR PIN noto'g'ri", get("/act?k=boshqa&a=battery").let { it.first to it.second.take(17) })
            assertTrue(get("/act?k=$pin&a=yoq").second.startsWith("ERR"))
            assertTrue(get("/act?k=$pin&a=say").second.startsWith("ERR"))
            assertEquals(404, get("/boshqa").first)
            assertEquals(listOf("battery"), app.phone.done)
        } finally {
            server.stop()
            pool.shutdown()
        }
    }
}
