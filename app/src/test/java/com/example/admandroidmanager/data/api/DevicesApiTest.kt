package com.example.admandroidmanager.data.api

import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class DevicesApiTest {
    private val server = MockWebServer()
    private lateinit var api: DevicesApi

    @Before
    fun setUp() {
        server.start()
        api = DevicesApi(ApiClient(server.url("/").toString(), "k", "s"))
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun `lists devices with the paging info, tolerating missing and null fields`() = runBlocking {
        server.enqueue(
            MockResponse(
                body = """{"devices":[
                    {"deviceId":"android-001","name":"Test Android","status":"online","telemetry":{"battery":80}},
                    {"deviceId":"android-002","name":"  ","telemetry":null}],
                    "page":1,"limit":50,"total":120,"totalPages":3}""",
            ),
        )

        val page = api.list("tok")

        assertEquals("/api/devices", server.takeRequest().target)
        assertEquals(listOf("Test Android", "android-002"), page.devices.map { it.label })
        assertEquals("80", page.devices[0].telemetry["battery"].toString())
        assertEquals(0, page.devices[1].telemetry.size)
        assertEquals(120, page.total)
        assertEquals(3, page.totalPages)
    }

    @Test
    fun `an older backend without paging fields still works`() = runBlocking {
        server.enqueue(MockResponse(body = """{"devices":[{"deviceId":"a"}]}"""))

        val page = api.list("tok")

        assertEquals(1, page.devices.size)
        assertEquals(null, page.total)
    }

    @Test
    fun `search and the organization filter are sent URL-encoded, blank search is left out`() = runBlocking {
        repeat(4) { server.enqueue(MockResponse(body = """{"devices":[]}""")) }

        api.list("tok", search = "  pixel  ")
        api.list("tok", search = "50% off_a&b", organizationId = "none")
        api.list("tok", search = "   ", organizationId = "a b&c")
        api.list("tok", search = "front desk")

        assertEquals("/api/devices?search=pixel", server.takeRequest().target)
        assertEquals("/api/devices?search=50%25+off_a%26b&organizationId=none", server.takeRequest().target)
        assertEquals("/api/devices?organizationId=a+b%26c", server.takeRequest().target)
        assertEquals("/api/devices?search=front+desk", server.takeRequest().target)
    }

    @Test
    fun `gets one device, its id encoded in the path`() = runBlocking {
        server.enqueue(MockResponse(body = """{"device":{"deviceId":"a b/c","name":"Lobby"}}"""))

        val device = api.get("tok", "a b/c")

        assertEquals("/api/devices/a%20b%2Fc", server.takeRequest().target)
        assertEquals("Lobby", device.label)
    }

    @Test
    fun `update sends only the given fields, and null to clear one`() = runBlocking {
        repeat(2) { server.enqueue(MockResponse(body = """{"device":{"deviceId":"d1","name":"Lobby"}}""")) }

        val device = api.update("tok", "d1", mapOf("name" to "Lobby"))
        api.update("tok", "d1", mapOf("description" to null))

        val rename = server.takeRequest()
        assertEquals("PATCH", rename.method)
        assertEquals("/api/devices/d1", rename.target)
        assertEquals("""{"name":"Lobby"}""", rename.body?.utf8())
        assertEquals("""{"description":null}""", server.takeRequest().body?.utf8())
        assertEquals("Lobby", device.name)
    }

    @Test
    fun `lock sends its trimmed message and warning tone, unlock sends neither`() = runBlocking {
        val sent = """{"dispatched":true,"command":{"commandId":"c1","deviceId":"d1","type":"LOCK","payload":{}}}"""
        repeat(3) { server.enqueue(MockResponse(code = 201, body = sent)) }

        val res = api.sendCommand("tok", "d1", CommandType.LOCK, LockOptions("  Return to IT  ", toneCode = "UwchYm48"))
        api.sendCommand("tok", "d1", CommandType.UNLOCK)
        api.sendCommand("tok", "d1", CommandType.LOCK, LockOptions("   ", toneCode = null))

        val lock = server.takeRequest()
        assertEquals("POST", lock.method)
        assertEquals("/api/devices/d1/commands", lock.target)
        assertEquals("""{"type":"LOCK","payload":{},"message":"Return to IT","wrntn_key":"UwchYm48","pywrtn":true}""", lock.body?.utf8())
        assertEquals("""{"type":"UNLOCK","payload":{}}""", server.takeRequest().body?.utf8())
        assertEquals("""{"type":"LOCK","payload":{},"pywrtn":false}""", server.takeRequest().body?.utf8())
        assertEquals("c1", res.command?.commandId)
        assertEquals(true, res.dispatched)
    }
}
