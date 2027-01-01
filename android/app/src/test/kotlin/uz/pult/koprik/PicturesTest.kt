package uz.pult.koprik

import android.bluetooth.BluetoothManager
import android.os.BatteryManager
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import uz.pult.koprik.bt.BridgeState
import uz.pult.koprik.bt.Trouble
import uz.pult.koprik.data.LogEntry
import uz.pult.koprik.ui.Grants
import uz.pult.koprik.ui.MainActivity

/** Har bir sahifaning rasmi: hammasini ko'z bilan ko'rish uchun (PICTURES=1 bilan ishlaydi). */
@RunWith(AndroidJUnit4::class)
@Config(application = TestApp::class, qualifiers = "w360dp-h780dp-xhdpi")
abstract class Pictures(private val folder: String, fontScale: Float = 1f) {
    @get:org.junit.Rule(order = 0)
    val scale = FontScale(fontScale)

    @get:org.junit.Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()
    private val phone by lazy { Phone(rule) }

    @Before
    fun start() {
        assumeTrue("faqat so'ralganda", System.getenv("PICTURES") != null)
        shadowOf(rule.activity.getSystemService(BatteryManager::class.java)).setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, 87)
        shadowOf(rule.activity.application).grantPermissions(*Grants.bluetooth, android.Manifest.permission.POST_NOTIFICATIONS)
        rule.activity.getSystemService(BluetoothManager::class.java).adapter.let {
            shadowOf(it).setEnabled(true)
            it.name = "Redmi Note 12"
        }
        rule.activityRule.scenario.recreate()
        phone.bars()
    }

    private fun shot(name: String) {
        phone.pass(400)
        phone.save("$folder/$name")
    }

    private fun bridge(s: BridgeState) {
        phone.app.bridge.set { s }
        phone.pass(300)
    }

    private fun events() {
        val now = System.currentTimeMillis()
        val lines = listOf(
            LogEntry.OK + "Batareya", LogEntry.OK + "Ob-havo: Farg'ona", LogEntry.BAD + "Ekranni qulflash - Ekran boshqaruvi yoqilmagan",
            "Ulandi: Nokia C2-01", LogEntry.OK + "Kelgan xabarlar", LogEntry.OK + "Fonar yoq", LogEntry.OK + "AI ga savol: Farg'onadan Toshkentgacha necha kilometr yo'l bosiladi",
        )
        lines.forEachIndexed { i, t -> phone.app.log.add(t, now - (lines.size - i) * 190_000L) }
    }

    @Test
    fun home() {
        shot("01-ochiq")
        bridge(BridgeState(trouble = Trouble.NO_PERMISSION))
        shot("02-ruxsat")
        bridge(BridgeState(on = true))
        shot("03-yangi")
        bridge(BridgeState(on = true, trouble = Trouble.BLUETOOTH_OFF))
        shot("04-bluetooth-ochiq")
        events()
        phone.app.settings.setSeen("Nokia C2-01", System.currentTimeMillis() - 4 * 60_000)
        bridge(BridgeState(on = true))
        shot("05-tayyor")
        bridge(BridgeState(on = true, visibleUntil = System.currentTimeMillis() + 272_000))
        shot("06-korinadi")
        bridge(BridgeState(on = true, nokia = "Nokia C2-01"))
        shot("07-ulandi")
        bridge(BridgeState(on = true, wrongPinAt = System.currentTimeMillis()))
        shot("08-pin")
        phone.tap("Ko'rish")
        shot("09-ulash-pin")
    }

    @Test
    fun pages() {
        events()
        bridge(BridgeState(on = true))
        phone.tap("Buyruqlar")
        shot("10-buyruqlar")
        phone.write("mus")
        phone.keyboard(260)
        shot("11-qidiruv-klaviatura")
        phone.keyboard(0)
        phone.tap("Tozalash")
        phone.tap("Telefon")
        shot("12-guruh")
        phone.tap("Batareya")
        phone.tap("Bajarish")
        phone.see("Bajarildi")
        shot("13-sinov")
        phone.back()
        phone.find("Ekranni qulflash")
        phone.tap("Ekranni qulflash")
        phone.tap("Bajarish")
        phone.see("Bajarilmadi")
        shot("14-sinov-xato")
        phone.back()
        phone.back()
        phone.find("Ovoz va musiqa")
        phone.tap("Ovoz va musiqa")
        phone.tap("Ovoz darajasi")
        shot("15-variantlar")
        phone.back()
        phone.back()
        phone.back()
        phone.tap("Nokia ulash", last = true)
        shot("20-ulash")
        phone.tap("Nokia Redmi'ni topmayaptimi?")
        phone.write("5C:40:71:4A:B2:F0")
        shot("21-manzil")
        phone.back()
        phone.tap("PIN'ni o'zgartirish")
        shot("22-pin")
        phone.back()
        phone.back()
        phone.tap("Ruxsatlar")
        shot("23-ruxsatlar")
        phone.back()
        phone.tap("Yozuvlar")
        shot("24-yozuv-bosh")
        for (t in listOf("Non va sut olish", "Ertaga soat 9 da bank, pasportni unutmaslik", "Kalit qo'shnida", "Dars jadvali: dushanba algebra, chorshanba ma'lumotlar bazasi")) {
            phone.write(t)
            phone.tap("Qo'shish")
        }
        shot("25-yozuvlar")
        phone.tap("Olib tashlash: Non va sut olish")
        shot("26-qaytarish")
        phone.back()
        phone.tap("Eslatmalar")
        shot("27-eslatma-bosh")
        phone.write("Dori ichish")
        phone.tap("Soat bo'yicha")
        phone.tap("Har kuni")
        shot("28-eslatma-soat")
        phone.tap("Eslatma qo'yish")
        phone.tap("10 daqiqadan keyin")
        phone.tap("Eslatma qo'yish")
        shot("29-eslatmalar")
        phone.back()
        phone.tap("Rejimlar")
        shot("30-rejimlar")
        phone.tap("Uyqu rejimi")
        shot("31-rejim")
        phone.tap("Qadam qo'shish")
        shot("32-qadam")
        phone.back()
        phone.back()
        phone.back()
    }

    @Test
    fun more() {
        phone.tap("SMS")
        shot("40-sms")
        phone.write("+998901234567")
        phone.tap("Qo'shish")
        phone.app.settings.advanceCounter(17)
        shot("41-sms-raqam")
        phone.back()
        phone.tap("AI")
        shot("42-ai")
        phone.back()
        phone.tap("Taksi")
        shot("43-taksi-bosh")
        phone.write("uy")
        phone.tap("Hozirgi joyim")
        phone.see("40.3864")
        phone.tap("Qo'shish")
        phone.write("ish")
        phone.write("https://yandex.uz/maps/?ll=71.78%2C40.38", 1)
        shot("44-taksi")
        phone.back()
        phone.tap("Jurnal")
        shot("45-jurnal-bosh")
        events()
        shot("46-jurnal")
        phone.back()
        phone.tap("Kompyuter")
        shot("47-kompyuter")
        phone.back()
        phone.tap("Sozlamalar")
        shot("48-sozlamalar")
        phone.tap("Nima yangi")
        shot("49-nima-yangi")
        phone.back()
        phone.tap("Saytlar")
        shot("50-saytlar")
    }
}

class LightPictures : Pictures("yorug")

@Config(application = TestApp::class, qualifiers = "w360dp-h780dp-night-xhdpi")
class DarkPictures : Pictures("qorongi")

@Config(application = TestApp::class, qualifiers = "w320dp-h568dp-xhdpi")
class SmallPictures : Pictures("kichik")

@Config(application = TestApp::class, qualifiers = "w360dp-h780dp-xhdpi")
class LargePictures : Pictures("katta", 1.5f)

@Config(application = TestApp::class, qualifiers = "w780dp-h360dp-land-xhdpi")
class WidePictures : Pictures("yonbosh")
