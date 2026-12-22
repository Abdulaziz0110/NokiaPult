package uz.pult.koprik.probe

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.location.Location
import android.location.LocationManager
import android.media.ImageReader
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Size
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import uz.pult.engine.Crop
import uz.pult.koprik.R
import uz.pult.koprik.control.Jpeg
import java.util.Locale

/**
 * Nokia so'raganda qisqa vaqtga ochiladigan ko'rinadigan oyna: rasm oladi yoki joylashuvni aniqlaydi va yopiladi.
 * Ekranda nima bo'layotgani yozib turiladi (yashirin ishlamaydi). Rasm saqlanmaydi.
 */
class ProbeActivity : Activity() {

    private val thread = HandlerThread("probe")
    private lateinit var handler: Handler
    private var camera: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var reader: ImageReader? = null
    private val cancel = CancellationSignal()

    @Volatile
    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!ProbeBus.waiting) {
            finish()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        thread.start()
        handler = Handler(thread.looper)

        val isCamera = intent.getStringExtra(ProbeBus.EXTRA_KIND) == ProbeBus.KIND_CAMERA
        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        if (isCamera) {
            val texture = TextureView(this)
            root.addView(texture, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            texture.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) = openCamera(surface)
                override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit
                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean = true
                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
            }
        }
        val label = TextView(this)
        label.setText(if (isCamera) R.string.probe_label_camera else R.string.probe_label_location)
        label.setTextColor(Color.WHITE)
        label.setBackgroundColor(Color.argb(160, 0, 0, 0))
        label.textSize = 20f
        label.gravity = Gravity.CENTER
        label.setPadding(32, 48, 32, 48)
        root.addView(
            label,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )
        setContentView(root)
        if (!isCamera) locate()
    }

    private fun deliver(ok: Boolean, text: String) {
        if (done) return
        done = true
        ProbeBus.complete(ProbeBus.Result(ok, text))
        runOnUiThread { finish() }
    }

    private fun fail(res: Int) = deliver(false, getString(res))

    // ---------------- kamera ----------------

    @SuppressLint("MissingPermission") // ruxsat ControlActions.camera da tekshirilgan, SecurityException ham ushlanadi
    private fun openCamera(texture: SurfaceTexture) {
        val cm = getSystemService(CameraManager::class.java)
        val want = if (intent.getBooleanExtra(ProbeBus.EXTRA_FRONT, false)) {
            CameraCharacteristics.LENS_FACING_FRONT
        } else {
            CameraCharacteristics.LENS_FACING_BACK
        }
        try {
            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == want
            } ?: return fail(R.string.cam_err_none)
            val ch = cm.getCameraCharacteristics(id)
            val map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: return fail(R.string.cam_err_none)
            val still = pick(map.getOutputSizes(ImageFormat.JPEG), 720) ?: return fail(R.string.cam_err_none)
            val preview = pick(map.getOutputSizes(SurfaceTexture::class.java), 480) ?: return fail(R.string.cam_err_none)
            texture.setDefaultBufferSize(preview.width, preview.height)
            val rotation = ch.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            val r = ImageReader.newInstance(still.width, still.height, ImageFormat.JPEG, 1)
            reader = r
            r.setOnImageAvailableListener({ onPhoto(it, rotation) }, handler)
            cm.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(device: CameraDevice) {
                    camera = device
                    startPreview(device, Surface(texture), r.surface)
                }

                override fun onDisconnected(device: CameraDevice) {
                    device.close()
                    fail(R.string.act_err_camera_busy)
                }

                override fun onError(device: CameraDevice, error: Int) {
                    device.close()
                    fail(R.string.act_err_camera_busy)
                }
            }, handler)
        } catch (e: CameraAccessException) {
            fail(R.string.act_err_camera_busy)
        } catch (e: SecurityException) {
            fail(R.string.probe_err_permission)
        }
    }

    /** Qisqa tomoni min dan kichik bo'lmagan eng kichik o'lcham, bunday bo'lmasa eng kattasi. */
    private fun pick(sizes: Array<Size>?, min: Int): Size? {
        if (sizes.isNullOrEmpty()) return null
        return sizes.filter { minOf(it.width, it.height) >= min }.minByOrNull { it.width.toLong() * it.height }
            ?: sizes.maxByOrNull { it.width.toLong() * it.height }
    }

    @Suppress("DEPRECATION") // SessionConfiguration API 28+, minSdk 26
    private fun startPreview(device: CameraDevice, preview: Surface, still: Surface) {
        try {
            device.createCaptureSession(listOf(preview, still), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    session = s
                    try {
                        val req = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                        req.addTarget(preview)
                        req.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                        s.setRepeatingRequest(req.build(), null, handler)
                    } catch (e: CameraAccessException) {
                        fail(R.string.act_err_camera_busy)
                        return
                    }
                    // yorug'lik va fokus moslashishi uchun biroz kutamiz
                    handler.postDelayed({ shoot(device, s, still) }, 1500)
                }

                override fun onConfigureFailed(s: CameraCaptureSession) = fail(R.string.act_err_camera_busy)
            }, handler)
        } catch (e: CameraAccessException) {
            fail(R.string.act_err_camera_busy)
        } catch (e: IllegalStateException) {
            fail(R.string.act_err_camera_busy)
        }
    }

    private fun shoot(device: CameraDevice, s: CameraCaptureSession, still: Surface) {
        try {
            val req = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE)
            req.addTarget(still)
            req.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
            s.capture(req.build(), null, handler)
        } catch (e: CameraAccessException) {
            fail(R.string.act_err_camera_busy)
        } catch (e: IllegalStateException) {
            fail(R.string.act_err_camera_busy)
        }
    }

    private fun onPhoto(r: ImageReader, rotation: Int) {
        val bytes = r.acquireNextImage()?.use { img ->
            val buf = img.planes[0].buffer
            ByteArray(buf.remaining()).also { buf.get(it) }
        } ?: return fail(R.string.cam_err_none)
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return fail(R.string.cam_err_none)
        val b64 = Jpeg.base64(
            bmp, Crop(0, 0, bmp.width, bmp.height),
            intent.getIntExtra(ProbeBus.EXTRA_MAX_W, 240), intent.getIntExtra(ProbeBus.EXTRA_MAX_H, 300), rotation
        )
        bmp.recycle()
        deliver(true, "IMG $b64")
    }

    // ---------------- joylashuv ----------------

    private fun ageMs(l: Location): Long =
        ((SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos) / 1_000_000L).coerceAtLeast(0L)

    private fun send(l: Location) = deliver(
        true, String.format(Locale.US, "%.6f,%.6f,%d,%d", l.latitude, l.longitude, l.accuracy.toInt(), ageMs(l) / 1000)
    )

    @SuppressLint("MissingPermission") // ruxsat ControlActions.location da tekshirilgan, SecurityException ham ushlanadi
    private fun locate() {
        val lm = getSystemService(LocationManager::class.java)
        try {
            val providers = lm.getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER }
            val best = lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.minByOrNull { ageMs(it) }
            if (best != null && ageMs(best) < FRESH_MS) return send(best)
            if (providers.isEmpty()) {
                return if (best != null) send(best) else fail(R.string.loc_err_off)
            }
            for (p in providers) {
                LocationManagerCompat.getCurrentLocation(lm, p, cancel, ContextCompat.getMainExecutor(this)) { l: Location? ->
                    if (l != null) send(l)
                }
            }
            // GPS yopiq joyda topolmasa - oxirgi ma'lum joy
            handler.postDelayed({ if (best != null) send(best) else fail(R.string.loc_err_none) }, LOCATE_MS)
        } catch (e: SecurityException) {
            fail(R.string.probe_err_permission)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!done) deliver(false, getString(R.string.probe_err_closed))
        cancel.cancel()
        session?.close()
        camera?.close()
        reader?.close()
        if (thread.isAlive) thread.quitSafely()
    }

    companion object {
        private const val FRESH_MS = 60_000L
        private const val LOCATE_MS = 25_000L
    }
}
