package uz.pult.koprik

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import uz.pult.koprik.data.LogStore
import uz.pult.koprik.data.Mode
import uz.pult.koprik.data.SettingsStore
import uz.pult.koprik.remind.ReminderReceiver
import uz.pult.koprik.update.News
import uz.pult.server.Step

/** Saqlanadigan narsalar: 2.x dan o'tish, zaxira, jurnal, eslatma budilniklari. */
@RunWith(AndroidJUnit4::class)
@Config(application = TestApp::class)
class DataTest {
    private val app: TestApp = ApplicationProvider.getApplicationContext()
    private val c get() = app.container

    private fun until(what: String, f: () -> Boolean) {
        val end = System.currentTimeMillis() + 8_000
        while (!f()) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
            if (System.currentTimeMillis() > end) throw AssertionError(what)
            Thread.sleep(10)
        }
    }

    @Test
    fun settingsOfVersion2Stay() {
        val prefs = app.getSharedPreferences(SettingsStore.FILE, Context.MODE_PRIVATE)
        prefs.edit().clear().putString("url", "http://127.0.0.1:8080").putString("pin", "eski-pin").putString("phones", "+998901234567")
            .putBoolean("sms", true).putLong("counter", 41L).putString("taxi_places", "uy=40.3864,71.7864").putBoolean("autostart", false).commit()
        val s = SettingsStore(app).load()
        assertEquals("eski-pin", s.pin)
        assertEquals("+998901234567", s.allowedPhones)
        assertEquals(41L, s.lastCounter)
        assertEquals("uy=40.3864,71.7864", s.taxiPlaces)
        assertTrue(s.smsEnabled && !s.autoStart)
        assertTrue("ko'prik yangilangandan keyin ham o'zi yonadi", s.wanted)
        assertTrue(News(app.also { it.getSharedPreferences("update", 0).edit().clear().commit() }, true).due.value)
    }

    @Test
    fun newInstallationGetsItsOwnPin() {
        app.getSharedPreferences(SettingsStore.FILE, Context.MODE_PRIVATE).edit().clear().commit()
        val first = SettingsStore(app)
        assertFalse(first.upgraded)
        val s = first.load()
        assertTrue(s.pin, s.pin.length == 6 && s.pin.all { it.isDigit() })
        assertFalse(s.wanted)
        assertEquals("qayta ochilganda o'zgarmaydi", s.pin, SettingsStore(app).load().pin)
        assertNotEquals(SettingsStore.newPin(), SettingsStore.newPin())
        app.getSharedPreferences("update", 0).edit().clear().commit()
        assertFalse("yangi o'rnatilganda 'Nima yangi' chiqmaydi", News(app, upgraded = false).due.value)
    }

    @Test
    fun journalOfVersion2Opens() {
        val file = app.getDatabasePath("koprik.db")
        app.deleteDatabase("koprik.db")
        file.parentFile?.mkdirs()
        // Room yaratgan eski bazaning o'zi
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE IF NOT EXISTS `log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `time` INTEGER NOT NULL, `text` TEXT NOT NULL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT INTO log(time,text) VALUES(1000,'BT buyruq: fonar_on')")
            db.version = 1
        }
        val log = LogStore(app)
        log.load()
        assertEquals(listOf("BT buyruq: fonar_on"), log.entries.value.map { it.text })
        repeat(230) { log.add("\u2713 qator $it") }
        assertEquals(200, log.entries.value.size)
        val old = log.clear()
        assertEquals(0, log.entries.value.size)
        log.restore(old)
        assertEquals(old, log.entries.value)
        assertEquals(old, LogStore(app).also { it.load() }.entries.value)
    }

    @Test
    fun backupComesBackWithoutSecrets() {
        c.settings.setPin("maxfiy-pin")
        c.settings.setAiKey("maxfiy-kalit")
        c.settings.setTaxiPlaces("uy=40.3864,71.7864")
        c.settings.setModes(listOf(Mode("rejim_7", "Ish \"kuni\"", listOf(Step("ovoz_foiz", "0"), Step("fonar_off", "")))))
        c.settings.setShown("tebran", false)
        c.settings.setSites(listOf("kun.uz", "olx.uz"))
        c.notes.set(listOf("bir", "ikki"))
        c.reminders.add("har kuni 8:00 dori")
        val text = c.backup.write()
        assertFalse("maxfiy" in text)
        c.settings.setTaxiPlaces("")
        c.settings.setModes(null)
        c.settings.setShown("tebran", true)
        c.settings.setSites(emptyList())
        c.notes.set(listOf("ikki", "uch"))
        c.reminders.set(emptyList())
        assertFalse(c.backup.read("{}") || c.backup.read("salom"))
        assertTrue(c.backup.read(text))
        val s = c.settings.load()
        assertEquals("uy=40.3864,71.7864", s.taxiPlaces)
        assertEquals(Mode("rejim_7", "Ish \"kuni\"", listOf(Step("ovoz_foiz", "0"), Step("fonar_off", ""))), s.modes?.single())
        assertEquals(setOf("tebran"), s.hidden)
        assertEquals(listOf("kun.uz", "olx.uz"), s.sites)
        assertEquals(listOf("ikki", "uch", "bir"), c.notes.all())
        assertEquals("dori", c.reminders.all().single().text)
        assertEquals("maxfiy-pin", s.pin)
        repeat(5) { c.backup.automatic(); Thread.sleep(2) }
        assertEquals(3, java.io.File(app.filesDir, "zaxira").listFiles()?.size)
    }

    @Test
    fun reminderWakesThePhone() {
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
        c.reminders.add("10 choy tayyor")
        val next = alarms.nextScheduledAlarm
        assertEquals(c.reminders.all().single().at, next?.triggerAtMs)
        c.reminders.set(c.reminders.all().map { it.copy(at = System.currentTimeMillis() - 1000) })
        c.reminders.add("har kuni 8:00 dori")
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        app.sendBroadcast(Intent(app, ReminderReceiver::class.java))
        until("eslatma aytildi") { synchronized(app.phone.done) { "say choy tayyor" in app.phone.done } }
        assertEquals(listOf("vibrate", "say choy tayyor"), app.phone.done)
        assertEquals(listOf("dori"), c.reminders.all().map { it.text })
        assertEquals(c.reminders.all().single().at, alarms.scheduledAlarms.last().triggerAtMs)
        val shown = shadowOf(app.getSystemService(NotificationManager::class.java)).activeNotifications.map { it.notification.extras.getCharSequence("android.text").toString() }
        assertEquals(listOf("choy tayyor"), shown)
        c.reminders.set(emptyList())
        assertEquals("eslatma qolmasa budilnik ham o'chadi", 0, alarms.scheduledAlarms.size)
    }
}
