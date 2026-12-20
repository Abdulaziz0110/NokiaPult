package uz.pult.koprik.notif

import android.app.PendingIntent
import android.app.RemoteInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uz.pult.engine.NotifItem
import uz.pult.engine.Notifs

/** Bildirishnoma bilan bog'liq amallar (faqat xotirada, diskka yozilmaydi). */
data class NotifHandles(
    val open: PendingIntent?,
    val reply: PendingIntent?,
    val remoteInputs: Array<RemoteInput>?,
) {
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = System.identityHashCode(this)
}

/** Full versiyadagi NotifService to'ldiradi, Nokia buyruqlari o'qiydi. */
object NotifStore {
    private val lock = Any()
    private var items: List<NotifItem> = emptyList()
    private val handles = HashMap<String, NotifHandles>()

    private val state = MutableStateFlow(false)

    /** Bildirishnomalarga ruxsat berilganmi (xizmat ulanganmi). */
    val connected: StateFlow<Boolean> = state.asStateFlow()

    /** Nokia ga oxirgi ko'rsatilgan ro'yxat (raqam -> kalit). */
    @Volatile
    var lastShown: List<String> = emptyList()

    fun setConnected(on: Boolean) {
        state.value = on
    }

    fun put(item: NotifItem, h: NotifHandles) {
        synchronized(lock) {
            items = Notifs.upsert(items, item)
            handles[item.key] = h
            val keep = items.map { it.key }.toHashSet()
            handles.keys.retainAll(keep)
        }
    }

    fun remove(key: String) {
        synchronized(lock) {
            items = Notifs.remove(items, key)
            handles.remove(key)
        }
    }

    fun snapshot(): List<NotifItem> = synchronized(lock) { items }

    fun find(key: String): Pair<NotifItem, NotifHandles>? = synchronized(lock) {
        val i = items.firstOrNull { it.key == key } ?: return null
        val h = handles[key] ?: return null
        i to h
    }
}
