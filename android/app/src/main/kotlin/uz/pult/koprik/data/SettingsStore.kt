package uz.pult.koprik.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import java.security.SecureRandom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uz.pult.server.Json
import uz.pult.server.Step

/** Bir bosishda bir nechta ish: foydalanuvchining o'z rejimi. */
data class Mode(val id: String, val title: String, val steps: List<Step>)

data class AppSettings(
    val pin: String = "",
    /** Foydalanuvchi ko'prikni yoqib qo'ygan: telefon yoki ilova qayta ochilganda o'zi davom etadi. */
    val wanted: Boolean = false,
    val autoStart: Boolean = true,
    /** Kompyuterdagi yoki Termux dagi qo'shimcha server; bo'sh - yo'q. */
    val extraUrl: String = "",
    val extraPin: String = "",
    val autoTermux: Boolean = false,
    val smsEnabled: Boolean = false,
    val allowedPhones: String = "",
    val lastCounter: Long = 0L,
    val taxiPlaces: String = "",
    val aiKey: String = "",
    val sayReminders: Boolean = true,
    val sites: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    /** null - tayyor rejimlar o'zgartirilmagan. */
    val modes: List<Mode>? = null,
    /** Nokia oxirgi marta qachon ulangani va nomi. */
    val seenAt: Long = 0L,
    val seenName: String = "",
    /** Foydalanuvchi yozib qo'ygan Bluetooth manzili (Nokia ga terish uchun). */
    val address: String = "",
)

