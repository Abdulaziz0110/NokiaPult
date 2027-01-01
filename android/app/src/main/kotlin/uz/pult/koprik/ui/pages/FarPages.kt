package uz.pult.koprik.ui.pages

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.pult.engine.Taxi
import uz.pult.koprik.R
import uz.pult.koprik.phone.TermuxStarter
import uz.pult.koprik.ui.Check
import uz.pult.koprik.ui.Grants
import uz.pult.koprik.ui.LocalAsks
import uz.pult.koprik.ui.MainViewModel
import uz.pult.koprik.ui.look.BigKey
import uz.pult.koprik.ui.look.Field
import uz.pult.koprik.ui.look.Heading
import uz.pult.koprik.ui.look.KeyKind
import uz.pult.koprik.ui.look.Lcd
import uz.pult.koprik.ui.look.LcdRow
import uz.pult.koprik.ui.look.Line
import uz.pult.koprik.ui.look.LocalLook
import uz.pult.koprik.ui.look.Note
import uz.pult.koprik.ui.look.Notice
import uz.pult.koprik.ui.look.Page
import uz.pult.koprik.ui.look.Plate
import uz.pult.koprik.ui.look.SignKey
import uz.pult.koprik.ui.look.Toggle
import uz.pult.koprik.ui.look.Tone
import uz.pult.koprik.ui.look.WordKey
import uz.pult.koprik.ui.look.Words
import uz.pult.koprik.ui.open

/** SMS orqali boshqarish: internetsiz, istalgan masofadan. */
@Composable
fun SmsPage(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val asks = LocalAsks.current
    val focus = LocalFocusManager.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    var number by rememberSaveable { mutableStateOf("") }
    val phones = settings.allowedPhones.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    val good = number.count { it.isDigit() } >= 9
    val add = {
        if (good) {
            vm.store.setPhones((phones + number.trim()).distinct().joinToString(", "))
            number = ""
            focus.clearFocus()
        }
    }
    Page(stringResource(R.string.sms), "7", onBack) {
        Toggle(stringResource(R.string.sms_switch), settings.smsEnabled, { on ->
            if (!on) vm.store.setSms(false) else if (Grants.sms.all { Grants.has(context, it) }) vm.store.setSms(true) else asks.sms()
        }, icon = R.drawable.ic_mail)
        Note(stringResource(R.string.sms_cost))
        Heading(stringResource(R.string.sms_numbers))
        for (p in phones) Line(p, icon = R.drawable.ic_phone) {
            SignKey(R.drawable.ic_trash, stringResource(R.string.remove_named, p), {
                val before = settings.allowedPhones
                vm.store.setPhones((phones - p).joinToString(", "))
                vm.say(context.getString(R.string.removed, p)) { vm.store.setPhones(before) }
            }, size = 44.dp)
        }
        if (phones.isEmpty()) Notice(stringResource(R.string.sms_anyone), if (settings.smsEnabled) Tone.BAD else Tone.PLAIN)
        Field(
            number, { number = it.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(20) }, stringResource(R.string.sms_number), Modifier.fillMaxWidth(),
            options = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { add() }),
        ) { SignKey(R.drawable.ic_plus, stringResource(R.string.add), add, size = 44.dp, kind = KeyKind.MAIN, enabled = good) }
        if (settings.lastCounter > 0) {
            Lcd(Modifier.fillMaxWidth()) { LcdRow(stringResource(R.string.sms_last), "#${settings.lastCounter}") }
            Note(stringResource(R.string.sms_reset_note))
            WordKey(stringResource(R.string.sms_reset), {
                val before = settings.lastCounter
                vm.store.resetCounter()
                vm.say(context.getString(R.string.sms_was_reset)) { vm.store.advanceCounter(before) }
            }, Modifier.fillMaxWidth(), icon = R.drawable.ic_refresh)
        }
    }
}

private const val AI_SITE = "https://aistudio.google.com/apikey"

