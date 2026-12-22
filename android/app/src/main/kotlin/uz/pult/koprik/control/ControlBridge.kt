package uz.pult.koprik.control

import android.content.Intent
import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uz.pult.engine.ScreenItem
import uz.pult.engine.SwipeDir

/** Ekranni boshqarish imkoniyatlari (Full versiyadagi Accessibility xizmati amalga oshiradi). */
interface ScreenControl {
    /** Old plandagi ilova paketi. */
    fun currentPackage(): String?

    /** Ko'rinib turgan matnli elementlar. */
    fun snapshot(): List<ScreenItem>

    /** Element ustiga bosish (avval tugun orqali, bo'lmasa koordinata bo'yicha). */
    fun click(item: ScreenItem): Boolean

    fun tap(x: Int, y: Int): Boolean

    /** Uzoq bosish. */
    fun longPress(x: Int, y: Int): Boolean

    fun swipe(dir: SwipeDir): Boolean

    /** Fokusdagi (yoki birinchi) matn maydoniga yozish. */
    fun typeText(text: String): Boolean

    /** AccessibilityService.GLOBAL_ACTION_* */
    fun global(action: Int): Boolean

    /** Xizmat konteksti orqali ilova ochish (fon cheklovlarisiz). */
    fun launch(intent: Intent): Boolean

    /** Ekran rasmi (to'liq o'lchamda). Android 11 dan past yoki xatoda null. */
    fun screenshot(): Bitmap?
}

object ControlBridge {
    private val state = MutableStateFlow<ScreenControl?>(null)

    /** UI uchun: xizmat yoqilganmi. */
    val connected: StateFlow<ScreenControl?> = state.asStateFlow()

    val control: ScreenControl? get() = state.value

    fun attach(c: ScreenControl) {
        state.value = c
    }

    fun detach(c: ScreenControl) {
        if (state.value === c) state.value = null
    }

    /** Oxirgi "ekran" ro'yxati: Nokia raqam bilan bosganda shu ro'yxatdan olinadi. */
    @Volatile
    var lastItems: List<ScreenItem> = emptyList()

    /** Taksi tasdiqlash kutilmoqda (vaqt belgisi, ms). 0 - yo'q. */
    @Volatile
    var taxiPendingAt: Long = 0L
}
