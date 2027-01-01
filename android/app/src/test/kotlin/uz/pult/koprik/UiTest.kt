package uz.pult.koprik

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import uz.pult.engine.PultProtocol
import uz.pult.koprik.bt.BridgeService
import uz.pult.koprik.bt.BridgeState
import uz.pult.koprik.bt.Trouble
import uz.pult.koprik.data.LogEntry
import uz.pult.koprik.ui.Grants
import uz.pult.koprik.ui.MainActivity
import uz.pult.server.Command
import uz.pult.server.ListFile
import uz.pult.server.Notes
import uz.pult.server.PultServer
import uz.pult.server.Reminders
import uz.pult.server.Step

/** Har sahifa, har tugma: bosilganda aytilgan ish haqiqatan bo'ladimi. */
@RunWith(AndroidJUnit4::class)
@Config(application = TestApp::class, qualifiers = "w360dp-h780dp-xhdpi")
class UiTest {
    @get:org.junit.Rule
    val rule = createAndroidComposeRule<MainActivity>()
    private val phone by lazy { Phone(rule) }
    private val app get() = rule.activity.application as TestApp
    private val c get() = app.container
    private val settings get() = c.settings.load()

    @Before
    fun start() {
        rule.activity.getSystemService(BluetoothManager::class.java).adapter.let { shadowOf(it).setEnabled(true) }
        // FileProvider papkalarni bir marta o'qib eslab qoladi, har sinovning papkasi esa boshqa
        ReflectionHelpers.getStaticField<HashMap<*, *>>(FileProvider::class.java, "sCache").clear()
        phone.bars()
        while (shadowOf(app).nextStartedActivity != null) Unit
    }

    private fun allow(vararg p: String) = shadowOf(app).grantPermissions(*p)

    private fun bridge(s: BridgeState) {
        c.bridge.set { s }
        phone.pass(300)
    }

    private fun opened(): Intent? = shadowOf(app).nextStartedActivity ?: shadowOf(rule.activity).nextStartedActivity

    /** Tizim so'ragan ruxsatga javob. */
    private fun answer(yes: Boolean) {
        val asked = shadowOf(rule.activity).lastRequestedPermission
        assertNotNull("ruxsat so'ralmadi", asked)
        if (yes) allow(*asked.requestedPermissions)
        ReflectionHelpers.setField(Activity::class.java, rule.activity, "mHasCurrentPermissionsRequest", false)
        rule.runOnUiThread {
            @Suppress("DEPRECATION")
            rule.activity.onRequestPermissionsResult(asked.requestCode, asked.requestedPermissions, IntArray(asked.requestedPermissions.size) { if (yes) 0 else -1 })
        }
        rule.waitForIdle()
    }

    /** Ochilgan tizim oynasi shu natija bilan yopildi. */
    private fun result(code: Int, data: Intent? = null): Intent {
        val asked = shadowOf(rule.activity).nextStartedActivityForResult
        assertNotNull("oyna ochilmadi", asked)
        rule.runOnUiThread { shadowOf(rule.activity).receiveResult(asked.intent, code, data) }
        rule.waitForIdle()
        return asked.intent
    }

    /** Nokia ga boradigan ro'yxat. */
    private fun nokiaSees(): List<String> {
        val code = c.nokiaDoor.answer("/api/nonce").removePrefix("OK ")
        return c.nokiaDoor.answer("/api/list?n=$code&s=" + PultProtocol.sign(settings.pin, code, "list", "")).split('\n')
    }

    private fun home() {
        repeat(6) {
            if (phone.can("Jurnal") && phone.can("Buyruqlar")) return
            phone.back()
        }
        throw AssertionError("bosh sahifaga qaytilmadi: ${phone.keys()}")
    }

    // ---------------- bosh sahifa ----------------

    @Test
    fun everyKeyOfThePadOpensItsPage() {
        for ((key, inside) in listOf(
            "Buyruqlar" to "Ovoz va musiqa", "Nokia ulash" to "Telefonlarni bog'lang", "Ruxsatlar" to "Fonda ishlash", "Yozuvlar" to "Hozircha yozuv yo'q",
            "Eslatmalar" to "Nimani eslatay?", "Rejimlar" to "Yangi rejim", "SMS" to "SMS buyruqlarini qabul qilish", "AI" to "Google Gemini kaliti", "Taksi" to "Yangi manzil",
            "Jurnal" to "Hozircha bo'sh", "Sozlamalar" to "Zaxira saqlash", "Kompyuter" to "pult.py",
        )) {
            if (!BuildConfig.FULL && key in setOf("SMS", "Taksi")) continue
            phone.tap(key, last = true)
            phone.see(inside)
            phone.tap("Orqaga")
            home()
        }
    }

