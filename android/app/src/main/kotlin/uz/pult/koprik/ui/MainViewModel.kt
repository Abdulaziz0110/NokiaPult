package uz.pult.koprik.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.pult.koprik.AppContainer
import uz.pult.koprik.BuildConfig
import uz.pult.koprik.R
import uz.pult.koprik.bt.BridgeService
import uz.pult.koprik.bt.BridgeState
import uz.pult.koprik.data.AppSettings
import uz.pult.koprik.data.CommandBook
import uz.pult.koprik.data.LogEntry
import uz.pult.koprik.data.Mode
import uz.pult.koprik.data.SettingsStore
import uz.pult.koprik.update.News
import uz.pult.koprik.update.Updater
import uz.pult.server.Command
import uz.pult.server.Reminder
import uz.pult.server.ToolError

/** Ilovadan sinab ko'rilayotgan buyruq. */
sealed interface Trial {
    data object None : Trial
    data class Busy(val id: String) : Trial
    data class Done(val id: String, val body: String) : Trial
}

/** Uzoqroq tekshiruv natijasi: yo'q, ketmoqda, yaxshi yoki xato. */
sealed interface Check {
    data object None : Check
    data object Busy : Check
    data class Good(val text: String) : Check
    data class Bad(val text: String) : Check
}

/** Pastda chiqadigan qisqa xabar; [undo] bo'lsa "Qaytarish" bilan. */
class Word(val text: String, val undo: (() -> Unit)? = null)

class MainViewModel(private val c: AppContainer) : ViewModel() {

    val settings: StateFlow<AppSettings> = c.settings.flow
    val bridge: StateFlow<BridgeState> = c.bridge.state
    val log: StateFlow<List<LogEntry>> = c.log.entries
    val notes: StateFlow<List<String>> = c.notesNow
    val reminders: StateFlow<List<Reminder>> = c.remindersNow
    val updater: Updater = c.updater
    val news: News = c.news
    val book: CommandBook = c.commands
    val store: SettingsStore = c.settings

    private val words = MutableStateFlow<Word?>(null)
    val word: StateFlow<Word?> = words.asStateFlow()

    fun say(text: String, undo: (() -> Unit)? = null) {
        words.value = Word(text, undo)
    }

    fun wordGone() {
        words.value = null
    }

    fun undo() {
        val w = words.value
        words.value = null
        w?.undo?.invoke()
    }

    // ---------------- ko'prik ----------------

    /** false - avval Bluetooth ruxsati kerak. */
    fun turnOn(context: Context): Boolean {
        c.settings.setWanted(true)
        return BridgeService.start(context)
    }

    fun turnOff(context: Context) {
        c.settings.setWanted(false)
        BridgeService.stop(context)
    }

    /** Ilova ochildi: yoqib qo'yilgan ko'prik to'xtab qolgan bo'lsa (telefon tozalagan), qaytadan yonadi. */
    fun opened(context: Context) {
        val s = c.settings.load()
        if (s.wanted && !c.bridge.state.value.on) BridgeService.start(context)
        c.updater.opened()
    }

    fun closed() = c.updater.closed()

    fun visible(seconds: Int) = c.bridge.set { it.copy(visibleUntil = System.currentTimeMillis() + seconds * 1000L) }

    fun setPin(pin: String) {
        c.settings.setPin(pin)
        c.nokiaDoor.forgive()
        c.bridge.set { it.copy(wrongPinAt = 0L) }
    }

    // ---------------- buyruqlar ----------------

    private val trials = MutableStateFlow<Trial>(Trial.None)
    val trial: StateFlow<Trial> = trials.asStateFlow()

    fun try_(command: Command, arg: String) {
        if (trials.value is Trial.Busy) return
        trials.value = Trial.Busy(command.id)
        viewModelScope.launch {
            val body = withContext(Dispatchers.IO) { c.server.execute(command, arg.trim()) }
            trials.value = Trial.Done(command.id, body)
        }
    }

    fun trialSeen() {
        if (trials.value is Trial.Done) trials.value = Trial.None
    }

    fun variants(command: Command, onReady: (List<String>) -> Unit) {
        viewModelScope.launch { onReady(withContext(Dispatchers.IO) { c.server.variants(command) }) }
    }

    fun setModes(list: List<Mode>) = c.settings.setModes(list)

    // ---------------- yozuv va eslatma ----------------

    private fun guarded(work: () -> String): Boolean = try {
        work()
        true
    } catch (e: ToolError) {
        say(e.text)
        false
    }

