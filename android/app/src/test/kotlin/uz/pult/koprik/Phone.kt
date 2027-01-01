package uz.pult.koprik

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Looper
import android.util.Base64
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.rules.ActivityScenarioRule
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.time.Duration
import kotlin.concurrent.thread
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import uz.pult.server.Browser
import uz.pult.server.Phone as PhoneApi
import uz.pult.server.Tools

typealias Rule<A> = AndroidComposeTestRule<ActivityScenarioRule<A>, A>

/** Yozuv kattaligi: oyna ochilishidan oldin qo'yiladi. */
class FontScale(private val scale: Float) : ExternalResource() {
    override fun before() = RuntimeEnvironment.setFontScale(scale)
    override fun after() = RuntimeEnvironment.setFontScale(1f)
}

/** Telefon amallarining soxtasi: nima so'ralganini yozib boradi va haqiqiysiga o'xshash javob beradi. */
class FakePhone : PhoneApi {
    val done = ArrayList<String>()

    override fun act(action: String, value: String): String {
        synchronized(done) { done.add("$action $value".trim()) }
        return when (action) {
            "info" -> "OK\nXiaomi Redmi Note 12\nAndroid 14\nXotira: 41.2 GB bo'sh / 110.3 GB\nYoqilganiga: 3 kun 4:12"
            "battery" -> "OK\nBatareya: 87%, quvvatlanmayapti, 31.4 °C"
            "volume_set" -> "OK\nOvoz: 8 / 15 (53%)"
            "location" -> "OK\n40.3864,71.7864,18,12"
            "taxi_places" -> "OK\nuy\nish\nbozor"
            "lock" -> "ERR Ekran boshqaruvi yoqilmagan. PultKoprik > Ruxsatlar > Ekran boshqaruvi"
            "screen_image" -> "OK\nIMG " + picture()
            "notif_list" -> "OK\nXabarlar (2):\n1. [Telegram] Aziz: ertaga soat 9 da kelasizmi? (14:20) ↩\n2. [SMS] Bank: kirim 250 000 so'm (13:05)"
            else -> "OK\n$action $value".trim()
        }
    }

    private fun picture(): String {
        val b = Bitmap.createBitmap(240, 300, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(0xFF2F5D8A.toInt())
        for (i in 0 until 12) c.drawRect(20f + i % 4 * 52, 30f + i / 4 * 70, 58f + i % 4 * 52, 68f + i / 4 * 70, Paint().apply { color = intArrayOf(0xFFF2C14E.toInt(), 0xFF7BC47F.toInt(), 0xFFE07A5F.toInt())[i % 3] })
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray().let { Base64.encodeToString(it, Base64.NO_WRAP) }
    }
}

/** Kichik soxta sayt: yo'l -> javob. */
class FakeWeb : AutoCloseable {
    private val socket = ServerSocket(0, 20, InetAddress.getByName("127.0.0.1"))
    val base = "http://127.0.0.1:${socket.localPort}"
    val seen = ArrayList<String>()

    @Volatile
    var answer: (String) -> Pair<Int, ByteArray> = { 404 to ByteArray(0) }

    /** Javob shuncha bo'lakda, sekin keladi (foizni ko'rish uchun). */
    @Volatile
    var pieces = 1

