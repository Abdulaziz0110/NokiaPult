package uz.pult.koprik.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import uz.pult.koprik.BuildConfig
import uz.pult.koprik.R
import uz.pult.koprik.bt.BridgeState
import uz.pult.koprik.bt.Trouble
import uz.pult.koprik.data.AppSettings
import uz.pult.koprik.data.LogEntry
import uz.pult.koprik.ui.Grants
import uz.pult.koprik.ui.LocalAsks
import uz.pult.koprik.ui.MainViewModel
import uz.pult.koprik.ui.Radio
import uz.pult.koprik.ui.Routes
import uz.pult.koprik.ui.batteryPercent
import uz.pult.koprik.ui.look.Bars
import uz.pult.koprik.ui.look.BigKey
import uz.pult.koprik.ui.look.Cells
import uz.pult.koprik.ui.look.ClockOver
import uz.pult.koprik.ui.look.Dots
import uz.pult.koprik.ui.look.Fit
import uz.pult.koprik.ui.look.KeyKind
import uz.pult.koprik.ui.look.Lcd
import uz.pult.koprik.ui.look.LcdRow
import uz.pult.koprik.ui.look.LcdRows
import uz.pult.koprik.ui.look.PadKey
import uz.pult.koprik.ui.look.Sign
import uz.pult.koprik.ui.look.Words
import uz.pult.koprik.ui.rememberReturns

fun clock(time: Long): String = SimpleDateFormat("HH:mm", Locale.US).format(Date(time))

/** Bugun bo'lsa faqat soati, aks holda kuni ham. */
fun moment(time: Long, now: Long = System.currentTimeMillis()): String {
    val day = SimpleDateFormat("yyyyMMdd", Locale.US)
    return if (day.format(Date(time)) == day.format(Date(now))) clock(time) else SimpleDateFormat("dd.MM HH:mm", Locale.US).format(Date(time))
}

/** Hozirgi vaqt: [fast] bo'lsa har soniyada, aks holda har 10 soniyada yangilanadi. */
@Composable
fun rememberNow(fast: Boolean): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(fast) {
        while (true) {
            now = System.currentTimeMillis()
            delay(if (fast) 500 else 10_000)
        }
    }
    return now
}

/** LCD dagi hozirgi holat: katta so'z, izoh va asosiy klavish. */
private class Face(val big: String, val small: String, val icon: Int)

@Composable
private fun faceOf(b: BridgeState, s: AppSettings, now: Long): Face {
    val left = (b.visibleUntil - now) / 1000
    return when {
        b.trouble == Trouble.NO_PERMISSION || b.on.not() && s.wanted && !Grants.bluetooth.all { Grants.has(LocalContext.current, it) } ->
            Face(stringResource(R.string.lcd_permission), stringResource(R.string.lcd_permission_note), R.drawable.ic_shield)
        !b.on -> Face(stringResource(R.string.lcd_off), stringResource(R.string.lcd_off_note), R.drawable.ic_power)
        b.trouble == Trouble.NO_BLUETOOTH -> Face(stringResource(R.string.lcd_no_bluetooth), stringResource(R.string.lcd_no_bluetooth_note), R.drawable.ic_warning)
        b.trouble == Trouble.BLUETOOTH_OFF -> Face(stringResource(R.string.lcd_bluetooth_off), stringResource(R.string.lcd_bluetooth_off_note), R.drawable.ic_bluetooth)
        b.trouble == Trouble.FAILED -> Face(stringResource(R.string.lcd_failed), stringResource(R.string.lcd_failed_note), R.drawable.ic_refresh)
        b.wrongPinAt > 0 -> Face(stringResource(R.string.lcd_wrong_pin), stringResource(R.string.lcd_wrong_pin_note), R.drawable.ic_key)
        b.nokia != null -> Face(stringResource(R.string.lcd_connected), b.nokia, R.drawable.ic_link)
        left > 0 -> Face(
            stringResource(R.string.lcd_visible, "${left / 60}:${(left % 60).toString().padStart(2, '0')}"), stringResource(R.string.lcd_visible_note), R.drawable.ic_eye
        )
        s.seenAt == 0L -> Face(stringResource(R.string.lcd_ready), stringResource(R.string.lcd_never), R.drawable.ic_nokia)
        else -> Face(stringResource(R.string.lcd_ready), stringResource(R.string.lcd_last, moment(s.seenAt, now)), R.drawable.ic_nokia)
    }
}

@Composable
fun HomePage(vm: MainViewModel, go: (String) -> Unit) {
    val bridge by vm.bridge.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val log by vm.log.collectAsStateWithLifecycle()
    val returns = rememberReturns()
    val context = LocalContext.current
    val missing = remember(returns, bridge.on) { Grants.missing(context) }
    val now = rememberNow(bridge.visibleUntil > System.currentTimeMillis())
    ClockOver(lcd = false)
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
        val wide = maxWidth > maxHeight && maxWidth > 560.dp
        val tall = maxHeight >= 600.dp
        if (wide) {
            Row(Modifier.fillMaxSize().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Screen(bridge, settings, log, now, Modifier.weight(1f).fillMaxWidth(), events = 2)
                    Calls(vm, bridge, settings, go)
                }
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) { Pad(go, missing) }
            }
        } else {
            Column(
                Modifier.align(Alignment.TopCenter).widthIn(max = 560.dp).fillMaxSize()
                    .then(if (tall) Modifier else Modifier.verticalScroll(rememberScrollState()))
                    .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Screen(
                    bridge, settings, log, now, (if (tall) Modifier.weight(1f) else Modifier.heightIn(min = 210.dp, max = 250.dp)).fillMaxWidth(),
                    events = if (tall) 3 else 1,
                )
                Calls(vm, bridge, settings, go)
                Pad(go, missing)
            }
        }
    }
}

