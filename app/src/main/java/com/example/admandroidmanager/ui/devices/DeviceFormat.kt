package com.example.admandroidmanager.ui.devices

import com.example.admandroidmanager.data.api.Device
import com.example.admandroidmanager.ui.theme.Tone
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToLong

// Ports of mdm_frontend's utils/format.ts and utils/lockState.ts.

fun statusTone(status: String): Tone = when (status.lowercase()) {
    "online" -> Tone.Ok
    "registered", "pending" -> Tone.Warn
    "offline", "failed" -> Tone.Err
    else -> Tone.Neutral
}

/** "just now", "5 min ago", "3 h ago", "2 days ago", then the date. "—" for null. */
fun relativeTime(
    iso: String?,
    now: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
): String {
    if (iso == null) return "—"
    val t = parseTime(iso) ?: return iso
    val sec = ((now - t.toEpochMilli()) / 1000.0).roundToLong()
    if (sec < 45) return "just now" // also small clock skew between phone and server
    val min = (sec / 60.0).roundToLong()
    if (min < 60) return "$min min ago"
    val hr = (min / 60.0).roundToLong()
    if (hr < 24) return "$hr h ago"
    val days = (hr / 24.0).roundToLong()
    if (days < 30) return "$days day${if (days == 1L) "" else "s"} ago"
    return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).withZone(zone).format(t)
}

/** "21 Dec 2026, 12:55:00" in the phone's language and time zone. "—" for null; the raw text if it doesn't parse. */
fun fullTime(iso: String?, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String {
    if (iso.isNullOrEmpty()) return "—"
    val t = parseTime(iso) ?: return iso
    return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(locale).withZone(zone).format(t)
}

private fun parseTime(iso: String): Instant? = try {
    OffsetDateTime.parse(iso).toInstant() // accepts "Z" and offsets, unlike Instant.parse on older Android
} catch (_: Exception) {
    null
}

// The steps every lock or unlock goes through, in order, as `statusArr` states.
private const val RECEIVED_STEP = "cmd_received_to_backend"
private const val SENT_STEP = "cmd_send_to_android_device"
private const val ACK_STEP = "android_device_ack_to_server"

/** The latest lock or unlock sent to a device, from `telemetry.lockStateObj`. */
data class LockInfo(
    val locked: Boolean,
    /** The text a LOCK asked the device to show, if any. */
    val message: String?,
    /** The `statusArr` states reached so far, e.g. "cmd_send_to_android_device". */
    val steps: Set<String>,
) {
    /** The phone confirmed it applied the command. */
    val acknowledged: Boolean get() = ACK_STEP in steps
}

/** Telemetry comes from phones, so this parses defensively: null when there is no usable lock state. */
fun Device.lockInfo(): LockInfo? {
    val obj = telemetry["lockStateObj"] as? JsonObject ?: return null
    val state = obj["state"].string()?.lowercase().orEmpty()
    val locked = when {
        state.startsWith("unlock") -> false
        state.startsWith("lock") -> true
        else -> return null
    }
    val steps = (obj["statusArr"] as? JsonArray).orEmpty()
        .mapNotNull { (it as? JsonObject)?.get("state").string() }
        .toSet()
    return LockInfo(locked, obj["message"].string()?.takeIf { it.isNotBlank() }, steps)
}

/**
 * The lock badge's label and colour. The colour says how far the command got: blue once the backend
 * received it, yellow once it was sent to the device, green once the device acknowledged it.
 */
fun LockInfo.badge(): Pair<String, Tone> {
    val label = when {
        !acknowledged -> if (locked) "Trying to lock the device" else "Trying to unlock the device"
        locked -> "Locked"
        else -> "Unlocked"
    }
    val tone = when {
        acknowledged -> Tone.Ok
        SENT_STEP in steps -> Tone.Warn
        RECEIVED_STEP in steps -> Tone.Info
        else -> Tone.Neutral // no step recorded yet
    }
    return label to tone
}

private fun JsonElement?.string(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