    fun addNote(text: String): Boolean = guarded { c.notes.add(text) }

    fun editNote(index: Int, text: String) {
        if (text.isBlank()) return
        c.notes.set(c.notes.all().mapIndexed { i, t -> if (i == index) text.trim() else t })
    }

    fun removeNote(context: Context, index: Int) {
        val before = c.notes.all()
        val gone = before.getOrNull(index) ?: return
        c.notes.set(before.filterIndexed { i, _ -> i != index })
        say(context.getString(R.string.removed, gone.take(30))) { c.notes.set(before) }
    }

    fun addReminder(text: String): Boolean = guarded { c.reminders.add(text) }
    fun timeOf(r: Reminder): String = c.reminders.time(r)

    fun removeReminder(context: Context, r: Reminder) {
        val before = c.reminders.all()
        c.reminders.set(before - r)
        say(context.getString(R.string.removed, r.text.take(30))) { c.reminders.set(before) }
    }

    fun clearLog(context: Context) {
        viewModelScope.launch {
            val old = withContext(Dispatchers.IO) { c.log.clear() }
            say(context.getString(R.string.log_cleared)) { viewModelScope.launch(Dispatchers.IO) { c.log.restore(old) } }
        }
    }

    // ---------------- tekshiruvlar ----------------

    private val aiCheck = MutableStateFlow<Check>(Check.None)
    val aiState: StateFlow<Check> = aiCheck.asStateFlow()

    fun saveAiKey(key: String) {
        c.settings.setAiKey(key)
        aiCheck.value = Check.None
    }

    fun checkAi(context: Context) = check(aiCheck) {
        c.ai.once(context.getString(R.string.ai_probe))
    }

    private val extraCheck = MutableStateFlow<Check>(Check.None)
    val extraState: StateFlow<Check> = extraCheck.asStateFlow()

    fun saveExtra(context: Context, url: String, pin: String) {
        c.settings.setExtra(url, pin)
        extraCheck.value = Check.None
        if (url.isNotBlank()) check(extraCheck) { context.getString(R.string.extra_ok, c.extra()?.check() ?: 0) }
    }

    private fun check(state: MutableStateFlow<Check>, work: () -> String) {
        if (state.value is Check.Busy) return
        state.value = Check.Busy
        viewModelScope.launch {
            state.value = withContext(Dispatchers.IO) {
                try {
                    Check.Good(work())
                } catch (e: ToolError) {
                    Check.Bad(e.text)
                }
            }
        }
    }

    private val placeCheck = MutableStateFlow<Check>(Check.None)

    /** Hozirgi joy koordinatasi ("40.3864,71.7864"). */
    val placeState: StateFlow<Check> = placeCheck.asStateFlow()

    fun findPlace() = check(placeCheck) {
        val body = c.phone.act("location", "")
        if (!body.startsWith("OK\n")) throw ToolError(body.removePrefix("ERR "))
        body.substring(3).split(',').take(2).joinToString(",")
    }

    fun placeSeen() {
        placeCheck.value = Check.None
    }

    // ---------------- fayllar ----------------

    /** Ilova ichidagi NokiaPult.jar ni yuborishga tayyorlaydi. */
    fun jar(context: Context): Uri? = try {
        val folder = File(context.cacheDir, "yuborish").apply { mkdirs() }
        val file = File(folder, JAR)
        context.assets.open(JAR).use { input -> file.outputStream().use { input.copyTo(it) } }
        FileProvider.getUriForFile(context, context.packageName + ".files", file)
    } catch (e: IOException) {
        null
    }

    fun saveBackup(context: Context, to: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(to, "wt")?.use { it.write(c.backup.write().toByteArray()) } != null
                } catch (e: IOException) {
                    false
                }
            }
            say(context.getString(if (ok) R.string.backup_saved else R.string.backup_failed))
        }
    }

    fun readBackup(context: Context, from: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(from)?.use { c.backup.read(it.readBytes().toString(Charsets.UTF_8)) } ?: false
                } catch (e: IOException) {
                    false
                }
            }
            say(context.getString(if (ok) R.string.backup_read else R.string.backup_wrong))
        }
    }

    fun copyReport(context: Context) {
        copy(context, c.problems.report(c.about()))
        say(context.getString(R.string.copied))
    }

    fun copy(context: Context, text: String) =
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(BuildConfig.APPLICATION_ID, text))

    companion object {
        const val JAR = "NokiaPult.jar"
    }
}