    init {
        thread(isDaemon = true) {
            while (!socket.isClosed) {
                val s = runCatching { socket.accept() }.getOrNull() ?: break
                thread(isDaemon = true) {
                    runCatching {
                        s.use {
                            val input = s.getInputStream()
                            val head = StringBuilder()
                            while (!head.endsWith("\r\n\r\n")) head.append(input.read().takeIf { it >= 0 }?.toChar() ?: break)
                            val size = Regex("(?i)content-length: (\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0
                            val body = ByteArray(size).also { b -> var n = 0; while (n < size) n += input.read(b, n, size - n) }
                            val line = head.toString().substringBefore("\r\n").split(' ')
                            synchronized(seen) { seen.add(line[1] + if (size > 0) " " + String(body) else "") }
                            val (code, data) = answer(line[1])
                            val out = s.getOutputStream()
                            out.write("HTTP/1.1 $code X\r\nContent-Length: ${data.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            val step = data.size / pieces + 1
                            for (i in data.indices step step) {
                                out.write(data, i, minOf(step, data.size - i))
                                out.flush()
                                if (pieces > 1) Thread.sleep(40)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun close() = socket.close()
}

/** Sinov ilovasi: telefon amallari va saytlar soxta, qolgani haqiqiy. */
class TestApp : PultApp() {
    val web = FakeWeb()
    val phone = FakePhone()

    override fun create(): AppContainer = AppContainer(
        this,
        tools = Tools(Tools.Sites("${web.base}/weather", "${web.base}/geocode", "${web.base}/currency", "${web.base}/news", "${web.base}/wiki", "${web.base}/reverse")),
        browser = Browser(Browser.Rules(search = listOf("${web.base}/search?q=%s"), check = {})), aiUrl = web.base, ownPhone = { phone }, updates = "${web.base}/release/",
    )

    override fun onTerminate() {
        web.close()
        super.onTerminate()
    }
}

/** Barmoqdek harakatlar. */
class Phone<A : ComponentActivity>(val rule: Rule<A>) {
    val app: AppContainer get() = (rule.activity.application as PultApp).container
    private var keyboard = 0

    private fun one(m: SemanticsMatcher): SemanticsNodeInteraction = rule.onAllNodes(m).onFirst()
    private fun count(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().size
    private fun named(s: String) = hasText(s) or hasContentDescription(s)

    /** Haqiqiy telefondagidek: holat qatori, pastki chiziq va klaviatura. */
    fun bars() {
        val d = rule.activity.resources.displayMetrics.density
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, (28 * d).toInt(), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, (20 * d).toInt()))
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, (keyboard * d).toInt()))
            .setVisible(WindowInsetsCompat.Type.ime(), keyboard > 0)
            .build()
        rule.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(rule.activity.window.decorView, insets) }
        rule.waitForIdle()
    }

    fun keyboard(heightDp: Int) {
        keyboard = heightDp
        bars()
    }

    /** Shu yozuvli klavish yoki qatorni bosadi, kerak bo'lsa unga suradi. */
    fun tap(s: String, last: Boolean = false) {
        val m = named(s) and hasClickAction()
        until(what = s) { count(m) > 0 }
        val inList = m and SemanticsMatcher("ro'yxat ichida") { n -> generateSequence(n.parent) { it.parent }.any { hasScrollAction().matches(it) } }
        fun pick(x: SemanticsMatcher) = rule.onAllNodes(x).let { all -> if (last) all[all.fetchSemanticsNodes().size - 1] else all.onFirst() }
        if (count(inList) > 0) pick(inList).performScrollTo()
        pick(m).performClick()
        rule.waitForIdle()
    }

    /** [at] - ekrandagi nechanchi maydon. */
    fun write(text: String, at: Int = 0, clear: Boolean = false) {
        val field = rule.onAllNodes(hasSetTextAction())[at]
        if (clear) field.performTextClearance()
        field.performTextInput(text)
        rule.waitForIdle()
    }

    /** Uzun ro'yxatni (LazyColumn) kerakli qator ko'ringuncha suradi. */
    fun find(s: String) {
        if (count(named(s)) > 0) return
        val list = SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)
        for (i in 0 until 200) {
            val node = one(list)
            rule.runOnUiThread { node.fetchSemanticsNode().config[SemanticsActions.ScrollToIndex].action?.invoke(i) }
            rule.waitForIdle()
            if (count(named(s)) > 0) return
        }
        throw AssertionError("ro'yxatda yo'q: $s")
    }

    fun can(s: String) = count(named(s) and hasClickAction()) > 0
    fun shows(s: String) = count(hasText(s, substring = true) or hasContentDescription(s, substring = true)) > 0

    /** Hozir bosib bo'ladigan hamma narsa. */
    fun keys(): List<String> = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().map { nameOf(it) }

    private fun nameOf(n: SemanticsNode): String =
        n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ") ?: n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text ?: "?"

    fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    fun until(ms: Long = 20_000, what: String = "", f: () -> Boolean) = try {
        rule.waitUntil(ms) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(30))
            f()
        }
    } catch (e: ComposeTimeoutException) {
        save("timeout")
        throw AssertionError("kutilgan narsa bo'lmadi: $what; bosiladiganlar: ${keys()}", e)
    }

    fun see(text: String) = until(what = text) { shows(text) }

    fun pass(ms: Long) {
        rule.mainClock.advanceTimeBy(ms)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
        rule.waitForIdle()
    }

    fun shot(): Bitmap {
        val v: View = rule.activity.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { v.draw(Canvas(b)) }
        if (keyboard > 0) {
            val d = rule.activity.resources.displayMetrics.density
            Canvas(b).drawRect(0f, b.height - keyboard * d, b.width.toFloat(), b.height.toFloat(), Paint().apply { color = 0xFF9AA3AB.toInt() })
        }
        return b
    }

    fun save(name: String) {
        val file = File("build/screens/$name.png")
        file.parentFile?.mkdirs()
        file.outputStream().use { shot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
