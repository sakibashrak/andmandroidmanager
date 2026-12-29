package com.example.admandroidmanager.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.coroutines.executeAsync
import java.io.IOException

/**
 * Every backend call goes through here: the Android twin of mdm_frontend's
 * api/client.ts. It adds the API key and secret (required on every request),
 * the session token when there is one, and turns failures into [ApiException].
 */
class ApiClient(
    baseUrl: String,
    private val apiKey: String,
    private val apiSecret: String,
    private val http: OkHttpClient = OkHttpClient(),
) {
    val baseUrl: String = baseUrl.trimEnd('/')

    val json = Json {
        ignoreUnknownKeys = true // the backend may add fields
        explicitNulls = false
        coerceInputValues = true // a null where a default exists (e.g. telemetry) takes the default
    }

    suspend inline fun <reified T> get(path: String, token: String?): T =
        send(path, token, serializer(), "GET", null)

    /** [body] is JSON text, e.g. `client.json.encodeToString(LoginRequest(...))`. */
    suspend inline fun <reified T> post(path: String, token: String?, body: String? = null): T =
        send(path, token, serializer(), "POST", body)

    suspend inline fun <reified T> patch(path: String, token: String?, body: String): T =
        send(path, token, serializer(), "PATCH", body)

    suspend fun <T> send(
        path: String,
        token: String?,
        response: DeserializationStrategy<T>,
        method: String,
        body: String?,
    ): T {
        val request = try {
            Request.Builder().url(baseUrl + path)
        } catch (_: IllegalArgumentException) {
            throw unreachable() // no or malformed VITE_API_BASE_URL
        }.apply {
            if (apiKey.isNotEmpty()) header("x-api-key", apiKey)
            if (apiSecret.isNotEmpty()) header("x-api-secret", apiSecret)
            if (token != null) header("authorization", "Bearer $token")
            method(method, if (method == "GET") null else (body ?: "").toRequestBody(JSON))
        }.build()

        val (status, text) = try {
            http.newCall(request).executeAsync().use { res ->
                res.code to withContext(Dispatchers.IO) { res.body.string() }
            }
        } catch (_: IOException) {
            throw unreachable()
        }

        // Error bodies are {"error":"error","code":"EW9L8"}: they say nothing
        // about the cause, so the HTTP status picks the message.
        if (status !in 200..299) {
            val code = runCatching { json.decodeFromString<ApiErrorBody>(text).code }.getOrNull()
            throw ApiException(status, code, STATUS_MESSAGES[status] ?: "Request failed ($status)")
        }
        return try {
            json.decodeFromString(response, text)
        } catch (_: IllegalArgumentException) { // SerializationException is one
            throw ApiException(status, null, "The server sent a response this app doesn't understand.")
        }
    }

    /** GET /api/health: needs no session. */
    suspend fun health(): HealthResponse = get("/api/health", null)

    private fun unreachable() = ApiException(0, null, "Backend unreachable at ${baseUrl.ifEmpty { "(no URL set)" }}")

    private companion object {
        val JSON = "application/json".toMediaType()
    }
}
