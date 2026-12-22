package com.example.admandroidmanager.data.api

import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class ApiClientTest {
    private val server = MockWebServer()
    private lateinit var client: ApiClient

    @Before
    fun setUp() {
        server.start()
        client = ApiClient(server.url("/").toString(), "key-1", "secret-1")
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun `login sends credentials and the body, and decodes the user`() = runBlocking {
        server.enqueue(
            MockResponse(
                body = """{"token":"t1","expiresAt":"2026-12-22T00:00:00Z","user":{"userId":"u1","email":"root@x.test",
                    "name":null,"organization":null,"policy":null,"isRootAdmin":true,"someNewField":1,
                    "permissions":{"viewDevices":true,"manageOrganizations":true}}}""",
            ),
        )

        val res = AuthApi(client).login("root@x.test", "pw")

        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/api/auth/login", req.url.encodedPath)
        assertEquals("key-1", req.headers["x-api-key"])
        assertEquals("secret-1", req.headers["x-api-secret"])
        assertNull(req.headers["authorization"])
        assertEquals("""{"email":"root@x.test","password":"pw"}""", req.body?.utf8())
        assertEquals("t1", res.token)
        assertTrue(res.user.isRootAdmin)
        assertTrue(res.user.permissions.manageOrganizations)
        assertEquals(false, res.user.permissions.viewApiLogs) // missing → false
        assertEquals("root@x.test", res.user.label)
    }

    @Test
    fun `session calls send the bearer token`() = runBlocking {
        server.enqueue(MockResponse(body = """{"user":{"userId":"u1","email":"a@x.test","permissions":{}}}"""))

        AuthApi(client).me("tok")

        assertEquals("Bearer tok", server.takeRequest().headers["authorization"])
    }

    @Test
    fun `an error gets its message from the status and keeps the backend code`() = runBlocking {
        server.enqueue(MockResponse(code = 401, body = """{"error":"error","code":"ELOG1"}"""))

        val e = expectApiException { AuthApi(client).login("a@x.test", "bad") }

        assertEquals(401, e.status)
        assertEquals("ELOG1", e.code)
        val info = e.errorInfo(mapOf(401 to "Wrong email or password, or the account is deactivated."))
        assertEquals("Wrong email or password, or the account is deactivated. (ELOG1)", info.text)
    }

    @Test
    fun `an error without a JSON body still has a message`() = runBlocking {
        server.enqueue(MockResponse(code = 500, body = "<html>oops</html>"))

        val e = expectApiException { client.health() }

        assertEquals(500, e.status)
        assertNull(e.code)
        assertEquals("Request failed (500)", e.message)
    }

    @Test
    fun `an unreachable backend is status 0`() = runBlocking {
        val url = server.url("/").toString().trimEnd('/')
        server.close()

        val e = expectApiException { client.health() }

        assertEquals(0, e.status)
        assertEquals("Backend unreachable at $url", e.message)
    }

    @Test
    fun `a missing base URL is reported, not thrown as a crash`() = runBlocking {
        val e = expectApiException { ApiClient("", "k", "s").health() }

        assertEquals("Backend unreachable at (no URL set)", e.message)
    }

    private suspend fun expectApiException(block: suspend () -> Unit): ApiException {
        try {
            block()
        } catch (e: ApiException) {
            return e
        }
        fail("expected ApiException")
        error("unreachable")
    }
}