/** Sozlamalar (SharedPreferences): ilova, xizmat va SMS umumiy ishlatadi. 2.x dagi kalitlar o'z holicha qolgan. */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    /** 2.x dan yangilangan (yoki oldin ochilgan). */
    val upgraded: Boolean = prefs.contains(K_PIN) || prefs.contains(K_URL)
    private val state: MutableStateFlow<AppSettings>

    init {
        if (prefs.getString(K_PIN, "").isNullOrEmpty()) change { putString(K_PIN, newPin()) }
        // 2.x da ko'prik avtomatik ishlagan: yangilangandan keyin ham o'zi yonsin
        if (!prefs.contains(K_WANTED)) change { putBoolean(K_WANTED, upgraded) }
        state = MutableStateFlow(read())
    }

    val flow: StateFlow<AppSettings> = state.asStateFlow()
    fun load(): AppSettings = state.value

    private fun read(): AppSettings = AppSettings(
        pin = prefs.getString(K_PIN, null).orEmpty(),
        wanted = prefs.getBoolean(K_WANTED, false),
        autoStart = prefs.getBoolean(K_AUTOSTART, true),
        extraUrl = prefs.getString(K_URL, null).orEmpty(),
        extraPin = prefs.getString(K_EXTRA_PIN, null).orEmpty(),
        autoTermux = prefs.getBoolean(K_AUTOTERMUX, false),
        smsEnabled = prefs.getBoolean(K_SMS, false),
        allowedPhones = prefs.getString(K_PHONES, null).orEmpty(),
        lastCounter = prefs.getLong(K_COUNTER, 0L),
        taxiPlaces = prefs.getString(K_TAXI, null).orEmpty(),
        aiKey = prefs.getString(K_AI, null).orEmpty(),
        sayReminders = prefs.getBoolean(K_SAY, true),
        sites = prefs.getString(K_SITES, null).orEmpty().split('\n').filter { it.isNotBlank() },
        hidden = prefs.getString(K_HIDDEN, null).orEmpty().split(',').filter { it.isNotEmpty() }.toSet(),
        modes = prefs.getString(K_MODES, null)?.let(::parseModes),
        seenAt = prefs.getLong(K_SEEN, 0L),
        seenName = prefs.getString(K_SEEN_NAME, null).orEmpty(),
        address = prefs.getString(K_ADDRESS, null).orEmpty(),
    )

    private fun change(edit: SharedPreferences.Editor.() -> Unit) = prefs.edit().apply(edit).apply()

    @Synchronized
    private fun set(edit: SharedPreferences.Editor.() -> Unit) {
        change(edit)
        state.value = read()
    }

    /** Ko'prik oxirgi marta telefonning nechanchi yoqilishida ishlagan. */
    var boot: Int
        get() = prefs.getInt(K_BOOT, -1)
        set(v) = change { putInt(K_BOOT, v) }

    fun setPin(pin: String) = set { putString(K_PIN, pin.trim()) }
    fun setWanted(on: Boolean) = set { putBoolean(K_WANTED, on) }
    fun setAutoStart(on: Boolean) = set { putBoolean(K_AUTOSTART, on) }
    fun setExtra(url: String, pin: String) = set { putString(K_URL, normalizeUrl(url)); putString(K_EXTRA_PIN, pin.trim()) }
    fun setAutoTermux(on: Boolean) = set { putBoolean(K_AUTOTERMUX, on) }
    fun setSms(on: Boolean) = set { putBoolean(K_SMS, on) }
    fun setPhones(text: String) = set { putString(K_PHONES, text.trim()) }
    fun setTaxiPlaces(text: String) = set { putString(K_TAXI, text.trim()) }
    fun setAiKey(key: String) = set { putString(K_AI, key.trim()) }
    fun setSayReminders(on: Boolean) = set { putBoolean(K_SAY, on) }
    fun setSites(list: List<String>) = set { putString(K_SITES, list.joinToString("\n")) }
    fun setAddress(text: String) = set { putString(K_ADDRESS, text.trim()) }
    fun setModes(list: List<Mode>?) = set { if (list == null) remove(K_MODES) else putString(K_MODES, writeModes(list)) }

    fun setShown(id: String, shown: Boolean) {
        val now = load().hidden
        set { putString(K_HIDDEN, (if (shown) now - id else now + id).joinToString(",")) }
    }

    fun setSeen(name: String, time: Long = System.currentTimeMillis()) = set { putLong(K_SEEN, time); putString(K_SEEN_NAME, name) }

    /** Hisoblagichni faqat oshiradi: qayta yuborilgan SMS ikki marta bajarilmaydi. Darhol diskka yoziladi. */
    @SuppressLint("ApplySharedPref")
    @Synchronized
    fun advanceCounter(value: Long): Boolean {
        if (value <= prefs.getLong(K_COUNTER, 0L)) return false
        prefs.edit().putLong(K_COUNTER, value).commit()
        state.value = read()
        return true
    }

    fun resetCounter() = set { putLong(K_COUNTER, 0L) }

    /** Zaxira uchun: parol va kalitlarsiz. */
    fun export(): Map<String, Any?> = load().let { s ->
        mapOf(
            "autoStart" to s.autoStart, "phones" to s.allowedPhones, "taxi" to s.taxiPlaces, "say" to s.sayReminders, "url" to s.extraUrl,
            "sites" to s.sites, "hidden" to s.hidden.toList(), "modes" to s.modes?.let { Json.parse(writeModes(it)) }, "address" to s.address,
        )
    }

    fun restore(m: Map<*, *>) = set {
        (m["autoStart"] as? Boolean)?.let { putBoolean(K_AUTOSTART, it) }
        (m["say"] as? Boolean)?.let { putBoolean(K_SAY, it) }
        (m["phones"] as? String)?.let { putString(K_PHONES, it) }
        (m["taxi"] as? String)?.let { putString(K_TAXI, it) }
        (m["url"] as? String)?.let { putString(K_URL, it) }
        (m["address"] as? String)?.let { putString(K_ADDRESS, it) }
        (m["sites"] as? List<*>)?.let { putString(K_SITES, it.filterIsInstance<String>().joinToString("\n")) }
        (m["hidden"] as? List<*>)?.let { putString(K_HIDDEN, it.filterIsInstance<String>().joinToString(",")) }
        (m["modes"] as? List<*>)?.let { putString(K_MODES, Json.write(it)) }
    }

    companion object {
        const val FILE = "koprik"
        private const val K_URL = "url"
        private const val K_PIN = "pin"
        private const val K_PHONES = "phones"
        private const val K_SMS = "sms"
        private const val K_COUNTER = "counter"
        private const val K_TAXI = "taxi_places"
        private const val K_AUTOSTART = "autostart"
        private const val K_AUTOTERMUX = "autotermux"
        private const val K_WANTED = "wanted"
        private const val K_BOOT = "boot"
        private const val K_EXTRA_PIN = "extra_pin"
        private const val K_AI = "ai_key"
        private const val K_SAY = "say_reminders"
        private const val K_SITES = "sites"
        private const val K_HIDDEN = "hidden"
        private const val K_MODES = "modes"
        private const val K_SEEN = "seen"
        private const val K_SEEN_NAME = "seen_name"
        private const val K_ADDRESS = "bt_address"

        /** Nokia tugmalarida tez teriladigan 6 ta raqam. */
        fun newPin(): String = SecureRandom().let { r -> (1..6).joinToString("") { r.nextInt(10).toString() } }

        fun normalizeUrl(raw: String): String {
            val s = raw.trim().trimEnd('/')
            return if (s.isEmpty() || s.startsWith("http://") || s.startsWith("https://")) s else "http://$s"
        }

        private fun writeModes(list: List<Mode>): String =
            Json.write(list.map { m -> mapOf("id" to m.id, "title" to m.title, "steps" to m.steps.map { listOf(it.id, it.arg) }) })

        private fun parseModes(text: String): List<Mode>? = (Json.parseOrNull(text) as? List<*>)?.mapNotNull { x ->
            val m = x as? Map<*, *> ?: return@mapNotNull null
            val steps = (m["steps"] as? List<*>).orEmpty().mapNotNull { s ->
                val p = s as? List<*> ?: return@mapNotNull null
                Step(p.getOrNull(0) as? String ?: return@mapNotNull null, p.getOrNull(1) as? String ?: "")
            }
            Mode(m["id"] as? String ?: return@mapNotNull null, m["title"] as? String ?: return@mapNotNull null, steps)
        }
    }
}