    @Test
    fun turnsOnAndOff() {
        allow(*Grants.bluetooth)
        phone.tap("Ko'prikni yoqish")
        assertEquals(BridgeService::class.java.name, shadowOf(app).nextStartedService?.component?.className)
        assertTrue(settings.wanted)
        bridge(BridgeState(on = true))
        assertTrue(phone.shows("TAYYOR") && phone.shows("Nokia hali ulanmagan"))
        phone.tap("To'xtatish")
        assertEquals(BridgeService::class.java.name, shadowOf(app).nextStoppedService?.component?.className)
        assertFalse(settings.wanted)
    }

    @Test
    fun asksForThePermissionFirst() {
        phone.tap("Ko'prikni yoqish")
        assertNull(shadowOf(app).nextStartedService)
        assertEquals(Grants.bluetooth.toList(), shadowOf(rule.activity).lastRequestedPermission.requestedPermissions.toList())
        answer(false)
        phone.see("Ruxsat berilmadi")
        assertEquals("rad etilgandan keyin ilova oynasi ochiladi", android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, opened()?.action)
        phone.see("RUXSAT KERAK")
        phone.tap("Ko'prikni yoqish")
        answer(true)
        assertEquals(BridgeService::class.java.name, shadowOf(app).nextStartedService?.component?.className)
    }

    @Test
    fun screenOfThePhoneTellsTheState() {
        allow(*Grants.bluetooth)
        bridge(BridgeState(on = true, trouble = Trouble.BLUETOOTH_OFF))
        phone.see("BLUETOOTH O'CHIQ")
        phone.tap("Yoqish")
        assertEquals(BluetoothAdapter.ACTION_REQUEST_ENABLE, result(Activity.RESULT_OK).action)
        c.settings.setSeen("Nokia C2-01")
        bridge(BridgeState(on = true))
        phone.see("TAYYOR")
        phone.tap("Ko'rinsin")
        result(300)
        phone.see("KO'RINAMAN 4:5")
        bridge(BridgeState(on = true, nokia = "Nokia C2-01"))
        assertTrue(phone.shows("NOKIA ULANDI") && phone.shows("Nokia C2-01"))
        bridge(BridgeState(on = true, wrongPinAt = 5L))
        phone.see("PIN BOSHQA")
        phone.tap("Ko'rish")
        phone.see("undagi PIN boshqa")
        phone.tap("PIN'ni o'zgartirish")
        phone.write("gul-2027", clear = true)
        phone.tap("Saqlash")
        phone.see("gul-2027")
        assertEquals("gul-2027", settings.pin)
        assertEquals("yangi PIN eski xatoni o'chiradi", 0L, c.bridge.state.value.wrongPinAt)
        home()
        bridge(BridgeState(on = true, trouble = Trouble.FAILED))
        phone.see("QAYTA URINYAPMAN")
        bridge(BridgeState(on = true, trouble = Trouble.NO_BLUETOOTH))
        phone.see("BLUETOOTH YO'Q")
    }

    // ---------------- buyruqlar ----------------

    @Test
    fun commandIsTriedAndHidden() {
        phone.tap("Buyruqlar")
        phone.write("kalkul")
        phone.tap("Kalkulyator (200+15%)")
        phone.tap("Bajarish")
        phone.pass(300)
        assertFalse("matnsiz bajarib bo'lmaydi", phone.shows("Bajarildi"))
        phone.write("200+15%")
        phone.tap("Bajarish")
        phone.see("200+15% = 230")
        phone.tap("Nusxalash")
        assertEquals("200+15% = 230", app.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text.toString())
        phone.tap("Nokia ro'yxatida ko'rinsin")
        assertEquals(setOf("hisob"), settings.hidden)
        assertFalse(c.commands.shown().any { it.id == "hisob" })
        phone.tap("Nokia ro'yxatida ko'rinsin")
        assertTrue(settings.hidden.isEmpty())
        phone.back()
        phone.tap("Tozalash")
        phone.see("Ovoz va musiqa")
        phone.write("zzzz")
        phone.see("Hech narsa topilmadi")
    }

