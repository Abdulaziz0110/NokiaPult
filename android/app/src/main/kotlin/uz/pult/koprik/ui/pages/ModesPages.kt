package uz.pult.koprik.ui.pages

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.pult.koprik.R
import uz.pult.koprik.data.Mode
import uz.pult.koprik.ui.MainViewModel
import uz.pult.koprik.ui.Routes
import uz.pult.koprik.ui.look.BigKey
import uz.pult.koprik.ui.look.Chevron
import uz.pult.koprik.ui.look.Choices
import uz.pult.koprik.ui.look.Field
import uz.pult.koprik.ui.look.Heading
import uz.pult.koprik.ui.look.KeyKind
import uz.pult.koprik.ui.look.Line
import uz.pult.koprik.ui.look.Note
import uz.pult.koprik.ui.look.Page
import uz.pult.koprik.ui.look.Sheet
import uz.pult.koprik.ui.look.SignKey
import uz.pult.koprik.ui.look.WordKey
import uz.pult.server.Command
import uz.pult.server.Step

/** Rejimga qo'shib bo'ladigan buyruqlar: boshqa rejim va taksi buyurtmasidan tashqari hammasi. */
private fun steppable(all: List<Command>) = all.filter { !it.inner && it.steps.isEmpty() && it.phone != "taxi_confirm" }

private fun describe(all: Map<String, Command>, s: Step): String = (all[s.id]?.title ?: s.id) + if (s.arg.isEmpty()) "" else ": " + s.arg

/** Rejimlar: bir bosishda bir nechta ish. */
@Composable
fun ModesPage(vm: MainViewModel, onBack: () -> Unit, go: (String) -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val modes = vm.book.modes(settings)
    val all = remember(settings.modes) { vm.book.all(settings).associateBy { it.id } }
    Page(stringResource(R.string.modes), "6", onBack) {
        BigKey(stringResource(R.string.new_mode), { go(Routes.mode(NEW)) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_plus)
        for (m in modes) Line(m.title, icon = R.drawable.ic_zap, note = m.steps.joinToString(", ") { describe(all, it) }, onClick = { go(Routes.mode(m.id)) }) { Chevron() }
        Note(stringResource(R.string.modes_note))
    }
}

private const val NEW = "yangi"
private const val MAX_STEPS = 10
private val StepsSaver = listSaver<List<Step>, String>({ list -> list.flatMap { listOf(it.id, it.arg) } }, { flat -> flat.chunked(2).map { Step(it[0], it[1]) } })

/** Bitta rejimni yasash yoki o'zgartirish. */
@Composable
fun ModePage(vm: MainViewModel, id: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val modes = vm.book.modes(settings)
    val old = modes.firstOrNull { it.id == id }
    val all = remember { vm.book.all(settings) }
    val byId = remember { all.associateBy { it.id } }
    var title by rememberSaveable { mutableStateOf(old?.title.orEmpty()) }
    var steps by rememberSaveable(stateSaver = StepsSaver) { mutableStateOf(old?.steps.orEmpty()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val saved = stringResource(R.string.saved)
    val save = {
        val mode = Mode(old?.id ?: generateSequence(1) { it + 1 }.map { "rejim_$it" }.first { n -> modes.none { it.id == n } }, title.trim(), steps)
        vm.setModes(if (old == null) modes + mode else modes.map { if (it.id == id) mode else it })
        vm.say(saved)
        onBack()
    }
    Page(stringResource(if (old == null) R.string.new_mode else R.string.mode), "6", onBack) {
        Field(title, { title = it.take(40) }, stringResource(R.string.mode_name), Modifier.fillMaxWidth())
        Heading(stringResource(R.string.mode_steps))
        steps.forEachIndexed { i, s ->
            Line("${i + 1}. " + describe(byId, s), icon = byId[s.id]?.let(::iconOf) ?: R.drawable.ic_warning) {
                if (i > 0) SignKey(R.drawable.ic_up, stringResource(R.string.move_up), { steps = steps.toMutableList().apply { add(i - 1, removeAt(i)) } }, size = 44.dp)
                SignKey(R.drawable.ic_trash, stringResource(R.string.remove), { steps = steps.filterIndexed { k, _ -> k != i } }, size = 44.dp)
            }
        }
        if (steps.size < MAX_STEPS) WordKey(stringResource(R.string.add_step), { picking = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_plus, minHeight = 54.dp)
        BigKey(stringResource(R.string.save), save, Modifier.fillMaxWidth(), enabled = title.isNotBlank() && steps.isNotEmpty())
        if (old != null) WordKey(stringResource(R.string.remove_mode), {
            vm.setModes(modes.filter { it.id != id })
            vm.say(context.getString(R.string.removed, old.title)) { vm.setModes(modes) }
            onBack()
        }, Modifier.fillMaxWidth(), KeyKind.END, R.drawable.ic_trash, minHeight = 50.dp)
    }
    StepSheet(vm, picking, steppable(all), { picking = false }) { steps = steps + it }
}

/** Qadam tanlash: buyruq, kerak bo'lsa matni. */
@Composable
private fun StepSheet(vm: MainViewModel, open: Boolean, commands: List<Command>, onClose: () -> Unit, onPick: (Step) -> Unit) {
    var query by rememberSaveable(open) { mutableStateOf("") }
    var chosen by rememberSaveable(open) { mutableStateOf<String?>(null) }
    var arg by rememberSaveable(open) { mutableStateOf("") }
    val c = commands.firstOrNull { it.id == chosen }
    var variants by remember(chosen) { mutableStateOf(c?.variants.orEmpty()) }
    LaunchedEffect(chosen) { if (c?.variantsFrom != null) vm.variants(c) { variants = it } }
    Sheet(open, onClose, c?.title ?: stringResource(R.string.add_step)) {
        if (c == null) {
            Field(query, { query = it }, stringResource(R.string.search_command), Modifier.fillMaxWidth())
            val q = query.lowercase().filter { it != '\'' }
            for (x in commands.filter { q.isBlank() || q in (it.title + " " + it.group).lowercase().filter { ch -> ch != '\'' } }.take(if (q.isBlank()) 60 else 20)) {
                Line(x.title, icon = iconOf(x), onClick = {
                    if (x.arg) chosen = x.id else {
                        onPick(Step(x.id, ""))
                        onClose()
                    }
                }) { Chevron() }
            }
        } else {
            Field(arg, { arg = it.take(100) }, stringResource(R.string.write_text), Modifier.fillMaxWidth())
            if (variants.isNotEmpty()) Choices(variants.take(8), arg, { arg = it })
            BigKey(stringResource(R.string.add), {
                onPick(Step(c.id, arg.trim()))
                onClose()
            }, Modifier.fillMaxWidth(), enabled = arg.isNotBlank())
        }
    }
}