/** AI yordamchi: kalit va tekshiruv. */
@Composable
fun AiPage(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val check by vm.aiState.collectAsStateWithLifecycle()
    var key by rememberSaveable { mutableStateOf(settings.aiKey) }
    var seen by rememberSaveable { mutableStateOf(false) }
    val save = {
        focus.clearFocus()
        vm.saveAiKey(key)
        if (key.isNotBlank()) vm.checkAi(context)
    }
    Page(stringResource(R.string.ai), "8", onBack) {
        Notice(stringResource(if (settings.aiKey.isBlank()) R.string.ai_off else R.string.ai_on), if (settings.aiKey.isBlank()) Tone.PLAIN else Tone.GOOD)
        Plate {
            Text(stringResource(R.string.ai_key_title), color = LocalLook.current.ink, style = Words.name)
            Note(stringResource(R.string.ai_key_how))
            WordKey(stringResource(R.string.ai_get_key), { open(context, Intent(Intent.ACTION_VIEW, Uri.parse(AI_SITE))) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_external)
            Field(
                key, { key = it.trim().take(200) }, stringResource(R.string.ai_key), Modifier.fillMaxWidth(),
                options = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { save() }),
                transformation = if (seen) VisualTransformation.None else PasswordVisualTransformation(),
            ) {
                if (key.isEmpty()) SignKey(R.drawable.ic_copy, stringResource(R.string.paste), { key = clipboard(context).trim().take(200) }, size = 44.dp)
                else SignKey(if (seen) R.drawable.ic_eye_off else R.drawable.ic_eye, stringResource(if (seen) R.string.hide else R.string.show), { seen = !seen }, size = 44.dp)
            }
            BigKey(stringResource(if (check is Check.Busy) R.string.checking else R.string.save_and_check), save, Modifier.fillMaxWidth(), enabled = check !is Check.Busy && (key.isNotBlank() || settings.aiKey.isNotBlank()))
            when (val c = check) {
                is Check.Good -> Note(stringResource(R.string.ai_answered, c.text), color = LocalLook.current.good)
                is Check.Bad -> Note(c.text, color = LocalLook.current.bad)
                else -> Unit
            }
        }
        Note(stringResource(R.string.ai_privacy))
    }
}

private fun clipboard(context: Context): String =
    context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()

/** Taksi manzillari: Nokia dan nomini tanlansa, Yandex Go shu joyga ochiladi. */
@Composable
fun TaxiPage(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val found by vm.placeState.collectAsStateWithLifecycle()
    val places = remember(settings.taxiPlaces) { Taxi.parsePlaces(settings.taxiPlaces) }
    var name by rememberSaveable { mutableStateOf("") }
    var place by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(found) {
        (found as? Check.Good)?.let {
            place = it.text
            vm.placeSeen()
        }
    }
    val spot = Taxi.coordinates(place)
    val clean = name.trim().lowercase().filter { it != '=' && it != ':' && it != ';' && it != ',' }
    fun write(list: List<uz.pult.engine.TaxiPlace>) = vm.store.setTaxiPlaces(list.joinToString("\n") { "${it.name}=${it.lat},${it.lon}" })
    Page(stringResource(R.string.taxi), "9", onBack) {
        if (places.isEmpty()) Notice(stringResource(R.string.taxi_empty))
        for (p in places) Line(p.name, icon = R.drawable.ic_pin, note = "${p.lat}, ${p.lon}") {
            SignKey(R.drawable.ic_trash, stringResource(R.string.remove_named, p.name), {
                val before = settings.taxiPlaces
                write(places - p)
                vm.say(context.getString(R.string.removed, p.name)) { vm.store.setTaxiPlaces(before) }
            }, size = 44.dp)
        }
        Plate {
            Text(stringResource(R.string.taxi_add), color = LocalLook.current.ink, style = Words.name)
            Field(name, { name = it.take(20) }, stringResource(R.string.taxi_name), Modifier.fillMaxWidth(), options = KeyboardOptions(imeAction = ImeAction.Next))
            Field(place, { place = it.take(400) }, stringResource(R.string.taxi_spot), Modifier.fillMaxWidth(), wrong = place.isNotBlank() && spot == null) {
                if (place.isEmpty()) SignKey(R.drawable.ic_copy, stringResource(R.string.paste), { place = clipboard(context).take(400) }, size = 44.dp)
                else SignKey(R.drawable.ic_close, stringResource(R.string.clear), { place = "" }, size = 44.dp)
            }
            WordKey(
                stringResource(if (found is Check.Busy) R.string.searching else R.string.taxi_here), vm::findPlace, Modifier.fillMaxWidth(),
                icon = R.drawable.ic_pin, enabled = found !is Check.Busy,
            )
            (found as? Check.Bad)?.let { Note(it.text, color = LocalLook.current.bad) }
            BigKey(stringResource(R.string.add), {
                focus.clearFocus()
                spot?.split(',')?.let { (lat, lon) -> write(places.filter { it.name != clean } + uz.pult.engine.TaxiPlace(clean, lat, lon)) }
                name = ""
                place = ""
            }, Modifier.fillMaxWidth(), enabled = clean.isNotEmpty() && spot != null)
        }
        Note(stringResource(R.string.taxi_note))
    }
}