    @Test
    fun whatIsMissingIsSaid() {
        phone.tap("Buyruqlar")
        phone.write("AI ga savol")
        phone.tap("AI ga savol", last = true)
        phone.see("AI kaliti kerak")
        phone.tap("Ochish")
        phone.see("Google Gemini kaliti")
        phone.back()
        phone.see("Nokia ro'yxatida ko'rinsin")   // kalit yozilgach shu buyruqning o'ziga qaytadi
        if (!BuildConfig.FULL) return
        phone.back()
        phone.write("qulfla", clear = true)
        phone.tap("Ekranni qulflash")
        phone.see("Ekran boshqaruvi\" ruxsati kerak")
        phone.tap("Ochish")
        phone.see("Xabarlarni o'qish")
    }

    /** Taksi faqat aniq "ha" dan keyin chaqiriladi. */
    @Test
    fun taxiIsNotOrderedWithoutAQuestion() {
        if (!BuildConfig.FULL) return
        phone.tap("Buyruqlar")
        phone.write("taksi tas")
        phone.tap("Taksi tasdiqlash (BUYURTMA!)")
        phone.tap("Bajarish")
        phone.see("Taksi chaqirilsinmi?")
        assertEquals(emptyList<String>(), app.phone.done)
        phone.tap("Bekor qilish")
        assertEquals(emptyList<String>(), app.phone.done)
        phone.tap("Bajarish")
        phone.tap("Taksi chaqirish", last = true)
        phone.until(what = "buyurtma") { app.phone.done.toList() == listOf("taxi_confirm") }
    }

    // ---------------- Nokia ulash ----------------

