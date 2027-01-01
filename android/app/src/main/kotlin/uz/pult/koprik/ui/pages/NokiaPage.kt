package uz.pult.koprik.ui.pages

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.pult.koprik.R
import uz.pult.koprik.bt.Trouble
import uz.pult.koprik.data.SettingsStore
import uz.pult.koprik.ui.LocalAsks
import uz.pult.koprik.ui.MainViewModel
import uz.pult.koprik.ui.Radio
import uz.pult.koprik.ui.look.BigKey
import uz.pult.koprik.ui.look.Chevron
import uz.pult.koprik.ui.look.Field
import uz.pult.koprik.ui.look.Fit
import uz.pult.koprik.ui.look.KeyKind
import uz.pult.koprik.ui.look.Lcd
import uz.pult.koprik.ui.look.Line
import uz.pult.koprik.ui.look.LocalLook
import uz.pult.koprik.ui.look.Note
import uz.pult.koprik.ui.look.Notice
import uz.pult.koprik.ui.look.Page
import uz.pult.koprik.ui.look.Plate
import uz.pult.koprik.ui.look.Shapes
import uz.pult.koprik.ui.look.Sheet
import uz.pult.koprik.ui.look.Sign
import uz.pult.koprik.ui.look.Tone
import uz.pult.koprik.ui.look.WordKey
import uz.pult.koprik.ui.look.Words
import uz.pult.koprik.ui.look.pixels
import uz.pult.koprik.ui.open
import uz.pult.koprik.ui.rememberReturns
import uz.pult.koprik.ui.share

