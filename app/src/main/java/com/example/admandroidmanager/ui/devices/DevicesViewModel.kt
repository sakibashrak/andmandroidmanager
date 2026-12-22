package com.example.admandroidmanager.ui.devices

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.admandroidmanager.data.api.ApiException
import com.example.admandroidmanager.data.api.Device
import com.example.admandroidmanager.data.api.DevicesApi
import com.example.admandroidmanager.data.api.ErrorInfo
import com.example.admandroidmanager.data.api.Me
import com.example.admandroidmanager.data.api.Organization
import com.example.admandroidmanager.data.api.OrganizationsApi
import com.example.admandroidmanager.data.api.errorInfo
import com.example.admandroidmanager.data.session.SessionRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The device list, as in mdm_frontend's DevicesView.vue with useDevices.ts.
 * It loads once when the screen opens; [refresh] reloads it. Search runs on
 * the server (by name), shortly after the user stops typing.
 */
class DevicesViewModel(
    private val session: SessionRepository,
    private val devicesApi: DevicesApi,
    private val organizationsApi: OrganizationsApi,
    private val user: Me,
) : ViewModel() {
    /** Root admins see every organization's devices and can filter them by organization. */
    val isRootView = user.permissions.assignDevices

    var devices by mutableStateOf(emptyList<Device>())
        private set
    /** Every matching device; more than [devices] when the backend sent only the first page. */
    var total by mutableStateOf(0)
        private set
    var loading by mutableStateOf(false)
        private set
    /** At least one load succeeded. */
    var loaded by mutableStateOf(false)
        private set
    var error by mutableStateOf<ErrorInfo?>(null)
        private set

    /** What's in the search box. */
    var query by mutableStateOf("")
        private set
    /** The search and organization filter the shown [devices] answer. */
    var resultQuery by mutableStateOf("")
        private set
    var resultFilter by mutableStateOf("")
        private set
    private var searchJob: Job? = null

    /** "" for all, "none" for unassigned, or an organization id (root admins). */
    var organizationFilter by mutableStateOf("")
        private set
    /** For the filter (root admins); deleted ones included, since devices can still belong to them. */
    var organizations by mutableStateOf(emptyList<Organization>())
        private set

    private var seq = 0 // responses to an older request are ignored

    init {
        refresh()
        if (user.permissions.manageOrganizations) loadOrganizations()
    }

    /** Reload without the pull-to-refresh spinner, e.g. on coming back from a device's page. */
    fun refreshQuietly() = refresh(quiet = true)

    fun refresh() = refresh(quiet = false)

    private fun refresh(quiet: Boolean) {
        if (!user.permissions.viewDevices) return
        searchJob?.cancel() // this load already uses the current search text
        val id = ++seq
        val search = query.trim()
        val filter = organizationFilter
        if (!quiet) loading = true
        viewModelScope.launch {
            try {
                val page = session.authorized { devicesApi.list(it, search, filter.ifEmpty { null }) }
                if (id == seq) {
                    devices = page.devices
                    total = page.total ?: page.devices.size
                    resultQuery = search
                    resultFilter = filter
                    loaded = true
                    error = null
                }
            } catch (e: ApiException) {
                if (id == seq) error = e.errorInfo()
            } finally {
                if (id == seq) loading = false
            }
        }
    }

    fun filterByOrganization(organizationId: String) {
        if (organizationId == organizationFilter) return
        organizationFilter = organizationId
        refresh()
    }

    /** Search as the user types: ask the server once they pause. Extra spaces at the ends don't count. */
    fun search(text: String) {
        val changed = text.trim() != query.trim()
        query = text
        if (!changed) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(SEARCH_DELAY_MS)
            refresh()
        }
    }

    val emptyText: String
        get() = when {
            resultQuery.isNotEmpty() -> "No device names match “$resultQuery”."
            resultFilter == "none" -> "Every device is assigned to an organization."
            resultFilter.isNotEmpty() -> "No devices in this organization yet."
            isRootView -> "No devices registered yet."
            else -> "No devices in ${user.organization?.name ?: "your organization"} yet."
        }

    private fun loadOrganizations() {
        viewModelScope.launch {
            try {
                organizations = session.authorized { organizationsApi.list(it, includeDeleted = true) }
            } catch (_: ApiException) {
                // Not fatal: the filter then offers only "All organizations" and "Unassigned".
            }
        }
    }

    private companion object {
        /** How long typing has to pause before the search goes to the server. */
        const val SEARCH_DELAY_MS = 300L
    }
}
