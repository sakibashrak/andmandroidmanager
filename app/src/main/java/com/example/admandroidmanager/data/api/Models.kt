package com.example.admandroidmanager.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// Response shapes from mdmserver/API.md, as in mdm_frontend's types.ts.

/** Computed by the backend from the user's policy. The UI decides what to show from this alone. */
@Serializable
data class Permissions(
    val viewDevices: Boolean = false,
    val pingDevices: Boolean = false,
    val lockDevices: Boolean = false,
    val unlockDevices: Boolean = false,
    /** Root: users of every organization. Org admin: users of their own organization. */
    val manageUsers: Boolean = false,
    val manageOrganizations: Boolean = false,
    val managePolicies: Boolean = false,
    /** Set a device's organization. */
    val assignDevices: Boolean = false,
    /** Read the backend's api_logs (root only). Missing from older backends. */
    val viewApiLogs: Boolean = false,
)

/** The logged-in user, from login and GET /api/auth/me. */
@Serializable
data class Me(
    val userId: String,
    val email: String,
    val name: String? = null,
    /** null for root admins. */
    val organization: OrganizationRef? = null,
    /** null for root admins and for users with no policy (who then have no permissions). */
    val policy: PolicyRef? = null,
    val permissions: Permissions = Permissions(),
    /** Sent (as true) only for root admins. */
    val isRootAdmin: Boolean = false,
) {
    /** Name if set, else email: what the web header shows. */
    val label: String get() = name?.trim()?.ifEmpty { null } ?: email
}

@Serializable
data class OrganizationRef(val organizationId: String, val name: String, val logoUrl: String? = null)

@Serializable
data class PolicyRef(val policyId: String, val name: String, val isSuper: Boolean = false)

@Serializable
data class LoginResponse(val token: String, val expiresAt: String, val user: Me)

@Serializable
data class MeResponse(val user: Me)

@Serializable
data class HealthResponse(val ok: Boolean = false, val time: String? = null)

@Serializable
data class Device(
    val deviceId: String,
    /** null until a root admin assigns the device to an organization. */
    val organizationId: String? = null,
    val name: String? = null,
    /** Free text set by admins, e.g. "Front desk tablet". */
    val description: String? = null,
    val model: String? = null,
    val platform: String = "android",
    val appVersion: String? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
    /** null until the first heartbeat. */
    val lastSeenAt: String? = null,
    /** "registered" until the first heartbeat; afterwards whatever the app reports (usually "online"). Free-form. */
    val status: String = "",
    /** Reported by the phone, so untrusted: e.g. battery, lockStateObj, isDeviceOwner. */
    val telemetry: JsonObject = JsonObject(emptyMap()),
) {
    /** Name if set, else deviceId. */
    val label: String get() = name?.trim()?.ifEmpty { null } ?: deviceId
}

@Serializable
data class Organization(
    val organizationId: String,
    val name: String,
    val isDeleted: Boolean = false,
    val deletedAt: String? = null,
    val userCount: Int = 0,
    val deviceCount: Int = 0,
    val createdAt: String = "",
    val updatedAt: String = "",
) {
    /** "Acme (deleted)" for deleted ones, so devices that still belong to them stay readable. */
    val displayName: String get() = if (isDeleted) "$name (deleted)" else name
}

/** One page of GET /api/devices. Older backends sent only `devices`, so the paging fields may be missing. */
@Serializable
data class DevicesResponse(
    val devices: List<Device>,
    val page: Int = 1,
    val limit: Int? = null,
    /** Every matching device, not just this page. */
    val total: Int? = null,
    val totalPages: Int? = null,
)

/** GET and PATCH /api/devices/{deviceId}. */
@Serializable
data class DeviceResponse(val device: Device)

@Serializable
enum class CommandType { PING, LOCK, UNLOCK }

/**
 * Answer to POST /api/devices/{deviceId}/commands. `dispatched` means Firebase accepted the push,
 * not that the device ran it. The server keeps no record: this is the only place [SentCommand.commandId] shows up.
 */
@Serializable
data class CommandResponse(val dispatched: Boolean = false, val command: SentCommand? = null)

@Serializable
data class SentCommand(val commandId: String, val deviceId: String = "", val type: String = "")

@Serializable
data class OrganizationsResponse(val organizations: List<Organization>)

@Serializable
internal data class LoginRequest(val email: String, val password: String)

/**
 * What a LOCK carries: the [message] shown on the device while locked (blank: none), and the code of
 * the warning tone it plays until unlocked (null: it locks silently).
 */
data class LockOptions(val message: String, val toneCode: String?)

/** All but [type] and [payload] are for LOCK only, and left out when null. */
@Serializable
internal data class CommandRequest(
    val type: CommandType,
    val payload: JsonObject,
    val message: String? = null,
    @SerialName("wrntn_key") val toneCode: String? = null,
    @SerialName("pywrtn") val playTone: Boolean? = null,
)

/** Body of every error response, e.g. {"error":"error","code":"EW9L8"}. */
@Serializable
internal data class ApiErrorBody(val error: String? = null, val code: String? = null)