    @Test
    fun nokiaProgramIsSent() {
        phone.tap("Nokia ulash", last = true)
        phone.tap("Nokia'ga yuborish")
        val chooser = opened() ?: throw AssertionError("ulashish oynasi ochilmadi")
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)
        val uri = send?.let { IntentCompat.getParcelableExtra(it, Intent.EXTRA_STREAM, Uri::class.java) } ?: throw AssertionError("fayl yo'q")
        assertTrue(uri.toString(), uri.toString().endsWith("/NokiaPult.jar"))
        val sent = app.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
        assertTrue(sent.contentEquals(app.assets.open("NokiaPult.jar").use { it.readBytes() }))
        assertEquals("PK", String(sent, 0, 2))
    }

    @Test
    fun addressIsSplitForTyping() {
        phone.tap("Nokia ulash", last = true)
        phone.tap("Nokia Redmi'ni topmayaptimi?")
        phone.write("5c:40:71:4a:b2:f0")
        phone.see("5C40 714A B2F0")
        phone.tap("Telefon haqida")
        assertEquals(android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS, opened()?.action)
        assertEquals("5c:40:71:4a:b2:f0", settings.address)
    }

    @Test
    fun randomPinAndShortPin() {
        val first = settings.pin
        phone.tap("Sozlamalar")
        phone.tap("PIN")
        phone.write("12", clear = true)
        phone.tap("Saqlash")
        assertEquals("qisqa PIN saqlanmaydi", first, settings.pin)
        phone.tap("Tasodifiy PIN")
        phone.tap("Saqlash")
        phone.see("PIN saqlandi")
        assertNotEquals(first, settings.pin)
        assertEquals(6, settings.pin.length)
    }

    // ---------------- yozuv, eslatma, rejim ----------------

    @Test
    fun notesAreAddedEditedAndReturned() {
        phone.tap("Yozuvlar")
        for (t in listOf("bir", "ikki", "uch")) {
            phone.write(t)
            phone.tap("Qo'shish")
        }
        assertEquals(listOf("bir", "ikki", "uch"), c.notes.all())
        phone.tap("Olib tashlash: ikki")
        assertEquals(listOf("bir", "uch"), c.notes.all())
        phone.tap("Qaytarish")
        assertEquals(listOf("bir", "ikki", "uch"), c.notes.all())
        phone.tap("uch")
        phone.write("to'rt", clear = true)
        phone.tap("Saqlash")
        assertEquals(listOf("bir", "ikki", "to'rt"), c.notes.all())
        // Nokia dan kelgan yozuv ochiq sahifada o'zi chiqadi
        c.notes.add("Nokia'dan")
        phone.see("Nokia'dan")
    }

    @Test
    fun remindersByMinutesAndByClock() {
        phone.tap("Eslatmalar")
        phone.tap("30 daqiqadan keyin")
        phone.tap("Eslatma qo'yish")
        val first = c.reminders.all().single()
        assertEquals("Vaqt bo'ldi", first.text)
        assertTrue(first.at - System.currentTimeMillis() in 29 * 60_000L..30 * 60_000L)
        phone.write("Dori")
        phone.tap("Soat bo'yicha")
        repeat(3) { phone.tap("Soat: oshirish") }
        phone.tap("Soat: kamaytirish")
        phone.tap("Daqiqa: kamaytirish")
        phone.tap("Har kuni")
        phone.tap("Eslatma qo'yish")
        val daily = c.reminders.all().first { it.daily }
        assertEquals("Dori", daily.text)
        assertTrue(c.reminders.time(daily), c.reminders.time(daily).endsWith(":55"))
        phone.tap("Olib tashlash: Dori")
        assertEquals(1, c.reminders.all().size)
        phone.tap("Qaytarish")
        assertEquals(2, c.reminders.all().size)
    }

    @Test
    fun ownModeIsBuilt() {
        phone.tap("Rejimlar")
        phone.tap("Yangi rejim")
        phone.write("Dars")
        phone.tap("Qadam qo'shish")
        phone.write("ovoz dar")
        phone.tap("Ovoz darajasi")
        phone.write("0")
        phone.tap("Qo'shish")
        phone.tap("Qadam qo'shish")
        phone.write("fonar o")
        phone.tap("Fonar o'chir")
        phone.tap("Yuqoriga")
        phone.tap("Saqlash")
        phone.see("Saqlandi")
        val mode = c.commands.modes().last()
        assertEquals("Dars", mode.title)
        assertEquals(listOf(Step("fonar_off", ""), Step("ovoz_foiz", "0")), mode.steps)
        assertTrue(c.commands.shown().any { it.title == "Dars" && it.group == Command.MODES })
        phone.tap("Dars")
        phone.write("Dars vaqti", clear = true)
        phone.tap("Olib tashlash", last = true)
        phone.tap("Saqlash")
        assertEquals("Dars vaqti", c.commands.modes().last().title)
        assertEquals(1, c.commands.modes().last().steps.size)
        val n = c.commands.modes().size
        phone.tap("Dars vaqti")
        phone.tap("Rejimni olib tashlash")
        assertEquals(n - 1, c.commands.modes().size)
        phone.tap("Qaytarish")
        assertEquals(n, c.commands.modes().size)
    }

    // ---------------- uzoqdan boshqarish ----------------

    @Test
    fun smsNeedsPermissionAndNumbers() {
        if (!BuildConfig.FULL) return
        phone.tap("SMS")
        phone.tap("SMS buyruqlarini qabul qilish")
        assertFalse(settings.smsEnabled)
        answer(true)
        assertTrue(settings.smsEnabled)
        phone.write("+998 90 123")
        phone.tap("Qo'shish")
        assertEquals("chala raqam qo'shilmaydi", "", settings.allowedPhones)
        phone.write(" 45 67")
        phone.tap("Qo'shish")
        assertEquals("+998 90 123 45 67", settings.allowedPhones)
        phone.tap("Olib tashlash: +998 90 123 45 67")
        assertEquals("", settings.allowedPhones)
        phone.tap("Qaytarish")
        assertEquals("+998 90 123 45 67", settings.allowedPhones)
        c.settings.advanceCounter(17)
        phone.see("#17")
        phone.tap("Hisobni boshidan boshlash")
        assertEquals(0L, settings.lastCounter)
        phone.tap("Qaytarish")
        assertEquals(17L, settings.lastCounter)
        phone.tap("SMS buyruqlarini qabul qilish")
        assertFalse(settings.smsEnabled)
    }

    @Test
    fun aiKeyIsPastedAndChecked() {
        app.web.answer = { if (it == "/chat/completions") 401 to "{}".toByteArray() else 404 to ByteArray(0) }
        phone.tap("AI")
        phone.tap("Bepul kalit olish")
        assertEquals("https://aistudio.google.com/apikey", opened()?.dataString)
        app.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", " sinov-kaliti \n"))
        phone.tap("Qo'yish")
        phone.tap("Saqlash va tekshirish")
        phone.see("AI kaliti noto'g'ri")
        app.web.answer = { 200 to """{"choices":[{"message":{"content":"Assalomu alaykum!"}}]}""".toByteArray() }
        phone.tap("Saqlash va tekshirish")
        phone.see("Ishladi: Assalomu alaykum!")
        assertEquals("sinov-kaliti", settings.aiKey)
        phone.see("AI yordamchi yoqilgan")
    }

    @Test
    fun taxiPlaces() {
        if (!BuildConfig.FULL) return
        phone.tap("Taksi")
        phone.write("Uy")
        phone.tap("Hozirgi joyim")
        phone.see("40.3864,71.7864")
        phone.tap("Qo'shish")
        assertEquals("uy=40.3864,71.7864", settings.taxiPlaces)
        phone.write("ish")
        phone.write("bilmadim", 1)
        phone.tap("Qo'shish")
        assertEquals("koordinatasiz manzil qo'shilmaydi", "uy=40.3864,71.7864", settings.taxiPlaces)
        phone.tap("Tozalash")
        phone.write("https://yandex.uz/maps/?ll=71.78%2C40.38&z=15", 1)
        phone.tap("Qo'shish")
        assertEquals("uy=40.3864,71.7864\nish=40.38,71.78", settings.taxiPlaces)
        phone.tap("Olib tashlash: uy")
        assertEquals("ish=40.38,71.78", settings.taxiPlaces)
        phone.tap("Qaytarish")
        assertEquals("uy=40.3864,71.7864\nish=40.38,71.78", settings.taxiPlaces)
    }

    /** Kompyuterdagi pult.py o'rnida xuddi shunday javob beradigan ikkinchi server. */
    @Test
    fun computerJoinsTheList() {
        val folder = java.io.File(app.cacheDir, "kompyuter").apply { mkdirs() }
        val other = PultServer(
            pin = { "7788" }, commands = { listOf(Command("pc_sleep", "Kompyuterni uxlatish", "Kompyuter", phone = "pc"), Command("pc_song", "Keyingi qo'shiq", "Kompyuter", phone = "pc")) },
            phone = { _, _ -> "OK\nbajarildi" }, notes = Notes(ListFile(java.io.File(folder, "n"))), reminders = Reminders(ListFile(java.io.File(folder, "r"))),
            ai = c.ai, tools = uz.pult.server.Tools(), browser = uz.pult.server.Browser(), sites = { emptyList() }, extra = { null }, happened = { }, today = { "" },
        ).Door()
        app.web.answer = { 200 to other.answer(it).toByteArray() }
        phone.tap("Kompyuter")
        phone.write(app.web.base.removePrefix("http://"))
        phone.write("1111", 1)
        phone.tap("Saqlash va tekshirish")
        phone.see("PIN noto'g'ri")
        phone.write("7788", 1, clear = true)
        phone.tap("Saqlash va tekshirish")
        phone.see("Ulandi, buyruqlar: 2")
        assertTrue(nokiaSees().any { it.startsWith("pc_sleep\tKompyuterni uxlatish") })
        phone.tap("Olib tashlash: " + settings.extraUrl)
        assertEquals("", settings.extraUrl)
        phone.tap("Qaytarish")
        assertEquals("7788", settings.extraPin)
    }

    // ---------------- jurnal, saytlar, sozlamalar ----------------

    @Test
    fun journalIsClearedAndReturned() {
        c.log.add(LogEntry.OK + "Batareya")
        phone.tap("Jurnal")
        phone.see("Batareya")
        phone.tap("Jurnalni tozalash")
        phone.see("Hozircha bo'sh")
        phone.tap("Qaytarish")
        phone.see("Batareya")
    }

    @Test
    fun sitesOfTheNokiaBrowser() {
        phone.tap("Sozlamalar")
        phone.tap("Saytlar")
        phone.write("https://Olx.uz/")
        phone.tap("Qo'shish")
        assertEquals(c.commands.readySites + "olx.uz", settings.sites)
        phone.tap("Olib tashlash: kun.uz")
        assertFalse("kun.uz" in settings.sites)
        phone.tap("Qaytarish")
        assertTrue("kun.uz" in settings.sites)
    }

    @Test
    fun switchesAndReport() {
        phone.tap("Sozlamalar")
        phone.tap("Telefon yonganda o'zi yoqilsin")
        assertFalse(settings.autoStart)
        phone.tap("Eslatmani ovoz bilan aytsin")
        assertFalse(settings.sayReminders)
        c.problems.record(IllegalStateException("sinov xatosi"))
        phone.tap("Muammoni nusxalash")
        val text = app.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text.toString()
        assertTrue(text, text.startsWith("PultKoprik 3.0") && "sinov xatosi" in text && "Ko'prik: o'chiq" in text)
        assertFalse("PIN hisobotga kirmaydi", settings.pin in text)
        phone.tap("Nima yangi")
        phone.see("Termux endi kerak emas")
        phone.tap("Tushunarli")
    }

    @Test
    fun backupGoesToAFileAndBack() {
        val uri = Uri.parse("content://fayllar/zaxira.json")
        val out = ByteArrayOutputStream()
        shadowOf(app.contentResolver).registerOutputStream(uri, out)
        c.notes.add("saqlansin")
        phone.tap("Sozlamalar")
        phone.tap("Zaxira saqlash")
        val intent = result(Activity.RESULT_OK, Intent().setData(uri))
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, intent.action)
        assertTrue(intent.getStringExtra(Intent.EXTRA_TITLE).orEmpty().matches(Regex("PultKoprik zaxira \\d{4}-\\d\\d-\\d\\d\\.json")))
        phone.see("Zaxira saqlandi")
        c.notes.set(emptyList())
        shadowOf(app.contentResolver).registerInputStream(uri, out.toByteArray().inputStream())
        phone.tap("Zaxiradan tiklash")
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, result(Activity.RESULT_OK, Intent().setData(uri)).action)
        phone.see("Zaxira tiklandi")
        assertEquals(listOf("saqlansin"), c.notes.all())
        shadowOf(app.contentResolver).registerInputStream(uri, "salom".byteInputStream())
        phone.tap("Zaxiradan tiklash")
        result(Activity.RESULT_OK, Intent().setData(uri))
        phone.see("Bu PultKoprik zaxirasi emas")
    }

    @Test
    fun grantsOpenTheirWindows() {
        phone.tap("Ruxsatlar")
        phone.see("Nokia ulanishi uchun")
        phone.tap("Ruxsat berish")
        answer(true)
        allow(Manifest.permission.POST_NOTIFICATIONS)
        rule.activityRule.scenario.recreate()
        phone.bars()
        phone.see("Berilganlari")
        val n = phone.keys().count { it == "Ruxsat berish" }
        assertTrue("$n", n >= 1)
        phone.tap("Ruxsat berish")
        val action = opened()?.action
        assertTrue("$action", action in setOf(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    /** Hamma sahifadagi hamma narsa bir martadan bosiladi: hech biri ilovani qulatmasligi kerak. */
    @Test
    fun nothingCrashesWhenEverythingIsPressed() {
        allow(*Grants.bluetooth)
        c.notes.add("yozuv")
        c.reminders.add("har kuni 8:00 dori")
        c.log.add(LogEntry.BAD + "Nimadir - bo'lmadi")
        c.settings.setTaxiPlaces("uy=40.3,71.7")
        c.settings.setPhones("+998901234567")
        for (page in listOf("Buyruqlar", "Nokia ulash", "Ruxsatlar", "Yozuvlar", "Eslatmalar", "Rejimlar", "SMS", "AI", "Taksi", "Jurnal", "Sozlamalar", "Kompyuter", "Saytlar")) {
            if (page == "Saytlar") phone.tap("Sozlamalar") else if (!phone.can(page)) continue
            phone.tap(page, last = true)
            val names = phone.keys().distinct()
            assertTrue("$page: ${names.size}", names.size > 1)
            for (name in names) {
                if (name == "Orqaga" || !phone.can(name)) continue
                phone.tap(name)
                rule.onRoot().assertExists()
                if (phone.can("Jurnal") && phone.can("Buyruqlar")) Unit else home()
                if (page == "Saytlar") phone.tap("Sozlamalar")
                phone.tap(page, last = true)
            }
            home()
        }
    }

    private fun androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>.onRoot() = onAllNodes(androidx.compose.ui.test.isRoot())[0]
}
