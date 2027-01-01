package uz.pult.koprik.phone

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import uz.pult.engine.LocalApi
import uz.pult.engine.MusicInfo
import uz.pult.engine.MusicOp
import uz.pult.engine.PhoneAction
import uz.pult.koprik.R
import uz.pult.koprik.control.ControlActions
import uz.pult.koprik.notif.NotifStore
import uz.pult.server.Phone
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Telefon amallari. Natija: LocalApi.ok(...) yoki LocalApi.err(...). Fon oqimidan chaqiriladi. */
class PhoneActions(context: Context, private val control: ControlActions) : Phone {

    private val ctx = context.applicationContext
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var tts: TextToSpeech? = null

    @Volatile
    private var ttsReady = false

    override fun act(action: String, value: String): String {
        val a = PhoneAction.byId(action) ?: return LocalApi.err(ctx.getString(R.string.api_err_action))
        if (a.needsValue && value.isBlank()) return LocalApi.err(ctx.getString(R.string.api_err_value))
        return run(a, value)
    }

    private fun run(action: PhoneAction, value: String): String = try {
        when (action) {
            PhoneAction.INFO -> info()
            PhoneAction.BATTERY -> battery()
            PhoneAction.TORCH_ON -> torch(true)
            PhoneAction.TORCH_OFF -> torch(false)
            PhoneAction.RING -> ring()
            PhoneAction.RING_STOP -> ringStop()
            PhoneAction.VIBRATE -> vibrate()
            PhoneAction.VOLUME_UP -> volumeStep(AudioManager.ADJUST_RAISE)
            PhoneAction.VOLUME_DOWN -> volumeStep(AudioManager.ADJUST_LOWER)
            PhoneAction.VOLUME_SET -> volumeSet(value)
            PhoneAction.MUTE -> mute()
            PhoneAction.MEDIA_PLAY_PAUSE -> media(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, R.string.act_media_play_pause)
            PhoneAction.MEDIA_NEXT -> media(KeyEvent.KEYCODE_MEDIA_NEXT, R.string.act_media_next)
            PhoneAction.MEDIA_PREV -> media(KeyEvent.KEYCODE_MEDIA_PREVIOUS, R.string.act_media_prev)
            PhoneAction.MUSIC -> music(value)
            PhoneAction.NOTIFY -> notify(value)
            PhoneAction.SAY -> say(value)
            else -> control.run(action, value)
        }
    } catch (e: SecurityException) {
        LocalApi.err(ctx.getString(R.string.act_err_permission, e.message ?: e.javaClass.simpleName))
    } catch (e: RuntimeException) {
        LocalApi.err(ctx.getString(R.string.act_err_generic, e.message ?: e.javaClass.simpleName))
    }

    private fun info(): String {
        val stat = StatFs(Environment.getDataDirectory().path)
        val freeMb = stat.availableBytes / (1024L * 1024L)
        val totalMb = stat.totalBytes / (1024L * 1024L)
        val up = LocalApi.formatUptime(SystemClock.elapsedRealtime(), ctx.getString(R.string.act_day_word))
        return LocalApi.ok(
            ctx.getString(
                R.string.act_info,
                Build.MANUFACTURER, Build.MODEL, Build.VERSION.RELEASE,
                LocalApi.formatMb(freeMb), LocalApi.formatMb(totalMb), up
            )
        )
    }

    private fun battery(): String {
        val i: Intent = ContextCompat.registerReceiver(
            ctx, null, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED
        ) ?: return LocalApi.err(ctx.getString(R.string.act_err_battery))
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val pct = if (level < 0) -1 else level * 100 / scale
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
        val state = ctx.getString(if (charging) R.string.act_battery_charging else R.string.act_battery_discharging)
        val temp = "${tempTenths / 10}.${tempTenths % 10}"
        return LocalApi.ok(ctx.getString(R.string.act_battery, pct, state, temp))
    }

