package uz.pult.koprik.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Calendar
import uz.pult.koprik.R
import uz.pult.koprik.ui.MainViewModel
import uz.pult.koprik.ui.look.BigKey
import uz.pult.koprik.ui.look.Cells
import uz.pult.koprik.ui.look.Field
import uz.pult.koprik.ui.look.KeyKind
import uz.pult.koprik.ui.look.Lcd
import uz.pult.koprik.ui.look.Line
import uz.pult.koprik.ui.look.LocalLook
import uz.pult.koprik.ui.look.Note
import uz.pult.koprik.ui.look.Notice
import uz.pult.koprik.ui.look.Page
import uz.pult.koprik.ui.look.Plate
import uz.pult.koprik.ui.look.Sheet
import uz.pult.koprik.ui.look.SignKey
import uz.pult.koprik.ui.look.Toggle
import uz.pult.koprik.ui.look.WordKey
import uz.pult.koprik.ui.look.Words

/** Yozuvlar: Nokia da ham shu ro'yxat, shu raqamlar bilan. */
@Composable
fun NotesPage(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val notes by vm.notes.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    var edited by rememberSaveable { mutableIntStateOf(-1) }
    val add = {
        if (text.isNotBlank() && vm.addNote(text)) text = ""
    }
    Page(stringResource(R.string.notes), "4", onBack, scroll = false) {
        Field(
            text, { text = it.take(300) }, stringResource(R.string.new_note), Modifier.fillMaxWidth(),
            options = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { add() }),
        ) { SignKey(R.drawable.ic_plus, stringResource(R.string.add), add, size = 44.dp, kind = KeyKind.MAIN, enabled = text.isNotBlank()) }
        if (notes.isEmpty()) Notice(stringResource(R.string.notes_empty))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(notes) { i, note ->
                Line(note, lines = 6, onClick = { edited = i }, note = null) {
                    Text("${i + 1}", color = LocalLook.current.muted, style = Words.lcd)
                    SignKey(R.drawable.ic_trash, stringResource(R.string.remove_named, note.take(30)), { vm.removeNote(context, i) }, size = 44.dp)
                }
            }
        }
    }
    val old = notes.getOrNull(edited)
    var fresh by rememberSaveable(edited) { mutableStateOf(old.orEmpty()) }
    Sheet(old != null, { edited = -1 }, stringResource(R.string.edit_note)) {
        Field(fresh, { fresh = it.take(300) }, stringResource(R.string.new_note), Modifier.fillMaxWidth(), single = false)
        BigKey(stringResource(R.string.save), { vm.editNote(edited, fresh); edited = -1 }, Modifier.fillMaxWidth(), enabled = fresh.isNotBlank())
    }
}

private enum class At { MINUTES_10, MINUTES_30, HOUR, CLOCK }

/** Eslatmalar: vaqti kelganda telefon aytadi, Nokia kuzatuvi yoqilgan bo'lsa u ham tebranadi. */
@Composable
fun RemindersPage(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val list by vm.reminders.collectAsStateWithLifecycle()
    val now = rememberSaveable { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    var text by rememberSaveable { mutableStateOf("") }
    var at by rememberSaveable { mutableStateOf(At.MINUTES_10) }
    var hour by rememberSaveable { mutableIntStateOf((now + 1) % 24) }
    var minute by rememberSaveable { mutableIntStateOf(0) }
    var daily by rememberSaveable { mutableStateOf(false) }
    val nameless = stringResource(R.string.time_is_up)
    val add = {
        focus.clearFocus()
        val what = text.trim().ifEmpty { nameless }
        val line = when (at) {
            At.MINUTES_10 -> "10 $what"
            At.MINUTES_30 -> "30 $what"
            At.HOUR -> "60 $what"
            At.CLOCK -> (if (daily) "har kuni " else "") + "$hour:${minute.toString().padStart(2, '0')} $what"
        }
        if (vm.addReminder(line)) text = ""
    }
    Page(stringResource(R.string.reminders), "5", onBack) {
        Plate {
            Field(text, { text = it.take(200) }, stringResource(R.string.remind_what), Modifier.fillMaxWidth(), options = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done))
            Cells(2) {
                for ((value, name) in listOf(At.MINUTES_10 to R.string.in_10, At.MINUTES_30 to R.string.in_30, At.HOUR to R.string.in_hour, At.CLOCK to R.string.at_clock)) {
                    WordKey(stringResource(name), { at = value }, kind = if (at == value) KeyKind.MAIN else KeyKind.PLAIN)
                }
            }
            if (at == At.CLOCK) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    Dial(hour, 24, 1, stringResource(R.string.hour)) { hour = it }
                    Text(":", color = LocalLook.current.ink, style = Words.lcdHuge)
                    Dial(minute, 60, 5, stringResource(R.string.minute)) { minute = it }
                }
                Toggle(stringResource(R.string.every_day), daily, { daily = it })
            }
            BigKey(stringResource(R.string.remind), add, Modifier.fillMaxWidth(), icon = R.drawable.ic_alarm)
        }
        if (list.isEmpty()) Note(stringResource(R.string.reminders_empty))
        for (r in list) Line(r.text, icon = R.drawable.ic_clock, note = vm.timeOf(r)) {
            SignKey(R.drawable.ic_trash, stringResource(R.string.remove_named, r.text.take(30)), { vm.removeReminder(context, r) }, size = 44.dp)
        }
    }
}

/** Soat yoki daqiqa: ustida va ostida o'q klavishlar. */
@Composable
private fun Dial(value: Int, size: Int, step: Int, name: String, onChange: (Int) -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    SignKey(R.drawable.ic_up, stringResource(R.string.more_of, name), { onChange((value + step) % size) }, size = 50.dp)
    Lcd(Modifier.width(100.dp), padding = 6.dp) { Text(value.toString().padStart(2, '0'), Modifier.fillMaxWidth(), style = Words.lcdHuge, textAlign = TextAlign.Center) }
    SignKey(R.drawable.ic_down, stringResource(R.string.less_of, name), { onChange((value - step + size) % size) }, size = 50.dp)
}
