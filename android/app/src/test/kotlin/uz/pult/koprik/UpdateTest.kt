package uz.pult.koprik

import android.content.pm.PackageInstaller
import android.os.Handler
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import uz.pult.koprik.update.UpdateState
import uz.pult.koprik.update.Updater

/** O'zi yangilanish: kichik soxta GitHub bilan. */
@RunWith(AndroidJUnit4::class)
@Config(application = TestApp::class)
class UpdateTest {
    private val app: TestApp = ApplicationProvider.getApplicationContext()
    private val apk = ByteArray(300_000) { (it * 31).toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
    private var version: String? = null
    private var busy = false
    private var saved = 0
    private val asked get() = synchronized(app.web.seen) { app.web.seen.count { it.endsWith(".json") } }

    @Before
    fun start() {
        app.web.answer = {
            when (it) {
                "/release/${BuildConfig.APK}.json" -> version?.let { v -> 200 to v.toByteArray() } ?: (404 to ByteArray(0))
                "/release/${BuildConfig.APK}.apk" -> 200 to apk
                else -> 404 to ByteArray(0)
            }
        }
    }

    private fun updater(current: Int) = Updater(app, CoroutineScope(Dispatchers.Main), "${app.web.base}/release/", current, { busy }) { saved++ }

    private fun wait(u: Updater, f: (UpdateState) -> Boolean): UpdateState {
        val end = System.currentTimeMillis() + 30_000
        while (!f(u.state.value)) {
            if (System.currentTimeMillis() > end) throw AssertionError("holat ${u.state.value}")
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        return u.state.value
    }

    /** Nechta o'rnatish oxiriga yetgani. Sinov undan oldin tugasa, o'rnatish yopilgan telefonda davom etib, keyingi sinovni buzadi. */
    private fun sessions(): () -> Int {
        var finished = 0
        app.packageManager.packageInstaller.registerSessionCallback(object : PackageInstaller.SessionCallback() {
            override fun onCreated(sessionId: Int) = Unit
            override fun onBadgingChanged(sessionId: Int) = Unit
            override fun onActiveChanged(sessionId: Int, active: Boolean) = Unit
            override fun onProgressChanged(sessionId: Int, progress: Float) = Unit
            override fun onFinished(sessionId: Int, success: Boolean) {
                finished++
            }
        }, Handler(Looper.getMainLooper()))
        return { finished }
    }

    private fun describe(code: Int, hash: String = sha) {
        version = """{"versionCode":$code,"versionName":"3.0.109","sha256":"$hash","size":${apk.size},"notes":["Bir","Ikki"]}"""
    }

    @Test
    fun nothingNew() {
        val u = updater(105)
        u.check(true)
        assertEquals(UpdateState.UpToDate, wait(u) { it != UpdateState.Checking })
        describe(105)
        u.check(true)
        assertEquals(UpdateState.UpToDate, wait(u) { it != UpdateState.Checking })
        version = "<html>"
        u.check(true)
        assertEquals(UpdateState.UpToDate, wait(u) { it != UpdateState.Checking })
    }

    @Test
    fun downloadsWithRealPercentAndInstalls() {
        describe(109)
        app.web.pieces = 12
        val u = updater(105)
        u.check(true)
        assertEquals(listOf("Bir", "Ikki"), (wait(u) { it is UpdateState.Available } as UpdateState.Available).release.notes)
        shadowOf(app.packageManager).setCanRequestPackageInstalls(true)
        val done = sessions()
        u.update()
        val percents = sortedSetOf<Float>()
        wait(u) {
            if (it is UpdateState.Downloading) percents.add(it.progress)
            done() > 0
        }
        assertTrue("foiz bosqichma-bosqich oshadi: $percents", percents.size > 4)
        assertEquals("o'rnatishdan oldin zaxira olinadi", 1, saved)
        assertTrue(u.state.value is UpdateState.Installing)
        u.answered(PackageInstaller.STATUS_FAILURE_ABORTED, null)
        assertEquals(sha, Updater.hash((u.state.value as UpdateState.Ready).file))
    }

    @Test
    fun damagedFileIsNotInstalled() {
        describe(109, "0".repeat(64))
        val u = updater(105)
        u.check(true)
        wait(u) { it is UpdateState.Available }
        u.update()
        assertEquals(UpdateState.Failed(UpdateState.Reason.DAMAGED), wait(u) { it is UpdateState.Failed })
        assertEquals(0, saved)
    }

    @Test
    fun checksOnceInSixHours() {
        val u = updater(105)
        u.opened()
        wait(u) { it == UpdateState.Idle && asked == 1 }
        u.opened()
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(100)
        assertEquals(1, asked)
        u.opened(System.currentTimeMillis() + Updater.PERIOD_MS + 1)
        wait(u) { asked == 2 }
    }

    @Test
    fun noInternetIsQuiet() {
        app.web.close()
        val u = updater(105)
        u.check(false)
        assertEquals(UpdateState.Idle, wait(u) { it != UpdateState.Checking })
        u.check(true)
        assertEquals(UpdateState.Failed(UpdateState.Reason.NETWORK), wait(u) { it != UpdateState.Checking })
    }

    /** O'rnatish Nokia ulanishini uzadi: shuning uchun kutadi. */
    @Test
    fun connectedNokiaIsNotInterrupted() {
        describe(109)
        val u = updater(105)
        val done = sessions()
        busy = true
        u.opened()
        u.check(true)
        wait(u) { it is UpdateState.Available }
        u.update()
        wait(u) { it is UpdateState.Ready || done() > 0 || it is UpdateState.Failed }
        u.answered(PackageInstaller.STATUS_FAILURE_ABORTED, null)
        shadowOf(app.packageManager).setCanRequestPackageInstalls(true)
        u.closed()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(u.state.value is UpdateState.Ready)
        busy = false
        val before = done()
        u.closed()
        wait(u) { done() > before }
    }
}
