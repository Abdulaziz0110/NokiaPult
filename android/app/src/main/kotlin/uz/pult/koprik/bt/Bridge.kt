package uz.pult.koprik.bt

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class Trouble { NONE, NO_PERMISSION, NO_BLUETOOTH, BLUETOOTH_OFF, FAILED }

data class BridgeState(
    /** Xizmat ishlayapti (Nokia kutilmoqda yoki ulangan). */
    val on: Boolean = false,
    val trouble: Trouble = Trouble.NONE,
    val detail: String = "",
    /** Hozir ulangan Nokia nomi. */
    val nokia: String? = null,
    /** Hozir bajarilayotgan buyruq. */
    val running: String? = null,
    /** Shu vaqtgacha telefon boshqalarga ko'rinadi (ms). */
    val visibleUntil: Long = 0L,
    /** Nokia da boshqa PIN terilgan vaqt (ms). */
    val wrongPinAt: Long = 0L,
) {
    val ready: Boolean get() = on && trouble == Trouble.NONE
}

/** Ko'prikning hozirgi holati: xizmat yozadi, ekran, plitka va bildirishnoma o'qiydi. */
class Bridge {
    private val now = MutableStateFlow(BridgeState())
    val state: StateFlow<BridgeState> = now.asStateFlow()

    fun set(change: (BridgeState) -> BridgeState) = now.update(change)
}
