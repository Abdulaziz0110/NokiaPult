package uz.pult.koprik.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.pult.engine.PultProtocol
import uz.pult.koprik.AppContainer
import uz.pult.koprik.data.AppSettings
import uz.pult.koprik.data.LogEntry
import java.io.IOException

sealed interface CheckState {
    data object Idle : CheckState
    data object Running : CheckState
    data class Ok(val info: String, val commands: Int) : CheckState
    data class Failed(val text: String) : CheckState
}

class MainViewModel(private val c: AppContainer) : ViewModel() {

    val settings: StateFlow<AppSettings> = c.settings.flow

    val log: StateFlow<List<LogEntry>> =
        c.log.recent.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val check = MutableStateFlow<CheckState>(CheckState.Idle)
    val checkState: StateFlow<CheckState> = check.asStateFlow()

    fun save(url: String, pin: String, phones: String) {
        c.settings.saveConnection(url, pin, phones)
    }

    fun setSms(on: Boolean) = c.settings.setSmsEnabled(on)

    fun saveTaxi(text: String) = c.settings.saveTaxiPlaces(text)

    fun setAutoStart(on: Boolean) = c.settings.setAutoStart(on)

    fun setAutoTermux(on: Boolean) = c.settings.setAutoTermux(on)

    fun resetCounter() = c.settings.resetCounter()

    fun clearLog() {
        viewModelScope.launch(Dispatchers.IO) { c.log.clear() }
    }

    /** Serverni tekshirish: ping + (PIN bo'lsa) imzolangan ro'yxat so'rovi. */
    fun checkServer() {
        check.value = CheckState.Running
        viewModelScope.launch(Dispatchers.IO) {
            check.value = try {
                val ping = c.client.get("/api/ping")
                if (!PultProtocol.isOk(ping)) {
                    CheckState.Failed(PultProtocol.errorText(ping))
                } else {
                    val pin = c.settings.load().pin
                    val nonce = PultProtocol.parseNonce(c.client.get("/api/nonce"))
                    if (pin.isEmpty() || nonce == null) {
                        CheckState.Ok(ping.trim(), -1)
                    } else {
                        val list = c.client.get("/api/list?n=${PultProtocol.urlEncode(nonce)}&s=${PultProtocol.sign(pin, nonce, "list", "")}")
                        if (PultProtocol.isOk(list)) {
                            val count = PultProtocol.payload(list).lines().count { it.contains('\t') }
                            CheckState.Ok(ping.trim(), count)
                        } else {
                            CheckState.Failed(PultProtocol.errorText(list))
                        }
                    }
                }
            } catch (e: IOException) {
                CheckState.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }
}
