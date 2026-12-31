package com.example.admandroidmanager.data.api

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URLEncoder

/** The /api/devices endpoints, as in mdm_frontend's api/devices.ts. */
class DevicesApi(private val client: ApiClient) {

    /**
     * The first page (the backend's default size, 50) of the devices the caller may see.
     * [search] matches any part of the device name, ignoring case; blank means no filter,
     * and devices without a name never match. Root admins can also filter by
     * [organizationId]: an organization's id, or "none" for unassigned devices.
     * Everyone else always gets their own organization's devices.
     */
    suspend fun list(token: String, search: String? = null, organizationId: String? = null): DevicesResponse {
        val query = listOfNotNull(
            search?.trim()?.ifEmpty { null }?.let { "search=" + encode(it) },
            organizationId?.let { "organizationId=" + encode(it) },
        ).joinToString("&")
        return client.get("/api/devices" + if (query.isEmpty()) "" else "?$query", token)
    }

    /** One device. A 404 means it doesn't exist or belongs to another organization. */
    suspend fun get(token: String, deviceId: String): Device =
        client.get<DeviceResponse>(devicePath(deviceId), token).device

    /**
     * Changes only the fields in [patch] ("name", "description"); null clears one. Root or org admin.
     * The server ignores fields it doesn't know and still answers 200, so check the returned device.
     */
    suspend fun update(token: String, deviceId: String, patch: Map<String, String?>): Device {
        val body = JsonObject(patch.mapValues { (_, value) -> JsonPrimitive(value) }) // keeps nulls, unlike client.json
        return client.patch<DeviceResponse>(devicePath(deviceId), token, body.toString()).device
    }

    /**
     * Sends a command; the answer comes once Firebase accepted the push, not when the device ran it.
     * [lock] is for LOCK only: its message and warning tone.
     */
    suspend fun sendCommand(token: String, deviceId: String, type: CommandType, lock: LockOptions? = null): CommandResponse {
        val body = CommandRequest(
            type,
            JsonObject(emptyMap()),
            message = lock?.message?.trim()?.ifEmpty { null },
            toneCode = lock?.toneCode,
            // Always said for a lock: without it the phone would play its default tone.
            playTone = lock?.let { it.toneCode != null },
        )
        return client.post(devicePath(deviceId) + "/commands", token, client.json.encodeToString(body))
    }

    private fun devicePath(deviceId: String) = "/api/devices/" + encode(deviceId).replace("+", "%20")

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
