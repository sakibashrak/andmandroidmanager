package com.example.admandroidmanager.ui.devices

import com.example.admandroidmanager.data.api.Device
import com.example.admandroidmanager.ui.theme.Tone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

class DeviceFormatTest {
    private val now = Instant.parse("2026-12-21T12:00:00Z").toEpochMilli()

    private fun ago(seconds: Long) = Instant.ofEpochMilli(now - seconds * 1000).toString()
    private fun rel(iso: String?) = relativeTime(iso, now, ZoneOffset.UTC, Locale.US)

    @Test
    fun `relative time matches the web wording`() {
        assertEquals("—", rel(null))
        assertEquals("just now", rel(ago(10)))
        assertEquals("just now", rel(ago(-30))) // phone clock a bit behind the server
        assertEquals("1 min ago", rel(ago(50)))
        assertEquals("5 min ago", rel(ago(5 * 60)))
        assertEquals("3 h ago", rel(ago(3 * 3600)))
        assertEquals("1 day ago", rel(ago(24 * 3600)))
        assertEquals("12 days ago", rel(ago(12 * 24 * 3600)))
        assertEquals("Oct 22, 2026", rel(ago(60L * 24 * 3600)))
        assertEquals("5 min ago", rel("2026-12-21T12:55:00+01:00")) // offsets, not just Z
        assertEquals("garbage", rel("garbage"))
    }

    @Test
    fun `full time in the given zone, with fallbacks`() {
        val text = fullTime("2026-12-21T12:55:00+01:00", ZoneOffset.UTC, Locale.US)
        assertTrue(text, text.startsWith("Dec 21, 2026") && "11:55:00" in text)
        assertEquals("—", fullTime(null))
        assertEquals("—", fullTime(""))
        assertEquals("garbage", fullTime("garbage"))
    }

    @Test
    fun `status tones`() {
        assertEquals(Tone.Ok, statusTone("online"))
        assertEquals(Tone.Ok, statusTone("ONLINE"))
        assertEquals(Tone.Warn, statusTone("registered"))
        assertEquals(Tone.Err, statusTone("failed"))
        assertEquals(Tone.Neutral, statusTone("charging"))
    }

    @Test
    fun `an acknowledged lock with a message`() {
        val info = device(
            """{"lockStateObj":{"commandId":"c1","state":"lock","message":"Call IT","statusArr":[
                {"time":"2026-12-11T09:30:00.000Z","state":"cmd_received_to_backend"},
                {"time":"2026-12-11T09:30:00.412Z","state":"cmd_send_to_android_device"},
                {"time":"2026-12-11T09:30:01.950Z","state":"android_device_ack_to_server"}]}}""",
        ).lockInfo()!!

        assertTrue(info.locked)
        assertTrue(info.acknowledged)
        assertEquals("Call IT", info.message)
        assertEquals("Locked" to Tone.Ok, info.badge()) // all three steps: green
    }

    @Test
    fun `a lock the backend sent but the phone hasn't confirmed keeps its message`() {
        // The shape GET /api/devices/{deviceId} returns right after a lock.
        val info = device(
            """{"lockStateObj":{"state":"lock","message":"Your device has been locked by your administrator. Call 555",
               "commandId":"c1","statusArr":[{"time":"2026-12-21T09:04:26.345Z","state":"cmd_received_to_backend"},
               {"time":"2026-12-21T09:04:26.785Z","state":"cmd_send_to_android_device"}]}}""",
        ).lockInfo()!!

        assertTrue(info.locked)
        assertEquals("Your device has been locked by your administrator. Call 555", info.message)
        assertEquals(setOf("cmd_received_to_backend", "cmd_send_to_android_device"), info.steps)
        assertEquals("Trying to lock the device" to Tone.Warn, info.badge()) // received and sent: yellow
    }

    @Test
    fun `an unlock the phone hasn't confirmed is pending`() {
        val info = device("""{"lockStateObj":{"state":"unlock","statusArr":[{"state":"cmd_received_to_backend"}]}}""").lockInfo()!!

        assertFalse(info.locked)
        assertFalse(info.acknowledged)
        assertNull(info.message)
        assertEquals("Trying to unlock the device" to Tone.Info, info.badge()) // only received: blue
    }

