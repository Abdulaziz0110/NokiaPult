package uz.pult.koprik.ui.pages

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.pult.koprik.R
import uz.pult.koprik.control.ControlBridge
import uz.pult.koprik.notif.NotifStore
import uz.pult.koprik.ui.Asks
import uz.pult.koprik.ui.Grant
import uz.pult.koprik.ui.Grants
import uz.pult.koprik.ui.LocalAsks
import uz.pult.koprik.ui.look.Chevron
import uz.pult.koprik.ui.look.Head
import uz.pult.koprik.ui.look.Heading
import uz.pult.koprik.ui.look.KeyKind
import uz.pult.koprik.ui.look.Line
import uz.pult.koprik.ui.look.LocalLook
import uz.pult.koprik.ui.look.Note
import uz.pult.koprik.ui.look.Page
import uz.pult.koprik.ui.look.Plate
import uz.pult.koprik.ui.look.Sign
import uz.pult.koprik.ui.look.WordKey
import uz.pult.koprik.ui.rememberReturns

private class Info(val icon: Int, val name: Int, val note: Int)

private fun infoOf(g: Grant): Info = when (g) {
    Grant.BLUETOOTH -> Info(R.drawable.ic_bluetooth, R.string.grant_bluetooth, R.string.grant_bluetooth_note)
    Grant.NOTIFY -> Info(R.drawable.ic_bell, R.string.grant_notify, R.string.grant_notify_note)
    Grant.BATTERY -> Info(R.drawable.ic_battery_full, R.string.grant_battery, R.string.grant_battery_note)
    Grant.AUTOSTART -> Info(R.drawable.ic_power, R.string.grant_autostart, R.string.grant_autostart_note)
    Grant.SCREEN -> Info(R.drawable.ic_hand, R.string.grant_screen, R.string.grant_screen_note)
    Grant.MESSAGES -> Info(R.drawable.ic_message, R.string.grant_messages, R.string.grant_messages_note)
    Grant.PROBE -> Info(R.drawable.ic_camera, R.string.grant_probe, R.string.grant_probe_note)
    Grant.POPUP -> Info(R.drawable.ic_panel, R.string.grant_popup, R.string.grant_popup_note)
}

private fun ask(context: android.content.Context, asks: Asks, g: Grant) = when (g) {
    Grant.BLUETOOTH -> asks.bluetooth()
    Grant.NOTIFY -> asks.notify()
    Grant.PROBE -> asks.probe()
    else -> Grants.settings(context, g)
}

/** Ruxsatlar: nima uchun kerakligi va holati. Berilmaganlari tepada. */
@Composable
fun GrantsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val asks = LocalAsks.current
    val returns = rememberReturns()
    val control by ControlBridge.connected.collectAsStateWithLifecycle()
    val messages by NotifStore.connected.collectAsStateWithLifecycle()
    val states = remember(returns, control, messages) { Grant.here().map { it to Grants.state(context, it) } }
    val need = states.filter { it.second == false }
    val look = LocalLook.current
    Page(stringResource(R.string.grants), "3", onBack) {
        for ((g, _) in need) {
            val i = infoOf(g)
            Plate {
                Head(stringResource(i.name), i.icon, stringResource(i.note))
                WordKey(stringResource(R.string.allow), { ask(context, asks, g) }, Modifier.fillMaxWidth(), KeyKind.MAIN, R.drawable.ic_check)
                if (g == Grant.SCREEN || g == Grant.MESSAGES) {
                    Note(stringResource(R.string.grant_restricted))
                    WordKey(stringResource(R.string.grant_app_page), { Grants.appPage(context) }, Modifier.fillMaxWidth())
                }
            }
        }
        if (need.isNotEmpty() && need.size < states.size) Heading(stringResource(R.string.grants_given))
        for ((g, state) in states.filter { it.second != false }) {
            val i = infoOf(g)
            Line(stringResource(i.name), icon = i.icon, note = stringResource(i.note), onClick = { ask(context, asks, g) }) {
                if (state == true) Sign(R.drawable.ic_check, tint = look.good) else Chevron()
            }
        }
        if (Grants.miui) Note(stringResource(R.string.grant_miui))
    }
}
