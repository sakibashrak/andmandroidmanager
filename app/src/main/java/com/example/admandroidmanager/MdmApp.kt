package com.example.admandroidmanager

import android.app.Application
import com.example.admandroidmanager.data.api.ApiClient
import com.example.admandroidmanager.data.api.AuthApi
import com.example.admandroidmanager.data.api.DevicesApi
import com.example.admandroidmanager.data.api.OrganizationsApi
import com.example.admandroidmanager.data.session.SessionRepository
import com.example.admandroidmanager.data.session.SessionStore
import com.example.admandroidmanager.ui.components.Toasts
import com.example.admandroidmanager.ui.devices.Commands
import kotlinx.coroutines.MainScope

/** Creates the app-wide objects once. Screens get them from here (no DI framework). */
class MdmApp : Application() {
    /** Lives as long as the process: for work that must outlast a screen, like the logout call. */
    private val appScope = MainScope()

    val api by lazy { ApiClient(BuildConfig.API_BASE_URL, BuildConfig.API_KEY, BuildConfig.API_SECRET) }

    val session by lazy { SessionRepository(SessionStore(this), AuthApi(api), appScope) }

    val devicesApi by lazy { DevicesApi(api) }

    val organizationsApi by lazy { OrganizationsApi(api) }

    val toasts by lazy { Toasts() }

    val commands by lazy { Commands(session, devicesApi, toasts, appScope) }
}
