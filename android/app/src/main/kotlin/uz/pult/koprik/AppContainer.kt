package uz.pult.koprik

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uz.pult.koprik.bt.Bridge
import uz.pult.koprik.control.ControlActions
import uz.pult.koprik.data.CommandBook
import uz.pult.koprik.data.LogEntry
import uz.pult.koprik.data.LogStore
import uz.pult.koprik.data.SettingsStore
import uz.pult.koprik.phone.PhoneActions
import uz.pult.koprik.remind.Alarms
import uz.pult.koprik.update.Backup
import uz.pult.koprik.update.News
import uz.pult.koprik.update.Problems
import uz.pult.koprik.update.Updater
import uz.pult.server.Ai
import uz.pult.server.AiSettings
import uz.pult.server.Browser
import uz.pult.server.Extra
import uz.pult.server.Happened
import uz.pult.server.ListFile
import uz.pult.server.Notes
import uz.pult.server.Phone
import uz.pult.server.PultServer
import uz.pult.server.Reminder
import uz.pult.server.Reminders
import uz.pult.server.Tools

/** Ilova bo'ylab yagona obyektlar. Sinovda ba'zilari soxtasi bilan almashtiriladi. */
class AppContainer(
    context: Context,
    full: Boolean = BuildConfig.FULL,
    tools: Tools = Tools(),
    browser: Browser = Browser(),
    aiUrl: String = AiSettings().baseUrl,
    ownPhone: ((AppContainer) -> Phone)? = null,
    updates: String? = null,
) {
    private val app = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val problems = Problems(app)
    val settings = SettingsStore(app)
    val news = News(app, settings.upgraded)
    val log = LogStore(app)
    val bridge = Bridge()
    val commands = CommandBook(app, settings, full)
    val alarms = Alarms(app)

    private val noteList = MutableStateFlow<List<String>>(emptyList())
    private val reminderList = MutableStateFlow<List<Reminder>>(emptyList())
    val notes = Notes(ListFile(File(app.filesDir, "yozuvlar.json"))) { noteList.value = it }
    val reminders = Reminders(ListFile(File(app.filesDir, "eslatmalar.json")), changed = {
        reminderList.value = it
        alarms.plan(it)
    })
    val notesNow: StateFlow<List<String>> = noteList.asStateFlow()
    val remindersNow: StateFlow<List<Reminder>> = reminderList.asStateFlow()

    val actions: PhoneActions by lazy { PhoneActions(app, ControlActions(app, settings)) }

    /** Telefon amallari: haqiqiysi yoki sinovdagisi. */
    val phone: PhoneLink = PhoneLink { ownPhone?.invoke(this) ?: actions }

    val ai = Ai { AiSettings(key = settings.load().aiKey, baseUrl = aiUrl) }

    private var extraNow: Pair<Pair<String, String>, Extra>? = null

    /** Qo'shimcha server (kompyuter yoki Termux); sozlama o'zgarsa yangisi ochiladi. */
    @Synchronized
    fun extra(): Extra? {
        val s = settings.load()
        if (s.extraUrl.isBlank()) return null
        val key = s.extraUrl to s.extraPin.ifBlank { s.pin }
        extraNow?.let { if (it.first == key) return it.second }
        return Extra(key.first, key.second).also { extraNow = key to it }
    }

    val server = PultServer(
        pin = { settings.load().pin },
        commands = { commands.shown() },
        phone = phone,
        notes = notes,
        reminders = reminders,
        ai = ai,
        tools = tools,
        browser = browser,
        sites = { settings.load().sites.ifEmpty { commands.readySites } },
        extra = ::extra,
        happened = ::happened,
        today = { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()) },
    )

    /** Bluetooth orqali kirish. */
    val nokiaDoor = server.Door()

    val backup = Backup(File(app.filesDir, "zaxira"), settings, notes, reminders)
    val updater: Updater = Updater(
        app, scope,
        base = updates ?: "https://github.com/${BuildConfig.REPO}/releases/download/${BuildConfig.TAG}/",
        inUse = { bridge.state.value.nokia != null }, before = backup::automatic,
    )

    init {
        noteList.value = notes.all()
        reminderList.value = reminders.all()
        scope.launch(Dispatchers.IO) { log.load() }
    }

    private var wrongPinLogged = 0L

    private fun happened(h: Happened) {
        when (h) {
            is Happened.Ran -> log.add(describe(h.title, h.arg, h.body))
            Happened.RightPin -> if (bridge.state.value.wrongPinAt > 0) bridge.set { it.copy(wrongPinAt = 0L) }
            Happened.WrongPin -> {
                val now = System.currentTimeMillis()
                bridge.set { it.copy(wrongPinAt = now) }
                if (now - wrongPinLogged > 60_000) log.add(LogEntry.BAD + app.getString(R.string.log_wrong_pin))
                wrongPinLogged = now
            }
        }
    }

    /** Jurnal qatori: "✓ Ob-havo: Farg'ona" yoki "✗ Ekranni qulflash: sababi". */
    private fun describe(title: String, arg: String, body: String): String {
        val name = if (arg.isBlank()) title else "$title: ${arg.trim().take(60)}"
        return if (uz.pult.server.resultOk(body)) LogEntry.OK + name else LogEntry.BAD + name + " - " + uz.pult.server.resultText(body).take(160)
    }

    /** Xato hisobotining ilova haqidagi qismi: shaxsiy ma'lumotsiz. */
    fun about(): List<String> {
        val s = settings.load()
        val b = bridge.state.value
        return listOf(
            "Ko'prik: ${if (b.on) "yoqilgan" else "o'chiq"}, ${b.trouble}${if (b.detail.isEmpty()) "" else " (${b.detail})"}",
            "Nokia oxirgi: ${if (s.seenAt == 0L) "ulanmagan" else SimpleDateFormat("dd.MM HH:mm", Locale.US).format(Date(s.seenAt))}",
            "Buyruqlar: ${commands.shown().size}, qo'shimcha server: ${if (s.extraUrl.isBlank()) "yo'q" else "bor"}, SMS: ${s.smsEnabled}, AI kaliti: ${s.aiKey.isNotBlank()}",
        )
    }
}

/** Telefon amallariga kechiktirilgan yo'l: haqiqiy amallar birinchi buyruqda ochiladi. */
class PhoneLink(private val open: () -> Phone) : Phone {
    private var real: Phone? = null

    @Synchronized
    private fun get(): Phone = real ?: open().also { real = it }

    override fun act(action: String, value: String): String = get().act(action, value)

    /** Ko'prik to'xtadi: ovoz va jiringlash bo'shatiladi. */
    @Synchronized
    fun rest() {
        (real as? PhoneActions)?.rest()
    }
}