    @Test
    fun `an acknowledged unlock is green, a command with no steps yet is grey`() {
        val unlocked = device(
            """{"lockStateObj":{"state":"unlock","statusArr":[{"state":"cmd_received_to_backend"},
               {"state":"cmd_send_to_android_device"},{"state":"android_device_ack_to_server"}]}}""",
        ).lockInfo()!!
        assertEquals("Unlocked" to Tone.Ok, unlocked.badge())
        assertEquals("Trying to lock the device" to Tone.Neutral, device("""{"lockStateObj":{"state":"lock"}}""").lockInfo()!!.badge())
    }

    @Test
    fun `junk telemetry from a phone is ignored, not a crash`() {
        assertNull(device("""{}""").lockInfo())
        assertNull(device("""{"lockStateObj":"locked"}""").lockInfo())
        assertNull(device("""{"lockStateObj":{"state":42}}""").lockInfo())
        assertNull(device("""{"lockStateObj":{"state":"frozen"}}""").lockInfo())
        val info = device("""{"lockStateObj":{"state":"lock","message":"  ","statusArr":[1,null,{"state":7},{"state":"cmd_received_to_backend"}]}}""").lockInfo()!!
        assertEquals(setOf("cmd_received_to_backend"), info.steps)
        assertNull(info.message)
    }

    @Test
    fun `a ping goes from waiting to answered, with the time of its latest step`() {
        val received = """{"time":"2026-12-29T09:30:00.000Z","state":"cmd_received_to_backend"}"""
        val sent = """{"time":"2026-12-29T09:30:00.412Z","state":"cmd_send_to_android_device"}"""
        val failed = """{"time":"2026-12-29T09:30:00.412Z","state":"cmd_send_failed"}"""
        val ack = """{"time":"2026-12-29T09:30:01.950Z","state":"android_device_ack_to_server"}"""
        fun ping(vararg steps: String) =
            device("""{"pingStateObj":{"commandId":"c1","statusArr":[${steps.joinToString()}]}}""").pingInfo()!!

        assertEquals("Waiting for the device" to Tone.Info, ping(received).badge())
        assertEquals("Waiting for the device" to Tone.Warn, ping(received, sent).badge())
        assertEquals("Couldn't be sent" to Tone.Err, ping(received, failed).badge())
        assertEquals("Device answered" to Tone.Ok, ping(received, sent, ack).badge())
        // A quick phone's ack can be stored before the "sent" step.
        assertEquals("Device answered" to Tone.Ok, ping(received, ack, sent).badge())
        assertEquals("2026-12-29T09:30:01.950Z", ping(received, ack, sent).time)
    }

    @Test
    fun `ping and lock state are separate, and junk is ignored`() {
        assertNull(device("""{"lockStateObj":{"state":"lock"}}""").pingInfo())
        assertNull(device("""{"pingStateObj":{"statusArr":[]}}""").lockInfo())
        assertNull(device("""{"pingStateObj":"yes"}""").pingInfo())
        assertEquals(PingInfo(emptySet(), null), device("""{"pingStateObj":{"statusArr":[1,{"state":7,"time":null}]}}""").pingInfo())
    }

    @Test
    fun `an edit sends only what changed, blank clears a field`() {
        val d = Device(deviceId = "d1", name = "Pixel", description = "Front desk")
        assertEquals(emptyMap<String, String?>(), d.changes(" Pixel ", "Front desk\n"))
        assertEquals(mapOf("name" to "Lobby"), d.changes(" Lobby ", "Front desk"))
        assertEquals(mapOf("description" to null), d.changes("Pixel", "  "))
        assertEquals(mapOf("name" to null, "description" to "Till 2"), d.changes("", "Till 2"))
        assertEquals(emptyMap<String, String?>(), Device(deviceId = "d2").changes("", " "))
    }

    private fun device(telemetry: String) =
        Device(deviceId = "d1", telemetry = Json.parseToJsonElement(telemetry) as JsonObject)
}
