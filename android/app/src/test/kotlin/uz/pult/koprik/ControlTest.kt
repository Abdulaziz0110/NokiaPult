package uz.pult.koprik

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import uz.pult.engine.PhoneAction
import uz.pult.engine.ScreenItem
import uz.pult.engine.SwipeDir
import uz.pult.koprik.control.ControlActions
import uz.pult.koprik.control.ControlBridge
import uz.pult.koprik.control.ScreenControl

/** Sekin telefon: bosilgan narsa ekranda bir necha yuz millisoniyadan keyin ko'rinadi. */
private class SlowScreen(private val slow: Long) : ScreenControl {
    private var pages = listOf("launcher" to "Bosh ekran")
    private var at = 0L

    /** Avval eski ekran, keyin yarim soniya faqat sarlavha, oxirida hammasi. */
    private fun now(): Pair<String, String> = when {
        System.nanoTime() < at -> pages.first()
        pages.size > 1 && System.nanoTime() < at + 700_000_000 -> pages.last().first to "Qidirish"
        else -> pages.last()
    }
    fun next(pkg: String, text: String) {
        pages = listOf(now(), pkg to text)
        at = System.nanoTime() + slow * 1_000_000
    }

    override fun currentPackage() = now().first
    override fun snapshot() = listOf(ScreenItem(now().second, true, false, 0, 0, 100, 50))
    override fun click(item: ScreenItem): Boolean {
        next("settings", "Batareya 87%")
        return true
    }
    override fun tap(x: Int, y: Int) = true
    override fun longPress(x: Int, y: Int) = true
    override fun swipe(dir: SwipeDir) = true
    override fun typeText(text: String) = false
    override fun global(action: Int) = true
    override fun launch(intent: Intent): Boolean {
        next(intent.`package` ?: intent.component?.packageName ?: "?", "Sozlamalar")
        return true
    }
    override fun screenshot(): Bitmap? = null
}

/** Nokia'dan ekranni boshqarish: javobda eski emas, yangi ekran bo'lishi kerak. */
@RunWith(AndroidJUnit4::class)
@Config(application = TestApp::class)
class ControlTest {
    private val app: TestApp = ApplicationProvider.getApplicationContext()
    private val actions = ControlActions(app, app.container.settings)
    private val screen = SlowScreen(1900)

    @Before
    fun on() = ControlBridge.attach(screen)

    @After
    fun off() = ControlBridge.detach(screen)

    @Test
    fun slowApplicationIsWaitedFor() {
        val name = ComponentName("uz.sinov.settings", "uz.sinov.settings.Main")
        shadowOf(app.packageManager).run {
            addActivityIfNotPresent(name)
            addIntentFilterForActivity(name, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        }
        val a = actions.run(PhoneAction.OPEN_APP, "settings")
        assertTrue(a, a.startsWith("OK") && "Sozlamalar" in a && "Bosh ekran" !in a && "Qidirish" !in a)
        // and a quick screen is not waited for longer than needed
        val t = System.nanoTime()
        val b = actions.run(PhoneAction.BACK, "")
        assertTrue(b, "Sozlamalar" in b)
        assertTrue("${(System.nanoTime() - t) / 1_000_000} ms", System.nanoTime() - t < 1_600_000_000)
    }

    @Test
    fun withoutPermissionItSaysWhatToDo() {
        off()
        assertTrue(actions.run(PhoneAction.SCREEN, "").startsWith("ERR"))
        assertEquals(true, actions.run(PhoneAction.APPS, "").startsWith("OK"))
    }
}
