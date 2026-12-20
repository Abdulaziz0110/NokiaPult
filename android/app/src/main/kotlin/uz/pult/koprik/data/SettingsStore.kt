package uz.pult.koprik.data

import android.annotation.SuppressLint
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val serverUrl: String = DEFAULT_URL,
    val pin: String = "",
    val allowedPhones: String = "",
    val smsEnabled: Boolean = false,
    val lastCounter: Long = 0L,
    val taxiPlaces: String = "",
    val autoStart: Boolean = true,
    val autoTermux: Boolean = true,
) {
    companion object {
        const val DEFAULT_URL = "http://127.0.0.1:8080"
    }
}

/** Sozlamalar (SharedPreferences) - ilova, xizmat va worker lar umumiy ishlatadi. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("koprik", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val flow: StateFlow<AppSettings> = state.asStateFlow()

    private fun read(): AppSettings = AppSettings(
        serverUrl = prefs.getString(K_URL, null) ?: AppSettings.DEFAULT_URL,
        pin = prefs.getString(K_PIN, null) ?: "",
        allowedPhones = prefs.getString(K_PHONES, null) ?: "",
        smsEnabled = prefs.getBoolean(K_SMS, false),
        lastCounter = prefs.getLong(K_COUNTER, 0L),
        taxiPlaces = prefs.getString(K_TAXI, null) ?: "",
        autoStart = prefs.getBoolean(K_AUTOSTART, true),
        autoTermux = prefs.getBoolean(K_AUTOTERMUX, true),
    )

    fun load(): AppSettings = state.value

    @Synchronized
    fun saveConnection(serverUrl: String, pin: String, allowedPhones: String) {
        prefs.edit()
            .putString(K_URL, normalizeUrl(serverUrl))
            .putString(K_PIN, pin.trim())
            .putString(K_PHONES, allowedPhones.trim())
            .apply()
        state.value = read()
    }

    @Synchronized
    fun setAutoStart(on: Boolean) {
        prefs.edit().putBoolean(K_AUTOSTART, on).apply()
        state.value = read()
    }

    @Synchronized
    fun setAutoTermux(on: Boolean) {
        prefs.edit().putBoolean(K_AUTOTERMUX, on).apply()
        state.value = read()
    }

    @Synchronized
    fun saveTaxiPlaces(text: String) {
        prefs.edit().putString(K_TAXI, text.trim()).apply()
        state.value = read()
    }

    @Synchronized
    fun setSmsEnabled(on: Boolean) {
        prefs.edit().putBoolean(K_SMS, on).apply()
        state.value = read()
    }

    /** Hisoblagichni faqat oshiradi (qayta yuborilgan SMS ni bajarmaslik uchun). commit - darhol diskka. */
    @SuppressLint("ApplySharedPref") // ataylab commit: hisoblagich darhol diskka yozilishi shart
    @Synchronized
    fun advanceCounter(value: Long): Boolean {
        if (value <= prefs.getLong(K_COUNTER, 0L)) return false
        prefs.edit().putLong(K_COUNTER, value).commit()
        state.value = read()
        return true
    }

    @SuppressLint("ApplySharedPref")
    @Synchronized
    fun resetCounter() {
        prefs.edit().putLong(K_COUNTER, 0L).commit()
        state.value = read()
    }

    companion object {
        private const val K_URL = "url"
        private const val K_PIN = "pin"
        private const val K_PHONES = "phones"
        private const val K_SMS = "sms"
        private const val K_COUNTER = "counter"
        private const val K_TAXI = "taxi_places"
        private const val K_AUTOSTART = "autostart"
        private const val K_AUTOTERMUX = "autotermux"

        fun normalizeUrl(raw: String): String {
            var s = raw.trim().trimEnd('/')
            if (s.isEmpty()) return AppSettings.DEFAULT_URL
            if (!s.startsWith("http://") && !s.startsWith("https://")) s = "http://$s"
            return s
        }
    }
}