    private fun torch(on: Boolean): String {
        val cm = ctx.getSystemService(CameraManager::class.java)
        val id = try {
            cm.cameraIdList.firstOrNull { cid ->
                cm.getCameraCharacteristics(cid).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (e: CameraAccessException) {
            null
        } ?: return LocalApi.err(ctx.getString(R.string.act_err_no_flash))
        return try {
            cm.setTorchMode(id, on)
            LocalApi.ok(ctx.getString(if (on) R.string.act_torch_on else R.string.act_torch_off))
        } catch (e: CameraAccessException) {
            LocalApi.err(ctx.getString(R.string.act_err_camera_busy))
        }
    }

    private fun ring(): String {
        ringStop()
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: return LocalApi.err(ctx.getString(R.string.act_err_no_ringtone))
        val r: Ringtone = RingtoneManager.getRingtone(ctx, uri)
            ?: return LocalApi.err(ctx.getString(R.string.act_err_no_ringtone))
        r.audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) r.isLooping = true
        try {
            audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        } catch (e: SecurityException) {
            // "Bezovta qilmang" rejimida ovozni o'zgartirib bo'lmaydi - joriy ovozda chalinadi
        }
        r.play()
        ringing = r
        main.postDelayed({ ringStop() }, RING_MS)
        return LocalApi.ok(ctx.getString(R.string.act_ring, RING_MS / 1000))
    }

    private fun ringStop(): String {
        val r = ringing
        ringing = null
        r?.stop()
        return LocalApi.ok(ctx.getString(R.string.act_ring_stop))
    }

    private fun vibrate(): String {
        val v: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ctx.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Vibrator::class.java)
        }
        if (!v.hasVibrator()) return LocalApi.err(ctx.getString(R.string.act_err_no_vibrator))
        v.vibrate(VibrationEffect.createOneShot(800, VibrationEffect.DEFAULT_AMPLITUDE))
        return LocalApi.ok(ctx.getString(R.string.act_vibrate))
    }

    private fun volumeText(): String {
        val cur = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return ctx.getString(R.string.act_volume, cur, max, cur * 100 / max)
    }

    private fun volumeStep(direction: Int): String {
        repeat(2) { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI) }
        return LocalApi.ok(volumeText())
    }

    private fun volumeSet(value: String): String {
        val pct = LocalApi.parsePercent(value) ?: return LocalApi.err(ctx.getString(R.string.act_err_percent))
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, max * pct / 100, AudioManager.FLAG_SHOW_UI)
        return LocalApi.ok(volumeText())
    }

    private fun mute(): String {
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
        val muted = audio.isStreamMute(AudioManager.STREAM_MUSIC)
        return LocalApi.ok(ctx.getString(if (muted) R.string.act_muted else R.string.act_unmuted))
    }

    private fun media(keyCode: Int, label: Int): String {
        mediaKey(keyCode)
        return LocalApi.ok(ctx.getString(label))
    }

    // ---------------- musiqa pulti ----------------

    /** Ijro etayotgan (yoki oxirgi) media sessiya. Bildirishnomalarga ruxsat kerak; bo'lmasa null. */
    private fun session(): MediaController? {
        if (!NotifStore.connected.value) return null
        val msm = ctx.getSystemService(MediaSessionManager::class.java) ?: return null
        val list = try {
            msm.getActiveSessions(ComponentName(ctx, NOTIF_SERVICE))
        } catch (e: SecurityException) {
            return null
        }
        return list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list.firstOrNull()
    }

    private fun mediaKey(keyCode: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private fun appName(pkg: String): String = try {
        ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        pkg
    }

    private fun music(value: String): String {
        val op = MusicInfo.parseOp(value) ?: return LocalApi.err(ctx.getString(R.string.music_err_arg))
        val s = session()
        val controls = s?.transportControls
        when (op) {
            MusicOp.INFO -> Unit
            MusicOp.UP -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
            MusicOp.DOWN -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
            MusicOp.TOGGLE -> when {
                controls == null -> mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                s.playbackState?.state == PlaybackState.STATE_PLAYING -> controls.pause()
                else -> controls.play()
            }
            MusicOp.NEXT -> if (controls == null) mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) else controls.skipToNext()
            MusicOp.PREV -> if (controls == null) mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) else controls.skipToPrevious()
        }
        if (op == MusicOp.NEXT || op == MusicOp.PREV || op == MusicOp.TOGGLE) Thread.sleep(700)
        val now = session()
        val meta = now?.metadata
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return LocalApi.ok(
            MusicInfo.format(
                playing = now?.let { it.playbackState?.state == PlaybackState.STATE_PLAYING },
                volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max,
                title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
                    ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
                artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
                app = now?.let { appName(it.packageName) },
            )
        )
    }

    @SuppressLint("MissingPermission")
    private fun notify(text: String): String {
        if (text.isBlank()) return LocalApi.err(ctx.getString(R.string.act_err_empty_text))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return LocalApi.err(ctx.getString(R.string.act_err_notif_permission))
        }
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, ctx.getString(R.string.act_notif_channel), NotificationManager.IMPORTANCE_HIGH)
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_bridge)
            .setContentTitle(ctx.getString(R.string.act_notif_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .build()
        nm.notify((SystemClock.elapsedRealtime() % 100_000).toInt() + 1000, n)
        return LocalApi.ok(ctx.getString(R.string.act_notified))
    }

    private fun say(text: String): String {
        if (text.isBlank()) return LocalApi.err(ctx.getString(R.string.act_err_empty_text))
        val engine = ensureTts() ?: return LocalApi.err(ctx.getString(R.string.act_err_tts))
        val res = engine.speak(text, TextToSpeech.QUEUE_ADD, null, "pult-${SystemClock.elapsedRealtime()}")
        return if (res == TextToSpeech.SUCCESS) {
            LocalApi.ok(ctx.getString(R.string.act_said))
        } else {
            LocalApi.err(ctx.getString(R.string.act_err_tts))
        }
    }

    private fun ensureTts(): TextToSpeech? {
        tts?.let { if (ttsReady) return it }
        val latch = CountDownLatch(1)
        val created = TextToSpeech(ctx) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            latch.countDown()
        }
        tts = created
        latch.await(8, TimeUnit.SECONDS)
        return if (ttsReady) created else null
    }

    /** Ko'prik to'xtadi: jiringlash va ovozli o'qish bo'shatiladi (kerak bo'lsa qaytadan ochiladi). */
    fun rest() {
        ringStop()
        tts?.shutdown()
        tts = null
        ttsReady = false
    }

    companion object {
        private const val CHANNEL = "actions"
        private const val RING_MS = 30_000L

        /** Full versiyadagi NotificationListener (bt versiyasida yo'q). */
        private const val NOTIF_SERVICE = "uz.pult.koprik.notif.NotifService"

        @Volatile
        private var ringing: Ringtone? = null
    }
}
