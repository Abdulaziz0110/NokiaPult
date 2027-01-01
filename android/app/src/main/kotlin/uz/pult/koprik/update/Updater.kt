package uz.pult.koprik.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import uz.pult.koprik.BuildConfig
import uz.pult.koprik.PultApp

/** Eng yangi versiyaning tavsifi (APK yonidagi .json fayl). */
data class Release(val code: Int, val name: String, val sha256: String, val size: Long, val notes: List<String>) {
    companion object {
        /** Tushunarsiz faylda null. */
        fun parse(text: String): Release? = try {
            val json = JSONObject(text)
            val notes = json.optJSONArray("notes")
            Release(
                json.getInt("versionCode"), json.getString("versionName"), json.getString("sha256").lowercase(), json.optLong("size"),
                List(notes?.length() ?: 0) { notes?.optString(it).orEmpty() }
            ).takeIf { it.code > 0 && it.sha256.length == 64 }
        } catch (e: JSONException) {
            null
        }
    }
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data class Ready(val release: Release, val file: File) : UpdateState
    data class Installing(val release: Release) : UpdateState
    data class Failed(val reason: Reason) : UpdateState

    enum class Reason { NETWORK, DAMAGED, INSTALL }
}

/**
 * Ilovani GitHub dan yangilaydi. Ilova ochilganda, ko'pi bilan 6 soatda bir marta tekshiradi. Yuklangan versiya ilova
 * yopilganda (Nokia ulanmagan paytda) yoki foydalanuvchi bosganda o'rnatiladi.
 */
