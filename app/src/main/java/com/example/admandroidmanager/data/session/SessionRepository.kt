package com.example.admandroidmanager.data.session

import com.example.admandroidmanager.data.api.ApiException
import com.example.admandroidmanager.data.api.AuthApi
import com.example.admandroidmanager.data.api.ErrorInfo
import com.example.admandroidmanager.data.api.Me
import com.example.admandroidmanager.data.api.errorInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which screen the app shows; mirrors the branches of mdm_frontend's App.vue. */
sealed interface SessionState {
    /** Show the login form. [reason] says why the user is back there (e.g. the session ended), if anything. */
    data class LoggedOut(val reason: ErrorInfo? = null) : SessionState

    /** A stored session is being checked with GET /api/auth/me. */
    data object Restoring : SessionState

    /** The stored session couldn't be checked (backend unreachable, server error). It's kept for a retry. */
    data class RestoreFailed(val error: ErrorInfo) : SessionState

    data class LoggedIn(val user: Me) : SessionState
}

/**
 * The one session of the app: the Android twin of mdm_frontend's useSession.ts.
 * Only the token is stored; the user and their permissions are fetched from
 * /api/auth/me on every launch, so a changed policy shows on the next start.
 *
 * Call from the main thread. [scope] lives as long as the app, so a logout
 * call can finish after its screen is gone.
 */
class SessionRepository(
    private val store: SessionStore,
    private val auth: AuthApi,
    private val scope: CoroutineScope,
) {
    // One at a time and in order, so a logout's delete can't be overtaken by an earlier save.
    private val storeDispatcher = Dispatchers.IO.limitedParallelism(1)

    private var token: String? = null

    private val _state = MutableStateFlow<SessionState>(if (store.hasToken()) SessionState.Restoring else SessionState.LoggedOut())
    val state: StateFlow<SessionState> = _state.asStateFlow()

    init {
        if (_state.value == SessionState.Restoring) {
            scope.launch {
                token = withContext(storeDispatcher) { store.read() }
                check()
            }
        }
    }

    /** Try again to load the user for the stored token, after [SessionState.RestoreFailed]. */
    fun restore() {
        scope.launch { check() }
    }

    /** Throws [ApiException] on failure; a 401 means wrong email or password, or an inactive account. */
    suspend fun login(email: String, password: String) {
        val res = auth.login(email.trim(), password)
        token = res.token
        save(res.token)
        _state.value = SessionState.LoggedIn(res.user)
    }

    /**
     * Runs an API call with the session token, like the web's useApi.ts. A 401
     * ends the session (back to the login form, saying why) and is rethrown, so
     * the caller still sees the failure.
     */
    suspend fun <T> authorized(call: suspend (token: String) -> T): T {
        val t = token ?: throw ApiException(401, null, "Not logged in.")
        try {
            return call(t)
        } catch (e: ApiException) {
            if (e.status == 401 && token == t) clear(e.errorInfo()) // "Your session has ended. Log in again."
            throw e
        }
    }

    fun logout() {
        val t = token
        clear(null)
        if (t != null) {
            scope.launch {
                try {
                    auth.logout(t)
                } catch (_: ApiException) {
                    // already logged out locally either way
                }
            }
        }
    }

    /** A 401 logs out; any other failure keeps the token for a retry. */
    private suspend fun check() {
        val t = token ?: return clear(null)
        _state.value = SessionState.Restoring
        try {
            val me = auth.me(t)
            if (token == t) _state.value = SessionState.LoggedIn(me)
        } catch (e: ApiException) {
            if (token != t) return // logged out or in again meanwhile
            if (e.status == 401) clear(null) // expired while away: just show the login form
            else _state.value = SessionState.RestoreFailed(e.errorInfo())
        }
    }

    private fun clear(reason: ErrorInfo?) {
        token = null
        save(null)
        _state.value = SessionState.LoggedOut(reason)
    }

    private fun save(value: String?) {
        scope.launch(storeDispatcher) { store.write(value) }
    }
}
