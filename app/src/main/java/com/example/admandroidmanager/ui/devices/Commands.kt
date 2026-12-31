package com.example.admandroidmanager.ui.devices

import androidx.compose.runtime.mutableStateSetOf
import com.example.admandroidmanager.data.api.ApiException
import com.example.admandroidmanager.data.api.CommandType
import com.example.admandroidmanager.data.api.Device
import com.example.admandroidmanager.data.api.DevicesApi
import com.example.admandroidmanager.data.api.LockOptions
import com.example.admandroidmanager.data.api.errorInfo
import com.example.admandroidmanager.data.session.SessionRepository
import com.example.admandroidmanager.ui.components.Toasts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async

/**
 * Sends Ping, Lock and Unlock, like the web's useCommands.ts. App-wide: a command keeps going
 * when the screen that sent it closes, and its result still shows as a toast.
 */
class Commands(
    private val session: SessionRepository,
    private val devicesApi: DevicesApi,
    private val toasts: Toasts,
    private val scope: CoroutineScope,
) {
    /** Devices with a command on its way; their buttons wait. */
    private val inFlight = mutableStateSetOf<String>()

    fun isBusy(deviceId: String): Boolean = deviceId in inFlight

    /**
     * Sends [type] to [device], with [lock] for a LOCK. The result is true once Firebase accepted the push
     * (not that the phone acted on it). Null when that device already has a command on its way.
     */
    fun send(device: Device, type: CommandType, lock: LockOptions? = null): Deferred<Boolean>? {
        if (!inFlight.add(device.deviceId)) return null
        val name = if (type == CommandType.PING) "Check status" else type.name
        return scope.async {
            try {
                session.authorized { devicesApi.sendCommand(it, device.deviceId, type, lock) }
                toasts.ok("$name sent to ${device.label}")
                true
            } catch (e: ApiException) {
                toasts.error("$name to ${device.label} failed. ${e.errorInfo(COMMAND_ERRORS).text}")
                false
            } finally {
                inFlight.remove(device.deviceId)
            }
        }
    }

    private companion object {
        val COMMAND_ERRORS = mapOf(
            403 to "You don't have permission to send this command.",
            404 to "Device no longer exists.",
            409 to "Device has no push target; it must re-register.",
        )
    }
}