/** Qo'shimcha server: kompyuter yoki Termux. */
@Composable
fun ComputerPage(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val check by vm.extraState.collectAsStateWithLifecycle()
    val termux = remember { context.packageManager.getLaunchIntentForPackage(TermuxStarter.PACKAGE) }
    var url by rememberSaveable { mutableStateOf(settings.extraUrl.removePrefix("http://")) }
    var pin by rememberSaveable { mutableStateOf(settings.extraPin) }
    val local = settings.extraUrl.contains("127.0.0.1")
    Page(stringResource(R.string.computer), if (uz.pult.koprik.BuildConfig.FULL) "#" else "9", onBack) {
        Note(stringResource(R.string.extra_note))
        if (settings.extraUrl.isNotBlank()) Line(
            settings.extraUrl.removePrefix("http://"), icon = if (local) R.drawable.ic_terminal else R.drawable.ic_computer,
            note = stringResource(if (local) R.string.extra_termux else R.string.extra_added),
        ) {
            SignKey(R.drawable.ic_trash, stringResource(R.string.remove_named, settings.extraUrl), {
                val (u, p) = settings.extraUrl to settings.extraPin
                vm.saveExtra(context, "", "")
                url = ""
                pin = ""
                vm.say(context.getString(R.string.removed, u.removePrefix("http://"))) { vm.store.setExtra(u, p) }
            }, size = 44.dp)
        }
        Plate {
            Field(
                url, { url = it.trim().take(100) }, stringResource(R.string.extra_url), Modifier.fillMaxWidth(),
                options = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            )
            Field(
                pin, { pin = it.take(32) }, stringResource(R.string.extra_pin), Modifier.fillMaxWidth(), transformation = PasswordVisualTransformation(),
                options = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            )
            BigKey(stringResource(if (check is Check.Busy) R.string.checking else R.string.save_and_check), {
                focus.clearFocus()
                vm.saveExtra(context, url, pin)
            }, Modifier.fillMaxWidth(), enabled = url.isNotBlank() && check !is Check.Busy)
            when (val c = check) {
                is Check.Good -> Note(c.text, color = LocalLook.current.good)
                is Check.Bad -> Note(c.text, color = LocalLook.current.bad)
                else -> Unit
            }
        }
        if (termux != null) {
            Heading("Termux")
            Note(stringResource(R.string.termux_note))
            Toggle(stringResource(R.string.termux_auto), settings.autoTermux, { vm.store.setAutoTermux(it) }, icon = R.drawable.ic_terminal)
            WordKey(stringResource(R.string.termux_open), { open(context, termux) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_external)
        }
    }
}
