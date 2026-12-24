package com.example.admandroidmanager.ui.devices

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.admandroidmanager.data.api.ApiException
import com.example.admandroidmanager.data.api.CommandType
import com.example.admandroidmanager.data.api.Device
import com.example.admandroidmanager.data.api.DevicesApi
import com.example.admandroidmanager.data.api.ErrorInfo
import com.example.admandroidmanager.data.api.Me
import com.example.admandroidmanager.data.api.errorInfo
import com.example.admandroidmanager.data.session.SessionRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * One device, as in mdm_frontend's DeviceDetailView.vue, with the Ping, Lock and Unlock commands.
 * The lock screen shares this model with the device screen.
 */
class DeviceViewModel(
    private val session: SessionRepository,
    private val devicesApi: DevicesApi,
    private val commands: Commands,
    user: Me,
    val deviceId: String,
) : ViewModel() {
    var device by mutableStateOf<Device?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<ErrorInfo?>(null)
        private set

    /** The server answers 404 both for unknown devices and for other organizations' devices. */
    val notFound: Boolean get() = error?.status == 404

    val canPing = user.permissions.pingDevices
    val canLock = user.permissions.lockDevices
    val canUnlock = user.permissions.unlockDevices

    /** A command to this device is on its way. */
    val busy: Boolean get() = commands.isBusy(deviceId)

    private var seq = 0 // responses to an older request are ignored
    private var ackRefresh: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        val id = ++seq
        loading = true
        viewModelScope.launch {
            try {
                val loaded = session.authorized { devicesApi.get(it, deviceId) }
                if (id == seq) {
                    device = loaded
                    error = null
                }
            } catch (e: ApiException) {
                if (id == seq) {
                    error = e.errorInfo()
                    if (e.status == 404) device = null // deleted, or moved to another organization
                }
            } finally {
                if (id == seq) loading = false
            }
        }
    }

    /** Sends a LOCK with [message] (blank: a plain lock). True once the backend accepted it. */
    suspend fun lock(message: String): Boolean = send(CommandType.LOCK, message)

    /** Tests the path to the device. The device sends no answer and the lock state doesn't change, so nothing to refresh. */
    fun ping() {
        val d = device ?: return
        commands.send(d, CommandType.PING)
    }

    fun unlock() {
        viewModelScope.launch { send(CommandType.UNLOCK, null) }
    }

    private suspend fun send(type: CommandType, message: String?): Boolean {
        val d = device ?: return false
        val sent = commands.send(d, type, message)?.await() ?: return false
        // Show the new lock state now, and again shortly after: the device's acknowledgement
        // usually arrives within a few seconds.
        refresh()
        ackRefresh?.cancel()
        ackRefresh = viewModelScope.launch {
            delay(ACK_REFRESH_MS)
            refresh()
        }
        return sent
    }

    private companion object {
        const val ACK_REFRESH_MS = 3_000L
    }
}
