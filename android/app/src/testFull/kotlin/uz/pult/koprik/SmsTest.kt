package uz.pult.koprik

import android.telephony.SmsManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowSmsManager
import uz.pult.engine.SmsProtocol
import uz.pult.koprik.sms.SmsWorker

/** Sinov telefonida SIM yo'q: matnni bo'lish uning o'rniga shu yerda bajariladi (bitta SMS - 160 belgi). */
@Implements(SmsManager::class)
class WithSim : ShadowSmsManager() {
    @Implementation
    fun divideMessage(text: String): ArrayList<String> = ArrayList(text.chunked(160))
}

/** SMS orqali buyruq: imzo, hisoblagich, ruxsat etilgan raqamlar. */
@RunWith(AndroidJUnit4::class)
@Config(application = TestApp::class, shadows = [WithSim::class])
class SmsTest {
    private val app: TestApp = ApplicationProvider.getApplicationContext()
    private val c get() = app.container

    private fun sms(from: String, text: String) {
        val worker = TestListenableWorkerBuilder<SmsWorker>(app, Data.Builder().putString("from", from).putString("text", text).build()).build()
        runBlocking { assertEquals(ListenableWorker.Result.success(), worker.doWork()) }
    }

    @Test
    fun commandsOverSms() {
        shadowOf(app).grantPermissions(android.Manifest.permission.SEND_SMS, android.Manifest.permission.RECEIVE_SMS)
        c.settings.setPin("k7m29q")
        c.settings.setSms(true)
        c.settings.setPhones("+998 90 123 45 67")
        val out = shadowOf(app.getSystemService(SmsManager::class.java))
        fun answer() = (out.lastSentMultipartTextMessageParams ?: throw AssertionError(c.log.entries.value.toString())).let { it.destinationAddress to it.parts.joinToString("") }
        fun build(n: Long, cmd: String, arg: String = "", pin: String = "k7m29q") = SmsProtocol.build(pin, n, cmd, arg)
        sms("+998901234567", build(1, "batareya"))
        assertEquals("+998901234567" to "batareya: kod=0\nBatareya: 87%, quvvatlanmayapti, 31.4 °C", answer())
        sms("901234567", build(2, "hisob", "7+8"))
        assertEquals("hisob: kod=0\n7+8 = 15", answer().second)
        out.clearLastSentMultipartTextMessageParams()
        sms("+998901234567", build(2, "hisob", "7+8"))
        assertTrue("eski SMS ikkinchi marta bajarilmaydi", "eski SMS #2" in answer().second)
        out.clearLastSentMultipartTextMessageParams()
        sms("+998995555555", build(3, "batareya"))
        assertEquals("begona raqamga javob yo'q", null, out.lastSentMultipartTextMessageParams)
        sms("+998901234567", build(3, "batareya", pin = "xato"))
        assertTrue("PIN" in answer().second)
        assertEquals(listOf("battery"), app.phone.done)
        c.settings.setSms(false)
        out.clearLastSentMultipartTextMessageParams()
        sms("+998901234567", build(4, "batareya"))
        assertEquals(null, out.lastSentMultipartTextMessageParams)
    }
}