class Updater(
    private val context: Context,
    private val scope: CoroutineScope,
    private val base: String = "https://github.com/${BuildConfig.REPO}/releases/download/${BuildConfig.TAG}/",
    private val current: Int = BuildConfig.VERSION_CODE,
    /** O'rnatish hozir ishga xalaqit beradimi. */
    private val inUse: () -> Boolean = { false },
    /** O'rnatishdan oldin: zaxira olish uchun. */
    private val before: () -> Unit = {},
) {
    private val prefs = context.getSharedPreferences("update", Context.MODE_PRIVATE)
    private val folder = File(context.cacheDir, "update")
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    /** Ilova ekranda emas. */
    @Volatile
    private var hidden = true

    private val busy get() = _state.value.let { it is UpdateState.Checking || it is UpdateState.Downloading || it is UpdateState.Installing }

    fun opened(now: Long = System.currentTimeMillis()) {
        hidden = false
        if (busy || _state.value is UpdateState.Ready) return
        val last = prefs.getLong(LAST, 0)
        if (now - last in 0 until PERIOD_MS && _state.value !is UpdateState.Available && prefs.getInt(PENDING, 0) <= current) return
        check(manual = false)
    }

    fun check(manual: Boolean) {
        if (busy) return
        _state.value = UpdateState.Checking
        scope.launch {
            val release = try {
                withContext(Dispatchers.IO) { fetch() }
            } catch (e: IOException) {
                _state.value = if (manual) UpdateState.Failed(UpdateState.Reason.NETWORK) else UpdateState.Idle
                return@launch
            }
            prefs.edit().putLong(LAST, System.currentTimeMillis()).apply()
            if (release == null || release.code <= current) {
                _state.value = if (manual) UpdateState.UpToDate else UpdateState.Idle
                withContext(Dispatchers.IO) { folder.deleteRecursively() }
                return@launch
            }
            _state.value = UpdateState.Available(release)
            // Mobil internet foydalanuvchiniki: u yerda faqat so'ralganda yuklanadi.
            if (!manual && !metered()) load(release)
        }
    }

    /** "Yangilash" bosildi. */
    fun update() {
        when (val now = _state.value) {
            is UpdateState.Available -> scope.launch { if (load(now.release)) install() }
            is UpdateState.Ready -> scope.launch { install() }
            else -> Unit
        }
    }

    /** Ilova yopildi: jimgina o'rnatish uchun qulay payt. */
    fun closed() {
        hidden = true
        val ready = _state.value as? UpdateState.Ready ?: return
        if (inUse() || Build.VERSION.SDK_INT < 31 || !canInstall() || prefs.getInt(ASKED, 0) == ready.release.code) return
        scope.launch { install() }
    }

    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun permissionSettings(): Intent = Intent(ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))

    private fun metered(): Boolean = context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: true

    private fun open(name: String): HttpURLConnection {
        val link = URL(base + name).openConnection() as HttpURLConnection
        link.connectTimeout = 10_000
        link.readTimeout = 20_000
        link.useCaches = false
        link.setRequestProperty("User-Agent", "PultKoprik")
        return link
    }

    /** Hali hech narsa chiqarilmagan bo'lsa null. */
    private fun fetch(): Release? {
        val link = open(BuildConfig.APK + ".json")
        try {
            val code = link.responseCode
            if (code == 404) return null
            if (code != 200) throw IOException("HTTP $code")
            return Release.parse(link.inputStream.bufferedReader().use { it.readText() })
        } finally {
            link.disconnect()
        }
    }

    private fun fileOf(release: Release) = File(folder, "koprik-${release.code}.apk")

    private suspend fun load(release: Release): Boolean {
        _state.value = UpdateState.Downloading(release, 0f)
        val file = fileOf(release)
        val end = withContext(Dispatchers.IO) {
            try {
                folder.mkdirs()
                folder.listFiles()?.forEach { if (it != file) it.delete() }
                if (!(file.isFile && hash(file) == release.sha256)) download(release, file)
                if (hash(file) == release.sha256) UpdateState.Ready(release, file) else {
                    file.delete()
                    UpdateState.Failed(UpdateState.Reason.DAMAGED)
                }
            } catch (e: IOException) {
                file.delete()
                UpdateState.Failed(UpdateState.Reason.NETWORK)
            }
        }
        if (end is UpdateState.Ready) prefs.edit().putInt(PENDING, release.code).apply()
        _state.value = end
        return end is UpdateState.Ready
    }

    private fun download(release: Release, file: File) {
        val link = open(BuildConfig.APK + ".apk")
        try {
            if (link.responseCode != 200) throw IOException("HTTP ${link.responseCode}")
            val total = link.contentLengthLong.takeIf { it > 0 } ?: release.size
            var done = 0L
            var shown = 0f
            link.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        done += n
                        val progress = if (total > 0) (done.toFloat() / total).coerceAtMost(1f) else 0f
                        if (progress - shown > 0.01f) {
                            shown = progress
                            _state.value = UpdateState.Downloading(release, progress)
                        }
                    }
                }
            }
        } finally {
            link.disconnect()
        }
    }

    private suspend fun install() {
        val ready = _state.value as? UpdateState.Ready ?: return
        _state.value = UpdateState.Installing(ready.release)
        try {
            withContext(Dispatchers.IO) {
                before()
                commit(ready.file)
            }
        } catch (e: IOException) {
            _state.value = UpdateState.Failed(UpdateState.Reason.INSTALL)
        } catch (e: SecurityException) {
            _state.value = UpdateState.Failed(UpdateState.Reason.INSTALL)
        }
    }

    private fun commit(file: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        params.setSize(file.length())
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, file.length()).use { output ->
                file.inputStream().use { it.copyTo(output) }
                session.fsync(output)
            }
            val intent = Intent(context, InstallReceiver::class.java).setPackage(context.packageName)
            // Tizim natijani shu intent ichiga yozadi, shuning uchun o'zgaradigan bo'lishi shart.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            session.commit(PendingIntent.getBroadcast(context, id, intent, flags).intentSender)
        }
    }

    /** Tizimning o'rnatish haqidagi javobi. */
    fun answered(status: Int, confirm: Intent?) {
        val now = _state.value
        val release = (now as? UpdateState.Installing)?.release ?: (now as? UpdateState.Ready)?.release ?: return
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // Tizim so'ramoqchi: keyingi safar fonda emas, faqat bosilganda.
                prefs.edit().putInt(ASKED, release.code).apply()
                _state.value = UpdateState.Ready(release, fileOf(release))
                if (confirm != null && !hidden) context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> _state.value = UpdateState.Idle
            PackageInstaller.STATUS_FAILURE_ABORTED -> _state.value = UpdateState.Ready(release, fileOf(release))
            else -> _state.value = UpdateState.Failed(UpdateState.Reason.INSTALL)
        }
    }

    companion object {
        const val PERIOD_MS = 6 * 60 * 60 * 1000L
        private const val LAST = "last"
        private const val ASKED = "asked"

        /** Yuklangan, lekin hali o'rnatilmagan versiya. */
        private const val PENDING = "pending"

        fun hash(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
            return digest.digest().joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
        }
    }
}

/** Tizimdan o'rnatish natijasini oladi. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? PultApp ?: return
        val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }
        app.container.updater.answered(intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE), confirm)
    }
}

/** "Nima yangi": yangi versiya birinchi ochilganda bir marta. Faqat oxirgi raqami o'zgargan tuzatishlarda chiqmaydi. */
class News(context: Context, upgraded: Boolean, versionName: String = BuildConfig.VERSION_NAME) {
    private val version = versionName.substringBeforeLast('.')
    private val prefs = context.getSharedPreferences("update", Context.MODE_PRIVATE)
    private val firstStart = !prefs.contains(SEEN) && !upgraded

    private val _due = MutableStateFlow(!firstStart && prefs.getString(SEEN, null) != version)
    val due: StateFlow<Boolean> = _due.asStateFlow()

    init {
        if (firstStart) seen()
    }

    fun seen() {
        prefs.edit().putString(SEEN, version).apply()
        _due.value = false
    }

    private companion object {
        const val SEEN = "news"
    }
}
