package uz.pult.koprik.control

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.view.Display
import androidx.core.content.ContextCompat
import uz.pult.engine.CameraRequest
import uz.pult.engine.Crop
import uz.pult.engine.LiveOp
import uz.pult.engine.LiveView
import uz.pult.engine.LocalApi
import uz.pult.engine.Notifs
import uz.pult.engine.PhoneAction
import uz.pult.engine.ScreenModel
import uz.pult.engine.SwipeDir
import uz.pult.engine.TapTarget
import uz.pult.engine.Taxi
import uz.pult.koprik.BuildConfig
import uz.pult.koprik.R
import uz.pult.koprik.data.SettingsStore
import uz.pult.koprik.notif.NotifStore
import uz.pult.koprik.probe.ProbeBus
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Ekran boshqaruvi va Yandex Go taksi amallari. Fon oqimida chaqiriladi. */
class ControlActions(context: Context, private val settings: SettingsStore) {

    private val ctx = context.applicationContext
    private val pm: PackageManager = ctx.packageManager

    fun run(action: PhoneAction, value: String): String {
        when (action) {
            PhoneAction.WAKE -> return wake()
            PhoneAction.APPS -> return apps()
            PhoneAction.TAXI_PLACES -> return LocalApi.ok(
                Taxi.parsePlaces(settings.load().taxiPlaces).joinToString("\n") { it.name }
            )
            PhoneAction.NOTIF_LIST -> return notifList(peek = value.trim() == "peek")
            PhoneAction.NOTIF_GET -> return notifGet(value)
            PhoneAction.NOTIF_NEW -> return notifNew(value)
            PhoneAction.CAMERA -> return camera(value)
            PhoneAction.LOCATION -> return location()
            PhoneAction.NOTIF_OPEN -> return notifOpen(value)
            PhoneAction.NOTIF_REPLY -> return notifReply(value)
            else -> Unit
        }
        val c = ControlBridge.control ?: return LocalApi.err(ctx.getString(R.string.ctl_err_disabled))
        return when (action) {
            PhoneAction.SCREEN -> LocalApi.ok(screenText(c))
            PhoneAction.TAP -> tap(c, value)
            PhoneAction.TAP_XY -> tapXY(c, value)
            PhoneAction.SWIPE -> swipe(c, value)
            PhoneAction.TYPE -> type(c, value)
            PhoneAction.BACK -> global(c, AccessibilityService.GLOBAL_ACTION_BACK, R.string.ctl_back)
            PhoneAction.HOME -> global(c, AccessibilityService.GLOBAL_ACTION_HOME, R.string.ctl_home)
            PhoneAction.RECENTS -> global(c, AccessibilityService.GLOBAL_ACTION_RECENTS, R.string.ctl_recents)
            PhoneAction.NOTIFICATIONS ->
                global(c, AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, R.string.ctl_notifications)
            PhoneAction.QUICK_SETTINGS ->
                global(c, AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, R.string.ctl_quick_settings)
            PhoneAction.LOCK -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                global(c, AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, R.string.ctl_locked, withScreen = false)
            } else {
                LocalApi.err(ctx.getString(R.string.ctl_err_old_android))
            }
            PhoneAction.SCREENSHOT -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                global(c, AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT, R.string.ctl_screenshot, withScreen = false)
            } else {
                LocalApi.err(ctx.getString(R.string.ctl_err_old_android))
            }
            PhoneAction.OPEN_APP -> openApp(c, value)
            PhoneAction.TAXI -> taxi(c, value)
            PhoneAction.TAXI_CONFIRM -> taxiConfirm(c)
            PhoneAction.TAXI_STATUS -> taxiStatus(c)
            PhoneAction.SCREEN_IMAGE -> screenImage(c)
            PhoneAction.LIVE -> live(c, value)
            else -> LocalApi.err(ctx.getString(R.string.api_err_action))
        }
    }

    // ---------------- ekran ----------------

    private fun appLabel(pkg: String?): String {
        if (pkg.isNullOrEmpty()) return "?"
        return try {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            pkg
        }
    }

    /** Joriy ekran ro'yxati (raqamlar keyingi "bosish" uchun eslab qolinadi). */
    private fun screenText(c: ScreenControl): String {
        val items = ScreenModel.select(c.snapshot())
        ControlBridge.lastItems = items
        val header = ctx.getString(R.string.ctl_header, appLabel(c.currentPackage()))
        if (items.isEmpty()) return header + "\n" + ctx.getString(R.string.ctl_empty)
        return ScreenModel.format(header, items)
    }

    /** Amaldan keyin ekran o'zgarishini kutib, yangi ro'yxatni qo'shib qaytaradi. */
    private fun thenScreen(c: ScreenControl, done: String): String {
        settle(c, 600, 2_500, 250)
        return LocalApi.ok(done + "\n" + screenText(c))
    }

    private fun tap(c: ScreenControl, value: String): String {
        val target = ScreenModel.parseTap(value) ?: return LocalApi.err(ctx.getString(R.string.ctl_err_tap_arg))
        val item = when (target) {
            is TapTarget.Index -> {
                val items = ControlBridge.lastItems
                if (target.number > items.size) {
                    return LocalApi.err(ctx.getString(R.string.ctl_err_index, target.number, items.size))
                }
                items[target.number - 1]
            }
            is TapTarget.Text -> {
                val fresh = ScreenModel.select(c.snapshot())
                val i = ScreenModel.findByText(fresh, target.text)
                if (i < 0) return LocalApi.err(ctx.getString(R.string.ctl_err_text_not_found, target.text))
                fresh[i]
            }
        }
        if (!c.click(item)) return LocalApi.err(ctx.getString(R.string.ctl_err_tap_failed))
        return thenScreen(c, ctx.getString(R.string.ctl_tapped, item.text))
    }

    private fun tapXY(c: ScreenControl, value: String): String {
        val (x, y) = ScreenModel.parseXY(value) ?: return LocalApi.err(ctx.getString(R.string.ctl_err_xy_arg))
        if (!c.tap(x, y)) return LocalApi.err(ctx.getString(R.string.ctl_err_tap_failed))
        return thenScreen(c, ctx.getString(R.string.ctl_tapped_xy, x, y))
    }

    private fun swipe(c: ScreenControl, value: String): String {
        val dir = ScreenModel.parseSwipe(value) ?: return LocalApi.err(ctx.getString(R.string.ctl_err_swipe_arg))
        if (!c.swipe(dir)) return LocalApi.err(ctx.getString(R.string.ctl_err_gesture))
        val label = ctx.getString(
            when (dir) {
                SwipeDir.UP -> R.string.ctl_dir_up
                SwipeDir.DOWN -> R.string.ctl_dir_down
                SwipeDir.LEFT -> R.string.ctl_dir_left
                SwipeDir.RIGHT -> R.string.ctl_dir_right
            }
        )
        return thenScreen(c, ctx.getString(R.string.ctl_swiped, label))
    }

    private fun type(c: ScreenControl, value: String): String {
        if (!c.typeText(value)) return LocalApi.err(ctx.getString(R.string.ctl_err_no_field))
        return thenScreen(c, ctx.getString(R.string.ctl_typed))
    }

    private fun global(c: ScreenControl, action: Int, label: Int, withScreen: Boolean = true): String {
        if (!c.global(action)) return LocalApi.err(ctx.getString(R.string.ctl_err_gesture))
        return if (withScreen) thenScreen(c, ctx.getString(label)) else LocalApi.ok(ctx.getString(label))
    }

    @Suppress("DEPRECATION")
    private fun wake(): String {
        val power = ctx.getSystemService(PowerManager::class.java)
        if (power.isInteractive) return LocalApi.ok(ctx.getString(R.string.ctl_already_awake))
        val lock = power.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "nokiapult:wake"
        )
        lock.acquire(5_000L)
        return LocalApi.ok(ctx.getString(R.string.ctl_woke))
    }

    // ---------------- ilovalar ----------------

    private data class App(val label: String, val pkg: String)

    private fun launcherApps(): List<App> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { App(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }

    private fun apps(): String {
        val list = launcherApps()
        val text = list.take(MAX_APPS).joinToString("\n") { it.label }
        return LocalApi.ok(ctx.getString(R.string.ctl_apps_header, list.size) + "\n" + text)
    }

    private fun launchPackage(c: ScreenControl, pkg: String): Boolean {
        val intent = pm.getLaunchIntentForPackage(pkg) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return c.launch(intent)
    }

    private fun openApp(c: ScreenControl, name: String): String {
        val q = name.trim().lowercase()
        val list = launcherApps()
        val app = list.firstOrNull { it.label.lowercase() == q }
            ?: list.firstOrNull { it.label.lowercase().contains(q) }
            ?: return LocalApi.err(ctx.getString(R.string.ctl_err_app_not_found, name))
        if (!launchPackage(c, app.pkg)) return LocalApi.err(ctx.getString(R.string.ctl_err_launch, app.label))
        // ilova avval bo'sh sarlavhasini, keyin ro'yxatini ko'rsatadi: bir soniya o'zgarmasa tayyor
        settle(c, 800, 7_000, 1_000, app.pkg)
        return LocalApi.ok(ctx.getString(R.string.ctl_opened, app.label) + "\n" + screenText(c))
    }

    // ---------------- taksi ----------------

    private fun taxi(c: ScreenControl, value: String): String {
        val places = Taxi.parsePlaces(settings.load().taxiPlaces)
        if (places.isEmpty()) return LocalApi.err(ctx.getString(R.string.taxi_err_no_places))
        val req = Taxi.parseRequest(value, places)
            ?: return LocalApi.err(
                ctx.getString(R.string.taxi_err_unknown_place, value, places.joinToString(", ") { it.name })
            )
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(Taxi.link(req)))
            .setPackage(Taxi.PACKAGE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = try {
            c.launch(intent)
        } catch (e: ActivityNotFoundException) {
            false
        }
        if (!launched) return LocalApi.err(ctx.getString(R.string.taxi_err_not_installed))
        ControlBridge.taxiPendingAt = System.currentTimeMillis()
        // Yandex Go yuklanib, buyurtma tugmasi chiqquncha kutamiz (20 s gacha)
        var items = ScreenModel.select(c.snapshot())
        var waited = 0
        while (waited < TAXI_WAIT_MS &&
            !(c.currentPackage() == Taxi.PACKAGE && Taxi.findOrderButton(items) >= 0)
        ) {
            pause(1000)
            waited += 1000
            items = ScreenModel.select(c.snapshot())
        }
        ControlBridge.lastItems = items
        val head = ctx.getString(R.string.taxi_opened, req.place.name, req.tariff)
        return if (Taxi.findOrderButton(items) >= 0) {
            val sum = Taxi.summary(items).joinToString("\n")
            LocalApi.ok(head + (if (sum.isEmpty()) "" else "\n$sum") + "\n" + ctx.getString(R.string.taxi_confirm_hint))
        } else {
            LocalApi.ok(head + "\n" + ctx.getString(R.string.taxi_no_button) + "\n" + screenText(c))
        }
    }

    private fun taxiConfirm(c: ScreenControl): String {
        val pending = ControlBridge.taxiPendingAt
        if (pending == 0L || System.currentTimeMillis() - pending > CONFIRM_WINDOW_MS) {
            return LocalApi.err(ctx.getString(R.string.taxi_err_not_pending))
        }
        if (c.currentPackage() != Taxi.PACKAGE) return LocalApi.err(ctx.getString(R.string.taxi_err_not_on_screen))
        val items = ScreenModel.select(c.snapshot())
        val i = Taxi.findOrderButton(items)
        if (i < 0) {
            return LocalApi.err(ctx.getString(R.string.taxi_err_button_gone) + "\n" + screenText(c))
        }
        if (!c.click(items[i])) return LocalApi.err(ctx.getString(R.string.ctl_err_tap_failed))
        ControlBridge.taxiPendingAt = 0L
        pause(3000)
        return LocalApi.ok(ctx.getString(R.string.taxi_ordered, items[i].text) + "\n" + screenText(c))
    }

    private fun taxiStatus(c: ScreenControl): String {
        if (c.currentPackage() != Taxi.PACKAGE) {
            if (!launchPackage(c, Taxi.PACKAGE)) return LocalApi.err(ctx.getString(R.string.taxi_err_not_installed))
            pause(3000)
        }
        val items = ScreenModel.select(c.snapshot())
        ControlBridge.lastItems = items
        val lines = Taxi.statusLines(items)
        return if (lines.isEmpty()) {
            LocalApi.ok(ctx.getString(R.string.taxi_status_none) + "\n" + screenText(c))
        } else {
            LocalApi.ok(ctx.getString(R.string.taxi_status_head) + "\n" + lines.joinToString("\n"))
        }
    }

    // ---------------- ekran rasmi ----------------

    private fun screenImage(c: ScreenControl): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return LocalApi.err(ctx.getString(R.string.ctl_err_old_android))
        val bmp = c.screenshot() ?: return LocalApi.err(ctx.getString(R.string.img_err_failed))
        val b64 = Jpeg.base64(bmp, Crop(0, 0, bmp.width, bmp.height), IMG_W, IMG_H)
        bmp.recycle()
        return LocalApi.ok("IMG $b64")
    }

    // ---------------- jonli pult ----------------

    /** Ekranning haqiqiy o'lchami (panellar bilan, joriy burilishda) - skrinshot bilan bir xil. */
    @Suppress("DEPRECATION")
    private fun screenSize(): Pair<Int, Int> {
        val p = Point()
        ctx.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealSize(p)
        return p.x to p.y
    }

    /** Amalni bajaradi va ekranning so'ralgan qismini rasm qilib qaytaradi (bitta so'rovda). */
    private fun live(c: ScreenControl, value: String): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return LocalApi.err(ctx.getString(R.string.ctl_err_old_android))
        val r = LiveView.parse(value) ?: return LocalApi.err(ctx.getString(R.string.live_err_arg))
        val power = ctx.getSystemService(PowerManager::class.java)
        if (r.op == LiveOp.WAKE) {
            wake()
            pause(600)
        } else if (!power.isInteractive) {
            return LocalApi.err(ctx.getString(R.string.live_err_screen_off))
        }
        if (r.op == LiveOp.TAP || r.op == LiveOp.LONG) {
            val (sw, sh) = screenSize()
            val (x, y) = LiveView.point(r, sw, sh)
            val done = if (r.op == LiveOp.TAP) c.tap(x, y) else c.longPress(x, y)
            if (!done) return LocalApi.err(ctx.getString(R.string.ctl_err_tap_failed))
            pause(700)
        } else {
            val done = when (r.op) {
                LiveOp.SWIPE -> r.swipe?.let { c.swipe(it) } ?: false
                LiveOp.BACK -> c.global(AccessibilityService.GLOBAL_ACTION_BACK)
                LiveOp.HOME -> c.global(AccessibilityService.GLOBAL_ACTION_HOME)
                LiveOp.RECENTS -> c.global(AccessibilityService.GLOBAL_ACTION_RECENTS)
                else -> true
            }
            if (!done) return LocalApi.err(ctx.getString(R.string.ctl_err_gesture))
            if (r.op != LiveOp.LOOK && r.op != LiveOp.WAKE) pause(700)
        }
        val bmp = c.screenshot() ?: return LocalApi.err(ctx.getString(R.string.img_err_failed))
        val w = bmp.width
        val h = bmp.height
        val b64 = Jpeg.base64(bmp, LiveView.crop(r, w, h), r.maxW, r.maxH)
        bmp.recycle()
        return LocalApi.ok(LiveView.response(w, h, b64))
    }

    // ---------------- kamera va joylashuv ----------------

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(ctx, permission) == PackageManager.PERMISSION_GRANTED

    private fun probe(extras: Bundle, timeoutSec: Long): String {
        val c = ControlBridge.control ?: return LocalApi.err(ctx.getString(R.string.ctl_err_disabled))
        val f = ProbeBus.begin() ?: return LocalApi.err(ctx.getString(R.string.probe_err_busy))
        try {
            wake()
            val intent = Intent().setClassName(ctx, ProbeBus.ACTIVITY)
                .putExtras(extras)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            if (!c.launch(intent)) return LocalApi.err(ctx.getString(R.string.probe_err_launch))
            val r = f.get(timeoutSec, TimeUnit.SECONDS)
            return if (r.ok) LocalApi.ok(r.text) else LocalApi.err(r.text)
        } catch (e: TimeoutException) {
            return LocalApi.err(ctx.getString(R.string.probe_err_timeout))
        } finally {
            ProbeBus.end(f)
        }
    }

    private fun camera(value: String): String {
        if (!BuildConfig.FULL) return LocalApi.err(ctx.getString(R.string.probe_err_full_only))
        val r = CameraRequest.parse(value) ?: return LocalApi.err(ctx.getString(R.string.cam_err_arg))
        if (!granted(Manifest.permission.CAMERA)) return LocalApi.err(ctx.getString(R.string.probe_err_permission))
        val extras = Bundle().apply {
            putString(ProbeBus.EXTRA_KIND, ProbeBus.KIND_CAMERA)
            putBoolean(ProbeBus.EXTRA_FRONT, r.front)
            putInt(ProbeBus.EXTRA_MAX_W, r.maxW)
            putInt(ProbeBus.EXTRA_MAX_H, r.maxH)
        }
        return probe(extras, CAMERA_WAIT_S)
    }

    private fun location(): String {
        if (!BuildConfig.FULL) return LocalApi.err(ctx.getString(R.string.probe_err_full_only))
        if (!granted(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            return LocalApi.err(ctx.getString(R.string.probe_err_permission))
        }
        return probe(Bundle().apply { putString(ProbeBus.EXTRA_KIND, ProbeBus.KIND_LOCATION) }, LOCATION_WAIT_S)
    }

    // ---------------- bildirishnomalar ----------------

    private fun notifUnavailable(): String? {
        if (!BuildConfig.FULL) return LocalApi.err(ctx.getString(R.string.notif_err_full_only))
        if (!NotifStore.connected.value) return LocalApi.err(ctx.getString(R.string.notif_err_disabled))
        return null
    }

    /** Bitta xabarning to'liq matni (Nokia dagi oxirgi ro'yxat raqami bo'yicha). */
    private fun notifGet(value: String): String {
        notifUnavailable()?.let { return it }
        val n = Notifs.parseIndex(value) ?: return LocalApi.err(ctx.getString(R.string.notif_err_index_arg))
        val (item, _) = pickNotif(n) ?: return LocalApi.err(ctx.getString(R.string.notif_err_gone, n))
        return LocalApi.ok(Notifs.formatFull(item, offset()))
    }

    private fun notifNew(value: String): String {
        notifUnavailable()?.let { return it }
        val (seq, items) = NotifStore.newSince(value.trim().toLongOrNull() ?: 0L)
        return LocalApi.ok(Notifs.formatNew(seq, items))
    }

    private fun offset(): Long = TimeZone.getDefault().getOffset(System.currentTimeMillis()).toLong()

    /** peek - Nokia dagi raqamlashni o'zgartirmasdan o'qish (AI xulosasi uchun). */
    private fun notifList(peek: Boolean): String {
        notifUnavailable()?.let { return it }
        val items = NotifStore.snapshot().take(Notifs.MAX_SHOW)
        if (!peek) NotifStore.lastShown = items.map { it.key }
        if (items.isEmpty()) return LocalApi.ok(ctx.getString(R.string.notif_empty))
        val text = Notifs.format(items, offset())
        return LocalApi.ok(ctx.getString(R.string.notif_header, items.size) + "\n" + text)
    }

    private fun pickNotif(n: Int) = NotifStore.lastShown.getOrNull(n - 1)?.let { NotifStore.find(it) }

    private fun sendPi(pi: PendingIntent, fill: Intent?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val opts = ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                .toBundle()
            pi.send(ctx, 0, fill, null, null, null, opts)
        } else {
            pi.send(ctx, 0, fill)
        }
    }

    private fun notifOpen(value: String): String {
        notifUnavailable()?.let { return it }
        val n = Notifs.parseIndex(value) ?: return LocalApi.err(ctx.getString(R.string.notif_err_index_arg))
        val (item, h) = pickNotif(n) ?: return LocalApi.err(ctx.getString(R.string.notif_err_gone, n))
        val pi = h.open ?: return LocalApi.err(ctx.getString(R.string.notif_err_cannot_open))
        try {
            sendPi(pi, null)
        } catch (e: PendingIntent.CanceledException) {
            return LocalApi.err(ctx.getString(R.string.notif_err_gone, n))
        }
        val c = ControlBridge.control
        if (c != null) {
            pause(1500)
            return LocalApi.ok(ctx.getString(R.string.notif_opened, item.app) + "\n" + screenText(c))
        }
        return LocalApi.ok(ctx.getString(R.string.notif_opened, item.app))
    }

    private fun notifReply(value: String): String {
        notifUnavailable()?.let { return it }
        val (n, text) = Notifs.parseReply(value) ?: return LocalApi.err(ctx.getString(R.string.notif_err_reply_arg))
        val (item, h) = pickNotif(n) ?: return LocalApi.err(ctx.getString(R.string.notif_err_gone, n))
        val pi = h.reply
        val inputs = h.remoteInputs
        if (pi == null || inputs == null) return LocalApi.err(ctx.getString(R.string.notif_err_no_reply, item.app))
        val intent = Intent()
        val results = Bundle()
        for (ri in inputs) results.putCharSequence(ri.resultKey, text)
        RemoteInput.addResultsToIntent(inputs, intent, results)
        try {
            sendPi(pi, intent)
        } catch (e: PendingIntent.CanceledException) {
            return LocalApi.err(ctx.getString(R.string.notif_err_gone, n))
        }
        return LocalApi.ok(ctx.getString(R.string.notif_replied, item.app, item.title))
    }

    /**
     * Ekran [calm] ms o'zgarmay turguncha kutadi: sekin telefonda uzoqroq, tez telefonda ortiqcha kutmaydi.
     * [pkg] - ochilishi kerak bo'lgan ilova.
     */
    private fun settle(c: ScreenControl, least: Long, most: Long, calm: Long, pkg: String? = null) {
        val end = System.nanoTime() + most * 1_000_000
        pause(least)
        var last = c.snapshot()
        var still = 0L
        while (System.nanoTime() < end && !Thread.currentThread().isInterrupted) {
            pause(250)
            val now = c.snapshot()
            still = if (now.isNotEmpty() && now == last && (pkg == null || c.currentPackage() == pkg)) still + 250 else 0L
            if (still >= calm) return
            last = now
        }
    }

    private fun pause(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    companion object {
        private const val MAX_APPS = 80
        private const val TAXI_WAIT_MS = 20_000
        private const val CONFIRM_WINDOW_MS = 5 * 60_000L
        private const val IMG_W = 240
        private const val IMG_H = 300
        private const val CAMERA_WAIT_S = 20L
        private const val LOCATION_WAIT_S = 32L
    }
}
