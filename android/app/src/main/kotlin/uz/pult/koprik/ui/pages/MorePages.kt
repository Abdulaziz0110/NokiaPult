package uz.pult.koprik.ui.pages

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import uz.pult.koprik.BuildConfig
import uz.pult.koprik.R
import uz.pult.koprik.data.LogEntry
import uz.pult.koprik.ui.MainViewModel
import uz.pult.koprik.ui.Routes
import uz.pult.koprik.ui.look.BigKey
import uz.pult.koprik.ui.look.Chevron
import uz.pult.koprik.ui.look.Dots
import uz.pult.koprik.ui.look.Field
import uz.pult.koprik.ui.look.Heading
import uz.pult.koprik.ui.look.KeyKind
import uz.pult.koprik.ui.look.Lcd
import uz.pult.koprik.ui.look.LcdProgress
import uz.pult.koprik.ui.look.Line
import uz.pult.koprik.ui.look.LocalLook
import uz.pult.koprik.ui.look.Note
import uz.pult.koprik.ui.look.Notice
import uz.pult.koprik.ui.look.Page
import uz.pult.koprik.ui.look.Sheet
import uz.pult.koprik.ui.look.Sign
import uz.pult.koprik.ui.look.SignKey
import uz.pult.koprik.ui.look.Toggle
import uz.pult.koprik.ui.look.Tone
import uz.pult.koprik.ui.look.WordKey
import uz.pult.koprik.ui.look.Words
import uz.pult.koprik.ui.open
import uz.pult.koprik.update.UpdateState

/** Jurnal: Nokia nima so'ragani va nima bo'lgani. */
@Composable
fun LogPage(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val log by vm.log.collectAsStateWithLifecycle()
    Page(stringResource(R.string.log), "*", onBack, scroll = false) {
        if (log.isEmpty()) {
            Notice(stringResource(R.string.log_empty))
            return@Page
        }
        Lcd(Modifier.weight(1f).fillMaxWidth(), full = true) {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                items(log, key = { it.id }) { e -> LogRow(e) }
            }
        }
        WordKey(stringResource(R.string.clear_log), { vm.clearLog(context) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_trash, minHeight = 50.dp)
    }
}

@Composable
private fun LogRow(e: LogEntry) = Row(Modifier.fillMaxWidth()) {
    Text(moment(e.time), Modifier.padding(end = 9.dp), style = Words.lcdSmall)
    if (e.done || e.failed) Sign(if (e.failed) R.drawable.ic_close else R.drawable.ic_check, Modifier.padding(top = 2.dp, end = 5.dp), size = 18.dp)
    Text(e.words, Modifier.weight(1f), color = LocalContentColor.current, style = Words.lcdSmall)
}

/** Nokia brauzerining bosh sahifasidagi saytlar. */
@Composable
fun SitesPage(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val sites = settings.sites.ifEmpty { vm.book.readySites }
    var text by rememberSaveable { mutableStateOf("") }
    val site = text.trim().lowercase().removePrefix("https://").removePrefix("http://").trimEnd('/')
    val good = '.' in site && site.none { it.isWhitespace() } && site.length in 4..60
    val add = {
        if (good) {
            vm.store.setSites((sites + site).distinct())
            text = ""
        }
    }
    Page(stringResource(R.string.sites), if (BuildConfig.FULL) "0" else "7", onBack) {
        Note(stringResource(R.string.sites_note))
        Field(
            text, { text = it.take(80) }, stringResource(R.string.site_hint), Modifier.fillMaxWidth(),
            options = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { add() }),
        ) { SignKey(R.drawable.ic_plus, stringResource(R.string.add), add, size = 44.dp, kind = KeyKind.MAIN, enabled = good) }
        for (s in sites) Line(s, icon = R.drawable.ic_globe) {
            if (sites.size > 1) SignKey(R.drawable.ic_trash, stringResource(R.string.remove_named, s), {
                vm.store.setSites(sites - s)
                vm.say(context.getString(R.string.removed, s)) { vm.store.setSites(sites) }
            }, size = 44.dp)
        }
    }
}

