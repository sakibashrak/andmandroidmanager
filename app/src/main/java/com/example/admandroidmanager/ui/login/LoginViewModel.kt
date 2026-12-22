package com.example.admandroidmanager.ui.login

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.admandroidmanager.data.api.ApiException
import com.example.admandroidmanager.data.api.ErrorInfo
import com.example.admandroidmanager.data.api.errorInfo
import com.example.admandroidmanager.data.session.SessionRepository
import kotlinx.coroutines.launch

/** The login form's state. A ViewModel, so a login in flight survives rotation. */
class LoginViewModel(private val session: SessionRepository) : ViewModel() {
    var email by mutableStateOf("")
    var password by mutableStateOf("")

    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<ErrorInfo?>(null)
        private set

    /** Counts failed logins; the screen moves focus back to the password each time it changes. */
    var failures by mutableIntStateOf(0)
        private set

    fun submit() {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                session.login(email, password)
                // This ViewModel outlives the form: start empty after a logout, like the web form.
                email = ""
                password = ""
            } catch (e: ApiException) {
                // The server gives the same 401 for every reason, so this can't say which.
                error = e.errorInfo(mapOf(401 to "Wrong email or password, or the account is deactivated."))
                password = ""
                failures++
            } finally {
                busy = false
            }
        }
    }
}
