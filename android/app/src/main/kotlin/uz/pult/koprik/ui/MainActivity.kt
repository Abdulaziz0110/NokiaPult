package uz.pult.koprik.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import uz.pult.koprik.AppContainer
import uz.pult.koprik.PultApp
import uz.pult.koprik.R
import uz.pult.koprik.ui.look.Flash
import uz.pult.koprik.ui.look.KoprikLook
import uz.pult.koprik.ui.look.Layered
import uz.pult.koprik.ui.look.LocalLook
import uz.pult.koprik.ui.pages.AiPage
import uz.pult.koprik.ui.pages.CommandsPage
import uz.pult.koprik.ui.pages.ComputerPage
import uz.pult.koprik.ui.pages.GrantsPage
import uz.pult.koprik.ui.pages.GroupPage
import uz.pult.koprik.ui.pages.HomePage
import uz.pult.koprik.ui.pages.LogPage
import uz.pult.koprik.ui.pages.ModePage
import uz.pult.koprik.ui.pages.ModesPage
import uz.pult.koprik.ui.pages.NewsSheet
import uz.pult.koprik.ui.pages.NokiaPage
import uz.pult.koprik.ui.pages.NotesPage
import uz.pult.koprik.ui.pages.RemindersPage
import uz.pult.koprik.ui.pages.SettingsPage
import uz.pult.koprik.ui.pages.SitesPage
import uz.pult.koprik.ui.pages.SmsPage
import uz.pult.koprik.ui.pages.TaxiPage

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as PultApp).container
        setContent { KoprikContent(container) }
    }
}

object Routes {
    const val HOME = "home"
    const val COMMANDS = "commands"
    const val GROUP = "group/{name}"
    const val NOKIA = "nokia"
    const val GRANTS = "grants"
    const val NOTES = "notes"
    const val REMINDERS = "reminders"
    const val MODES = "modes"
    const val MODE = "mode/{id}"
    const val SMS = "sms"
    const val AI = "ai"
    const val TAXI = "taxi"
    const val LOG = "log"
    const val SETTINGS = "settings"
    const val COMPUTER = "computer"
    const val SITES = "sites"

    fun group(name: String) = "group/" + android.net.Uri.encode(name)
    fun mode(id: String) = "mode/$id"
}

/** Tizimdan so'raladigan narsalar: ruxsatlar, Bluetooth ni yoqish, telefonni ko'rinadigan qilish. */
class Asks(
    val bluetooth: () -> Unit,
    val notify: () -> Unit,
    val probe: () -> Unit,
    val sms: () -> Unit,
    val enableRadio: () -> Unit,
    val visible: () -> Unit,
)

val LocalAsks = staticCompositionLocalOf<Asks> { error("Asks berilmagan") }

/** Ilova har safar ekranga qaytganda o'zgaradigan son: ruxsatlar holati shunga qarab qayta o'qiladi. */
@Composable
fun rememberReturns(): Int {
    var n by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        n++
        onPauseOrDispose { }
    }
    return n
}

@Composable
private fun rememberAsks(vm: MainViewModel): Asks {
    val context = LocalContext.current
    val denied = stringResource(R.string.denied)
    val noRadio = stringResource(R.string.no_bluetooth)
    fun refused(result: Map<String, Boolean>) = result.isNotEmpty() && result.values.none { it }
    val bluetooth = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (refused(r)) {
            vm.say(denied)
            Grants.appPage(context)
        } else {
            vm.turnOn(context)
        }
    }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) Grants.settings(context, Grant.NOTIFY)
    }
    val probe = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (refused(r)) Grants.appPage(context)
    }
    val sms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.all { it }) vm.store.setSms(true) else {
            vm.say(denied)
            Grants.appPage(context)
        }
    }
    val enable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    val visible = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode != Activity.RESULT_CANCELED) vm.visible(if (r.resultCode > 1) r.resultCode else VISIBLE_S)
    }
    fun start(work: () -> Unit) = try {
        work()
    } catch (e: android.content.ActivityNotFoundException) {
        vm.say(noRadio)
    } catch (e: SecurityException) {
        vm.say(denied)
    }
    return remember(vm) {
        Asks(
            bluetooth = { bluetooth.launch(Grants.bluetooth) },
            notify = { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notify.launch(Manifest.permission.POST_NOTIFICATIONS) else Grants.settings(context, Grant.NOTIFY) },
            probe = { probe.launch(Grants.probe) },
            sms = { sms.launch(Grants.sms) },
            enableRadio = { start { enable.launch(Radio.enable()) } },
            visible = { start { visible.launch(Radio.visible(VISIBLE_S)) } },
        )
    }
}

private const val VISIBLE_S = 300

@Composable
fun KoprikContent(container: AppContainer, nav: NavHostController = rememberNavController()) {
    val vm: MainViewModel = viewModel(factory = viewModelFactory { initializer { MainViewModel(container) } })
    KoprikLook {
        CompositionLocalProvider(LocalAsks provides rememberAsks(vm)) { Layered { Pages(vm, nav) } }
    }
}

@Composable
private fun Pages(vm: MainViewModel, nav: NavHostController) {
    val context = LocalContext.current
    val go: (String) -> Unit = { nav.navigate(it) { launchSingleTop = true } }
    val back: () -> Unit = { if (!nav.popBackStack()) Unit }
    val word by vm.word.collectAsStateWithLifecycle()
    val news by vm.news.due.collectAsStateWithLifecycle()
    LifecycleResumeEffect(vm) {
        vm.opened(context)
        onPauseOrDispose { vm.closed() }
    }
    Box(Modifier.fillMaxSize().background(LocalLook.current.body)) {
        NavHost(nav, Routes.HOME, enterTransition = { fadeIn(tween(140)) }, exitTransition = { fadeOut(tween(100)) }) {
            composable(Routes.HOME) { HomePage(vm, go) }
            composable(Routes.COMMANDS) { CommandsPage(vm, back, go) }
            composable(Routes.GROUP) { GroupPage(vm, it.arguments?.getString("name").orEmpty(), back, go) }
            composable(Routes.NOKIA) { NokiaPage(vm, back) }
            composable(Routes.GRANTS) { GrantsPage(back) }
            composable(Routes.NOTES) { NotesPage(vm, back) }
            composable(Routes.REMINDERS) { RemindersPage(vm, back) }
            composable(Routes.MODES) { ModesPage(vm, back, go) }
            composable(Routes.MODE) { ModePage(vm, it.arguments?.getString("id").orEmpty(), back) }
            composable(Routes.SMS) { SmsPage(vm, back) }
            composable(Routes.AI) { AiPage(vm, back) }
            composable(Routes.TAXI) { TaxiPage(vm, back) }
            composable(Routes.LOG) { LogPage(vm, back) }
            composable(Routes.SETTINGS) { SettingsPage(vm, back, go) }
            composable(Routes.COMPUTER) { ComputerPage(vm, back) }
            composable(Routes.SITES) { SitesPage(vm, back) }
        }
        val w = word
        Flash(
            w?.text, w, vm::wordGone, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
            if (w?.undo != null) stringResource(R.string.undo) else null, vm::undo,
        )
        NewsSheet(news) { vm.news.seen() }
    }
}

/** Boshqa ilovaga matn yoki fayl berish oynasi. */
fun share(context: Context, intent: Intent, title: String) = open(context, Intent.createChooser(intent, title))