@Composable
fun SettingsPage(vm: MainViewModel, onBack: () -> Unit, go: (String) -> Unit) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    var pin by rememberSaveable { mutableStateOf(false) }
    var news by rememberSaveable { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let { uri -> vm.saveBackup(context, uri) } }
    val read = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { uri -> vm.readBackup(context, uri) } }
    Page(stringResource(R.string.settings), "0", onBack) {
        UpdateBox(vm)
        Line(stringResource(R.string.pin), icon = R.drawable.ic_key, note = stringResource(R.string.pin_row_note), onClick = { pin = true }) {
            Text(settings.pin, color = LocalLook.current.ink, style = Words.lcd)
            Chevron()
        }
        Toggle(stringResource(R.string.auto_start), settings.autoStart, { vm.store.setAutoStart(it) }, icon = R.drawable.ic_power)
        Toggle(stringResource(R.string.say_reminders), settings.sayReminders, { vm.store.setSayReminders(it) }, icon = R.drawable.ic_mic)
        Line(stringResource(R.string.sites), icon = R.drawable.ic_globe, note = settings.sites.ifEmpty { vm.book.readySites }.joinToString(", "), onClick = { go(Routes.SITES) }) { Chevron() }
        Heading(stringResource(R.string.app_name))
        Line(stringResource(R.string.news), icon = R.drawable.ic_gift, note = stringResource(R.string.version, BuildConfig.VERSION_NAME), onClick = { news = true }) { Chevron() }
        Line(stringResource(R.string.update_check), icon = R.drawable.ic_refresh, onClick = { vm.updater.check(manual = true) })
        Line(stringResource(R.string.backup_save), icon = R.drawable.ic_upload, note = stringResource(R.string.backup_note), onClick = {
            save.launch("PultKoprik zaxira ${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.json")
        })
        Line(stringResource(R.string.backup_open), icon = R.drawable.ic_archive, onClick = { read.launch(arrayOf("*/*")) })
        Line(stringResource(R.string.copy_report), icon = R.drawable.ic_bug, note = stringResource(R.string.copy_report_note), onClick = { vm.copyReport(context) })
    }
    PinSheet(vm, pin) { pin = false }
    NewsSheet(news) { news = false }
}

/** Yangilanish holati: bor bo'lsa klavish, yuklanayotganda haqiqiy foiz. */
@Composable
private fun UpdateBox(vm: MainViewModel) {
    val context = LocalContext.current
    val state by vm.updater.state.collectAsStateWithLifecycle()
    var asked by rememberSaveable { mutableStateOf(false) }
    val install = {
        if (vm.updater.canInstall()) vm.updater.update() else {
            asked = true
            open(context, vm.updater.permissionSettings())
        }
        Unit
    }
    when (val s = state) {
        UpdateState.Idle -> Unit
        UpdateState.Checking -> Notice(stringResource(R.string.update_checking))
        UpdateState.UpToDate -> Notice(stringResource(R.string.update_none), Tone.GOOD)
        is UpdateState.Available, is UpdateState.Ready -> {
            val release = if (s is UpdateState.Ready) s.release else (s as UpdateState.Available).release
            Notice(stringResource(R.string.update_ready, release.name)) {
                for (n in release.notes) Note("- $n")
                if (asked && !vm.updater.canInstall()) Note(stringResource(R.string.update_allow), color = LocalLook.current.bad)
                BigKey(stringResource(R.string.update), install, Modifier.fillMaxWidth(), icon = R.drawable.ic_download)
            }
        }
        is UpdateState.Downloading -> LcdProgress(s.progress, stringResource(R.string.update_loading))
        is UpdateState.Installing -> Notice(stringResource(R.string.update_installing))
        is UpdateState.Failed -> Notice(
            stringResource(
                when (s.reason) {
                    UpdateState.Reason.NETWORK -> R.string.update_no_network
                    UpdateState.Reason.DAMAGED -> R.string.update_damaged
                    UpdateState.Reason.INSTALL -> R.string.update_not_installed
                }
            ), Tone.BAD
        ) { WordKey(stringResource(R.string.again), { vm.updater.check(manual = true) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_refresh) }
    }
}

/** Nima yangi: yangilanishdan keyin bir marta o'zi chiqadi. */
@Composable
fun NewsSheet(open: Boolean, onClose: () -> Unit) = Sheet(open, onClose, stringResource(R.string.news)) {
    Lcd(Modifier.fillMaxWidth(), padding = 14.dp) {
        stringArrayResource(R.array.news).forEachIndexed { i, text ->
            if (i > 0) Dots(Modifier.padding(vertical = 9.dp))
            Row {
                Sign(R.drawable.ic_check, Modifier.padding(top = 1.dp, end = 10.dp), size = 20.dp)
                Text(text, Modifier.weight(1f), style = Words.body)
            }
        }
    }
    BigKey(stringResource(R.string.clear_ok), onClose, Modifier.fillMaxWidth())
}