/** Telefon ekrani: ulanish, soat, batareya, holat va oxirgi buyruqlar. */
@Composable
private fun Screen(b: BridgeState, s: AppSettings, log: List<LogEntry>, now: Long, modifier: Modifier, events: Int) {
    val context = LocalContext.current
    val battery = remember(now / 30_000) { batteryPercent(context) }
    val name = remember(b.on, b.trouble) { Radio.name(context) }
    val face = faceOf(b, s, now)
    val last = log.filter { it.done || it.failed }.take(events)
    Lcd(modifier, full = true) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                Bars(if (b.nokia != null) 4 else if (b.ready) 2 else 0)
                Text(name, Modifier.weight(1f, fill = false), style = Words.lcdSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(clock(now), Modifier.padding(horizontal = 8.dp), style = Words.lcdSmall)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                if (battery >= 0) {
                    Text("$battery%", style = Words.lcdSmall)
                    Sign(
                        if (battery > 70) R.drawable.ic_battery_full else if (battery > 35) R.drawable.ic_battery_medium else if (battery > 12) R.drawable.ic_battery_low else R.drawable.ic_battery,
                        size = 24.dp,
                    )
                }
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            BoxWithConstraints(Modifier.weight(1f, fill = false)) { if (maxHeight >= 46.dp) Sign(face.icon, size = minOf(maxHeight, 64.dp)) }
            Fit(face.big, Words.lcdHuge)
            Fit(face.small, Words.lcd, lines = 2)
        }
        if (last.isNotEmpty()) {
            LcdRows(Modifier.padding(top = 4.dp)) {
                for (e in last) {
                    Dots()
                    LcdRow(e.words, moment(e.time, now), icon = if (e.failed) R.drawable.ic_close else R.drawable.ic_check)
                }
            }
        }
    }
}

/** Go'shak klavishlari: holatga qarab faqat kerakligi turadi. */
@Composable
private fun Calls(vm: MainViewModel, b: BridgeState, s: AppSettings, go: (String) -> Unit) {
    val context = LocalContext.current
    val asks = LocalAsks.current
    val on = { if (!vm.turnOn(context)) asks.bluetooth() }
    Cells(if (b.on && b.trouble != Trouble.FAILED && b.trouble != Trouble.NO_BLUETOOTH) 2 else 1, gap = 10.dp) {
        when {
            b.trouble == Trouble.NO_PERMISSION -> BigKey(stringResource(R.string.give_permission), asks.bluetooth, icon = R.drawable.ic_shield)
            !b.on -> BigKey(stringResource(R.string.turn_on), on, kind = KeyKind.CALL, icon = R.drawable.ic_phone)
            b.trouble == Trouble.BLUETOOTH_OFF -> BigKey(stringResource(R.string.enable_bluetooth), asks.enableRadio, icon = R.drawable.ic_bluetooth)
            b.wrongPinAt > 0 -> BigKey(stringResource(R.string.show_pin), { go(Routes.NOKIA) }, icon = R.drawable.ic_key)
            b.trouble == Trouble.NONE && s.seenAt == 0L -> BigKey(stringResource(R.string.connect_nokia), { go(Routes.NOKIA) }, icon = R.drawable.ic_bluetooth)
            b.trouble == Trouble.NONE -> BigKey(stringResource(R.string.be_visible), asks.visible, icon = R.drawable.ic_eye)
        }
        if (b.on) BigKey(stringResource(R.string.stop), { vm.turnOff(context) }, kind = KeyKind.END, icon = R.drawable.ic_power)
    }
}

/** Raqamli klavishlar: har biri bitta bo'lim. */
@Composable
private fun Pad(go: (String) -> Unit, missing: Int) {
    Box {
        Cells(3) {
            PadKey("1", R.drawable.ic_commands, stringResource(R.string.commands), { go(Routes.COMMANDS) })
            PadKey("2", R.drawable.ic_bluetooth, stringResource(R.string.nokia_link), { go(Routes.NOKIA) })
            PadKey("3", R.drawable.ic_shield, stringResource(R.string.grants), { go(Routes.GRANTS) }, badge = missing)
            PadKey("4", R.drawable.ic_notes, stringResource(R.string.notes), { go(Routes.NOTES) })
            PadKey("5", R.drawable.ic_alarm, stringResource(R.string.reminders), { go(Routes.REMINDERS) })
            PadKey("6", R.drawable.ic_zap, stringResource(R.string.modes), { go(Routes.MODES) })
            if (BuildConfig.FULL) PadKey("7", R.drawable.ic_mail, stringResource(R.string.sms), { go(Routes.SMS) })
            else PadKey("7", R.drawable.ic_globe, stringResource(R.string.sites), { go(Routes.SITES) })
            PadKey("8", R.drawable.ic_robot, stringResource(R.string.ai), { go(Routes.AI) })
            if (BuildConfig.FULL) PadKey("9", R.drawable.ic_car, stringResource(R.string.taxi), { go(Routes.TAXI) })
            else PadKey("9", R.drawable.ic_computer, stringResource(R.string.computer), { go(Routes.COMPUTER) })
            PadKey("*", R.drawable.ic_list, stringResource(R.string.log), { go(Routes.LOG) })
            PadKey("0", R.drawable.ic_gear, stringResource(R.string.settings), { go(Routes.SETTINGS) })
            if (BuildConfig.FULL) PadKey("#", R.drawable.ic_computer, stringResource(R.string.computer), { go(Routes.COMPUTER) })
            else PadKey("#", R.drawable.ic_eye, stringResource(R.string.be_visible), LocalAsks.current.visible)
        }
        Spacer(Modifier)
    }
}
