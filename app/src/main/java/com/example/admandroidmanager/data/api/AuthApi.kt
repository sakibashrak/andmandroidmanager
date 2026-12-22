package com.example.admandroidmanager.data.api

import kotlinx.serialization.json.JsonObject

/** The /api/auth endpoints, as in mdm_frontend's api/auth.ts. */
class AuthApi(private val client: ApiClient) {

    /** Every failure (unknown email, wrong password, inactive user, deleted organization) is the same 401. */
    suspend fun login(email: String, password: String): LoginResponse =
        client.post("/api/auth/login", null, client.json.encodeToString(LoginRequest.serializer(), LoginRequest(email, password)))

    /** Ends this session on the server. */
    suspend fun logout(token: String) {
        client.post<JsonObject>("/api/auth/logout", token)
    }

    suspend fun me(token: String): Me = client.get<MeResponse>("/api/auth/me", token).user
}
