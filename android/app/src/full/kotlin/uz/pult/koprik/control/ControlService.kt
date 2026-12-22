package uz.pult.koprik.control

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.RequiresApi
import uz.pult.engine.ScreenItem
import uz.pult.engine.ScreenModel
import uz.pult.engine.SwipeDir
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Ekranni boshqarish xizmati (Sozlamalar > Maxsus imkoniyatlar > PultKoprik).
 * Faqat Nokia dan kelgan buyruqlarni bajaradi; ekran mazmunini hech qayerga saqlamaydi.
 */
class ControlService : AccessibilityService(), ScreenControl {

    @Volatile
    private var lastPkg: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        ControlBridge.attach(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            event.packageName?.let { lastPkg = it.toString() }
        }
    }

    override fun onInterrupt() {
    }

    override fun onUnbind(intent: Intent?): Boolean {
        ControlBridge.detach(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        ControlBridge.detach(this)
        super.onDestroy()
    }

    // ---------------- ScreenControl ----------------

    override fun currentPackage(): String? = rootInActiveWindow?.packageName?.toString() ?: lastPkg

    override fun snapshot(): List<ScreenItem> {
        val root = rootInActiveWindow ?: return emptyList()
        val out = ArrayList<ScreenItem>()
        collect(root, out, 0)
        return out
    }

    private fun textOf(n: AccessibilityNodeInfo): String? {
        val t = n.text ?: n.contentDescription ?: n.hintText
        return t?.toString()?.takeIf { it.isNotBlank() }
    }

    private fun isClickable(n: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = n
        var steps = 0
        while (cur != null && steps < 4) {
            if (cur.isClickable) return true
            cur = cur.parent
            steps++
        }
        return false
    }

    private fun collect(n: AccessibilityNodeInfo, out: MutableList<ScreenItem>, depth: Int) {
        if (depth > MAX_DEPTH || out.size >= MAX_NODES || !n.isVisibleToUser) return
        val text = textOf(n)
        if (text != null) {
            val r = Rect()
            n.getBoundsInScreen(r)
            out.add(ScreenItem(text, isClickable(n), n.isEditable, r.left, r.top, r.right, r.bottom))
        }
        for (i in 0 until n.childCount) {
            n.getChild(i)?.let { collect(it, out, depth + 1) }
        }
    }

    private fun find(n: AccessibilityNodeInfo, item: ScreenItem, depth: Int): AccessibilityNodeInfo? {
        if (depth > MAX_DEPTH || !n.isVisibleToUser) return null
        val text = textOf(n)
        if (text != null && ScreenModel.clean(text) == item.text) {
            val r = Rect()
            n.getBoundsInScreen(r)
            if (r.left == item.left && r.top == item.top && r.right == item.right && r.bottom == item.bottom) return n
        }
        for (i in 0 until n.childCount) {
            val child = n.getChild(i) ?: continue
            find(child, item, depth + 1)?.let { return it }
        }
        return null
    }

    override fun click(item: ScreenItem): Boolean {
        val root = rootInActiveWindow
        val node = if (root != null) find(root, item, 0) else null
        var cur: AccessibilityNodeInfo? = node
        var steps = 0
        while (cur != null && steps < 5) {
            if (cur.isClickable && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            cur = cur.parent
            steps++
        }
        return tap(item.centerX, item.centerY)
    }

    private fun dispatch(path: Path, durationMs: Long): Boolean {
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()
        val latch = CountDownLatch(1)
        var ok = false
        val started = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                ok = true
                latch.countDown()
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                latch.countDown()
            }
        }, null)
        if (!started) return false
        latch.await(durationMs + 3000, TimeUnit.MILLISECONDS)
        return ok
    }

    override fun tap(x: Int, y: Int): Boolean {
        val p = Path()
        p.moveTo(x.toFloat(), y.toFloat())
        return dispatch(p, 60)
    }

    override fun longPress(x: Int, y: Int): Boolean {
        val p = Path()
        p.moveTo(x.toFloat(), y.toFloat())
        return dispatch(p, 800)
    }

    override fun swipe(dir: SwipeDir): Boolean {
        val m = resources.displayMetrics
        val w = m.widthPixels.toFloat()
        val h = m.heightPixels.toFloat()
        val p = Path()
        when (dir) {
            SwipeDir.UP -> { p.moveTo(w / 2, h * 0.75f); p.lineTo(w / 2, h * 0.25f) }
            SwipeDir.DOWN -> { p.moveTo(w / 2, h * 0.25f); p.lineTo(w / 2, h * 0.75f) }
            SwipeDir.LEFT -> { p.moveTo(w * 0.85f, h / 2); p.lineTo(w * 0.15f, h / 2) }
            SwipeDir.RIGHT -> { p.moveTo(w * 0.15f, h / 2); p.lineTo(w * 0.85f, h / 2) }
        }
        return dispatch(p, 350)
    }

    private fun firstEditable(n: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
        if (depth > MAX_DEPTH || !n.isVisibleToUser) return null
        if (n.isEditable) return n
        for (i in 0 until n.childCount) {
            val child = n.getChild(i) ?: continue
            firstEditable(child, depth + 1)?.let { return it }
        }
        return null
    }

    override fun typeText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val field = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
            ?: firstEditable(root, 0)
            ?: return false
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        return field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    override fun global(action: Int): Boolean = performGlobalAction(action)

    override fun launch(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }

    override fun screenshot(): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        // Android ketma-ket suratlar orasida ~0.3 s talab qiladi - rad etilsa bir marta qaytaramiz
        return captureOnce() ?: run {
            Thread.sleep(450)
            captureOnce()
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun captureOnce(): Bitmap? {
        val result = CompletableFuture<Bitmap?>()
        val exec = Executors.newSingleThreadExecutor()
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, exec, object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val hw = screenshot.hardwareBuffer
                    val bmp = try {
                        Bitmap.wrapHardwareBuffer(hw, screenshot.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                    } finally {
                        hw.close()
                    }
                    result.complete(bmp)
                }

                override fun onFailure(errorCode: Int) {
                    result.complete(null)
                }
            })
            return result.get(5, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            return null
        } finally {
            exec.shutdown()
        }
    }

    companion object {
        private const val MAX_DEPTH = 40
        private const val MAX_NODES = 400
    }
}
