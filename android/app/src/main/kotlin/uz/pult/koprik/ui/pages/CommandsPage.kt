package uz.pult.koprik.ui.pages

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.pult.koprik.R
import uz.pult.koprik.data.CommandBook
import uz.pult.koprik.data.Need
import uz.pult.koprik.ui.Grant
import uz.pult.koprik.ui.Grants
import uz.pult.koprik.ui.MainViewModel
import uz.pult.koprik.ui.Routes
import uz.pult.koprik.ui.Trial
import uz.pult.koprik.ui.look.BigKey
import uz.pult.koprik.ui.look.Chevron
import uz.pult.koprik.ui.look.Choices
import uz.pult.koprik.ui.look.Field
import uz.pult.koprik.ui.look.KeyKind
import uz.pult.koprik.ui.look.LcdText
import uz.pult.koprik.ui.look.Line
import uz.pult.koprik.ui.look.LocalLook
import uz.pult.koprik.ui.look.LocalTight
import uz.pult.koprik.ui.look.Note
import uz.pult.koprik.ui.look.Notice
import uz.pult.koprik.ui.look.Page
import uz.pult.koprik.ui.look.Question
import uz.pult.koprik.ui.look.Shapes
import uz.pult.koprik.ui.look.Sheet
import uz.pult.koprik.ui.look.Sign
import uz.pult.koprik.ui.look.SignKey
import uz.pult.koprik.ui.look.Toggle
import uz.pult.koprik.ui.look.Tone
import uz.pult.koprik.ui.look.WordKey
import uz.pult.koprik.ui.look.Words
import uz.pult.server.Command
import uz.pult.server.resultOk
import uz.pult.server.resultText

/** Hamma buyruq: guruhlar yoki qidiruv natijasi. */
@Composable
fun CommandsPage(vm: MainViewModel, onBack: () -> Unit, go: (String) -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val all = remember(settings.modes) { vm.book.all(settings).filter { !it.inner } }
    val groups = remember(all) { all.groupBy { it.group }.toList() }
    var query by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current
    val found = remember(query, all) { if (query.isBlank()) emptyList() else all.filter { matches(it, query) } }
    Page(stringResource(R.string.commands), "1", onBack, scroll = false) {
        Field(
            query, { query = it }, stringResource(R.string.search_command), Modifier.fillMaxWidth(),
            options = KeyboardOptions(imeAction = ImeAction.Search), actions = KeyboardActions(onSearch = { focus.clearFocus() }),
        ) {
            if (query.isEmpty()) Sign(R.drawable.ic_search, Modifier.padding(end = 10.dp), tint = LocalLook.current.muted)
            else SignKey(R.drawable.ic_close, stringResource(R.string.clear), { query = "" }, size = 44.dp)
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (LocalTight.current) 5.dp else 8.dp)) {
            if (query.isBlank()) {
                items(groups, key = { it.first }) { (name, list) ->
                    Line(name, icon = groupIcon(name), onClick = { go(Routes.group(name)) }) {
                        val shown = list.count { it.id !in settings.hidden }
                        Text(if (shown == list.size) "$shown" else "$shown/${list.size}", color = LocalLook.current.muted, style = Words.lcd)
                        Chevron()
                    }
                }
            } else {
                items(found, key = { it.id }) { c -> CommandLine(c, c.id in settings.hidden) { open = c.id } }
            }
        }
        if (query.isNotBlank() && found.isEmpty()) Note(stringResource(R.string.nothing_found))
    }
    TrySheet(vm, all.firstOrNull { it.id == open }, go) { open = null }
}

private fun plain(s: String) = s.lowercase().filter { it !in "'`\u2018\u2019\u02bb" }
private fun matches(c: Command, q: String) = plain(q).trim().split(' ').all { it in plain(c.title + " " + c.group) }

@Composable
private fun CommandLine(c: Command, hidden: Boolean, onClick: () -> Unit) =
    Line(c.title, icon = iconOf(c), dim = hidden, onClick = onClick) { if (hidden) Sign(R.drawable.ic_eye_off, size = 22.dp, tint = LocalLook.current.muted) else Chevron() }

/** Bitta guruhdagi buyruqlar. */
@Composable
fun GroupPage(vm: MainViewModel, group: String, onBack: () -> Unit, go: (String) -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val list = remember(settings.modes, group) { vm.book.all(settings).filter { it.group == group } }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Page(group, "1", onBack, scroll = false) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { c -> CommandLine(c, c.id in settings.hidden) { open = c.id } }
        }
    }
    TrySheet(vm, list.firstOrNull { it.id == open }, go) { open = null }
}

