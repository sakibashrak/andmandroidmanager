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
import com.example.admandroidmanager.data.api.LockOptions
import com.example.admandroidmanager.data.api.ErrorInfo
import com.example.admandroidmanager.data.api.Me
import com.example.admandroidmanager.data.api.errorInfo
import com.example.admandroidmanager.data.session.SessionRepository
import com.example.admandroidmanager.ui.components.Toasts
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * One device, as in mdm_frontend's DeviceDetailView.vue, with the Ping, Lock and Unlock commands.
 * The lock and edit screens share this model with the device screen.
 */
class DeviceViewModel(
    private val session: SessionRepository,
    private val devicesApi: DevicesApi,
    private val commands: Commands,
    private val toasts: Toasts,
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
    /** Name and description: root admins, and org admins for their organization's devices. */
    val canEdit = user.permissions.manageUsers

    /** An edit is being saved. */
    var saving by mutableStateOf(false)
        private set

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

    /** Saves the edited fields. True once the backend stored all of them; a toast tells the result either way. */
    suspend fun save(name: String, description: String): Boolean {
        val d = device ?: return false
        if (saving) return false
        val changes = d.changes(name, description)
        if (changes.isEmpty()) return true
        saving = true
        // In this model's scope, so the save finishes and reports even if the edit screen closes first.
        return viewModelScope.async {
            try {
                val saved = session.authorized { devicesApi.update(it, deviceId, changes) }
                seq++ // a refresh still on its way may carry the old values
                loading = false
                device = saved
                error = null
                // A backend that can't rename devices ignores the name and still answers 200.
                val nameOk = "name" !in changes || "name" !in saved.changes(name, description)
                if (nameOk) toasts.ok("Saved ${saved.label}")
                else toasts.error("The name wasn't changed: the server doesn't support renaming devices yet.")
                nameOk
            } catch (e: ApiException) {
                toasts.error("Couldn't save ${d.label}. ${e.errorInfo(SAVE_ERRORS).text}")
                false
            } finally {
                saving = false
            }
        }.await()
    }

    /** Sends a LOCK with its message and warning tone. True once the backend accepted it. */
    suspend fun lock(options: LockOptions): Boolean = send(CommandType.LOCK, options)

    /** Tests the path to the device, which acknowledges it like any command. */
    fun ping() {
        viewModelScope.launch { send(CommandType.PING) }
    }

    fun unlock() {
        viewModelScope.launch { send(CommandType.UNLOCK) }
    }

    private suspend fun send(type: CommandType, lock: LockOptions? = null): Boolean {
        val d = device ?: return false
        val sent = commands.send(d, type, lock)?.await() ?: return false
        // Show the new lock or ping state now, and again shortly after: the device's acknowledgement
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
        val SAVE_ERRORS = mapOf(
            403 to "You don't have permission to edit this device.",
            404 to "Device no longer exists.",
        )
    }
}