/** Nokia ni ulash: tartib bilan, har qadam o'zi belgilanadi. */
@Composable
fun NokiaPage(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val asks = LocalAsks.current
    val bridge by vm.bridge.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val returns = rememberReturns()
    val now = rememberNow(bridge.visibleUntil > System.currentTimeMillis())
    val paired = remember(returns, bridge.on) { Radio.paired(context) }
    val name = remember(returns, bridge.on) { Radio.name(context) }
    var pinOpen by rememberSaveable { mutableStateOf(false) }
    var addressOpen by rememberSaveable { mutableStateOf(false) }
    val left = (bridge.visibleUntil - now) / 1000
    Page(stringResource(R.string.nokia_link), "2", onBack) {
        when {
            bridge.wrongPinAt > 0 -> Notice(stringResource(R.string.link_wrong_pin), Tone.BAD)
            bridge.nokia != null -> Notice(stringResource(R.string.link_now, bridge.nokia.orEmpty()), Tone.GOOD)
            settings.seenAt > 0 -> Notice(stringResource(R.string.link_last, settings.seenName, moment(settings.seenAt, now)), Tone.GOOD)
        }
        StepPlate(1, stringResource(R.string.step_bridge), bridge.ready, open = !bridge.ready) {
            when {
                bridge.trouble == Trouble.NO_PERMISSION -> WordKey(stringResource(R.string.give_permission), asks.bluetooth, Modifier.fillMaxWidth(), KeyKind.MAIN)
                bridge.trouble == Trouble.BLUETOOTH_OFF -> WordKey(stringResource(R.string.enable_bluetooth), asks.enableRadio, Modifier.fillMaxWidth(), KeyKind.MAIN)
                else -> WordKey(stringResource(R.string.turn_on), { if (!vm.turnOn(context)) asks.bluetooth() }, Modifier.fillMaxWidth(), KeyKind.CALL, R.drawable.ic_phone)
            }
        }
        StepPlate(2, stringResource(R.string.step_jar), false) {
            Note(stringResource(R.string.step_jar_note))
            val title = stringResource(R.string.step_jar_send)
            WordKey(title, { sendJar(vm, context, title) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_send)
        }
        StepPlate(3, stringResource(R.string.step_pair), paired.isNotEmpty()) {
            Note(if (paired.isEmpty()) stringResource(R.string.step_pair_note) else paired.joinToString(", "))
            if (paired.isEmpty()) WordKey(stringResource(R.string.open_bluetooth), { open(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_bluetooth)
        }
        StepPlate(4, stringResource(R.string.step_visible), left > 0) {
            Note(stringResource(R.string.step_visible_note, name))
            if (left > 0) Counter(left) else WordKey(stringResource(R.string.be_visible), asks.visible, Modifier.fillMaxWidth(), KeyKind.MAIN, R.drawable.ic_eye)
        }
        StepPlate(5, stringResource(R.string.step_nokia), settings.seenAt > 0 && bridge.wrongPinAt == 0L) {
            Note(stringResource(R.string.step_nokia_note))
            Lcd(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.pin), style = Words.lcdSmall)
                Fit(settings.pin.ifEmpty { "-" }, Words.lcdHuge, Modifier.fillMaxWidth())
            }
            WordKey(stringResource(R.string.change_pin), { pinOpen = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_key)
        }
        Line(stringResource(R.string.not_found_title), icon = R.drawable.ic_info, note = stringResource(R.string.not_found_note), onClick = { addressOpen = true }) { Chevron() }
    }
    PinSheet(vm, pinOpen) { pinOpen = false }
    AddressSheet(vm, addressOpen, settings.address) { addressOpen = false }
}

/** Qancha vaqt ko'rinib turishi. */
@Composable
private fun Counter(seconds: Long) = Lcd(Modifier.fillMaxWidth(), padding = 8.dp) {
    Fit("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}", Words.lcdTitle, Modifier.fillMaxWidth())
}

@Composable
private fun StepPlate(n: Int, title: String, done: Boolean, open: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val look = LocalLook.current
    Plate {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(Shapes.small).pixels(), contentAlignment = Alignment.Center) {
                if (done) Sign(R.drawable.ic_check, size = 26.dp, tint = look.onLcd) else Text("$n", color = look.onLcd, style = Words.lcdTitle)
            }
            Spacer(Modifier.size(12.dp))
            Text(title, Modifier.weight(1f), color = look.ink, style = Words.name)
        }
        if (open) Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

/** PIN ni o'zgartirish: o'zingizniki yoki tasodifiy. */
@Composable
fun PinSheet(vm: MainViewModel, open: Boolean, onClose: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    var pin by rememberSaveable(open) { mutableStateOf(settings.pin) }
    val saved = stringResource(R.string.pin_saved)
    val good = pin.trim().length in 4..32 && pin.none { it < ' ' || it == '|' }
    Sheet(open, onClose, stringResource(R.string.pin)) {
        Note(stringResource(R.string.pin_note))
        Field(
            pin, { pin = it }, stringResource(R.string.pin_hint), Modifier.fillMaxWidth(), style = Words.lcdTitle, wrong = !good,
            options = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
        )
        WordKey(stringResource(R.string.pin_random), { pin = SettingsStore.newPin() }, Modifier.fillMaxWidth(), icon = R.drawable.ic_refresh)
        BigKey(stringResource(R.string.save), {
            vm.setPin(pin)
            vm.say(saved)
            onClose()
        }, Modifier.fillMaxWidth(), enabled = good && pin.trim() != settings.pin)
    }
}

/** Nokia Redmi ni topa olmasa: Bluetooth manzilini qo'lda terish. */
@Composable
private fun AddressSheet(vm: MainViewModel, open: Boolean, saved: String, onClose: () -> Unit) {
    val context = LocalContext.current
    var text by rememberSaveable(open) { mutableStateOf(saved) }
    val clean = text.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }
    Sheet(open, onClose, stringResource(R.string.address_title)) {
        Text(stringResource(R.string.address_how), color = LocalLook.current.ink, style = Words.body)
        WordKey(stringResource(R.string.address_open), { open(context, Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_external)
        Field(
            text, { text = it.take(17); vm.store.setAddress(it.take(17)) }, stringResource(R.string.address_hint), Modifier.fillMaxWidth(), style = Words.lcdTitle, wrong = clean.length > 12,
            options = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
        )
        if (clean.length == 12) Lcd(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.address_type), style = Words.lcdSmall)
            Fit(clean.chunked(4).joinToString(" "), Words.lcdHuge, Modifier.fillMaxWidth())
        }
    }
}

/** Nokia ilovasini (.jar) Bluetooth yoki boshqa yo'l bilan yuborish. */
private fun sendJar(vm: MainViewModel, context: Context, title: String) {
    val uri = vm.jar(context) ?: return
    fun intent(type: String) = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        .apply { clipData = android.content.ClipData.newRawUri(MainViewModel.JAR, uri) }
    // Telefonning Bluetooth oynasi .jar turini tanimasligi mumkin: u qabul qiladigan birinchi tur olinadi
    for (type in listOf("application/java-archive", "application/zip", "application/octet-stream", "text/plain")) {
        val found = context.packageManager.queryIntentActivities(intent(type), 0).firstOrNull { it.activityInfo.packageName.contains("bluetooth") } ?: continue
        if (open(context, intent(type).setClassName(found.activityInfo.packageName, found.activityInfo.name))) return
    }
    share(context, intent("application/java-archive"), title)
}