/** Buyruqni shu yerdan bajarib ko'rish va Nokia ro'yxatidan yashirish. */
@Composable
fun TrySheet(vm: MainViewModel, command: Command?, go: (String) -> Unit, onClose: () -> Unit) {
    var last by remember { mutableStateOf<Command?>(null) }
    if (command != null) last = command
    val c = last ?: return
    val close = {
        vm.trialSeen()
        onClose()
    }
    Sheet(command != null, close, c.title) { TryBody(vm, c, go) }
}

@Composable
private fun TryBody(vm: MainViewModel, c: Command, go: (String) -> Unit) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val trial by vm.trial.collectAsStateWithLifecycle()
    var arg by rememberSaveable(c.id) { mutableStateOf("") }
    var variants by remember(c.id) { mutableStateOf(c.variants) }
    var ask by remember(c.id) { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    LaunchedEffect(c.id) { if (c.variantsFrom != null) vm.variants(c) { variants = it } }
    DisposableEffect(c.id) { onDispose { vm.trialSeen() } }
    val run = {
        focus.clearFocus()
        if (c.phone == "taxi_confirm") ask = true else vm.try_(c, arg)
    }
    val busy = trial is Trial.Busy
    val need = CommandBook.need(c)
    if (c.arg) {
        Field(
            arg, { arg = it.take(300) }, stringResource(R.string.write_text), Modifier.fillMaxWidth(),
            options = KeyboardOptions(imeAction = ImeAction.Go), actions = KeyboardActions(onGo = { run() }),
        )
        if (variants.isNotEmpty()) Choices(variants.take(8), arg, { arg = it })
    }
    missing(context, need, settings.aiKey.isBlank())?.let { (text, page) ->
        Notice(stringResource(text), Tone.BAD) { WordKey(stringResource(R.string.open_it), { go(page) }, Modifier.fillMaxWidth()) }
    }
    BigKey(stringResource(if (busy) R.string.running else R.string.run), run, Modifier.fillMaxWidth(), icon = R.drawable.ic_play, enabled = !busy && (!c.arg || arg.isNotBlank() || c.ai != null && !c.arg))
    (trial as? Trial.Done)?.takeIf { it.id == c.id }?.let { Result(vm, it.body) }
    Toggle(stringResource(R.string.show_on_nokia), c.id !in settings.hidden, { vm.store.setShown(c.id, it) })
    Question(ask, stringResource(R.string.taxi_order), stringResource(R.string.taxi_order_note), stringResource(R.string.taxi_order_yes), { ask = false; vm.try_(c, "") }) { ask = false }
}

/** Buyruq ishlashi uchun yetishmayotgan narsa: matni va uni yoqadigan sahifa. */
private fun missing(context: android.content.Context, need: Need, noKey: Boolean): Pair<Int, String>? = when (need) {
    Need.SCREEN, Need.TAXI -> if (Grants.state(context, Grant.SCREEN) == false) R.string.need_screen to Routes.GRANTS else null
    Need.MESSAGES -> if (Grants.state(context, Grant.MESSAGES) == false) R.string.need_messages to Routes.GRANTS else null
    Need.CAMERA, Need.PLACE -> if (Grants.state(context, Grant.PROBE) == false || Grants.state(context, Grant.SCREEN) == false) R.string.need_probe to Routes.GRANTS else null
    Need.AI -> if (noKey) R.string.need_key to Routes.AI else null
    Need.NOTHING -> null
}

@Composable
private fun Result(vm: MainViewModel, body: String) {
    val context = LocalContext.current
    val ok = resultOk(body)
    val text = resultText(body)
    val picture = remember(body) { picture(text) }
    val copied = stringResource(R.string.copied)
    if (picture != null) {
        Image(picture.asImageBitmap(), stringResource(R.string.picture), Modifier.fillMaxWidth().clip(Shapes.lcd), contentScale = ContentScale.FillWidth)
        return
    }
    LcdText(stringResource(if (ok) R.string.done else R.string.failed), text.ifEmpty { "" })
    if (text.isNotEmpty()) Row { WordKey(stringResource(R.string.copy), { vm.copy(context, text); vm.say(copied) }, icon = R.drawable.ic_copy) }
}

/** "IMG <base64>" javobidagi rasm. */
private fun picture(text: String): android.graphics.Bitmap? {
    val at = text.take(60).indexOf("IMG ")
    if (at < 0) return null
    return try {
        Base64.decode(text.substring(at + 4).trim(), Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    } catch (e: IllegalArgumentException) {
        null
    }
}
