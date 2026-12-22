package com.example.admandroidmanager.ui.devices

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.admandroidmanager.R
import com.example.admandroidmanager.data.api.Device
import com.example.admandroidmanager.data.api.Organization
import com.example.admandroidmanager.ui.components.ErrorAlert
import com.example.admandroidmanager.ui.components.StatusBadge

/**
 * The device list: search by name (on the server), the organization filter for root admins, and pull to refresh.
 * Tapping a device opens it ([onOpen] with its id).
 */
@Composable
fun DevicesScreen(vm: DevicesViewModel, onOpen: (deviceId: String) -> Unit) {
    // Coming back from a device's page: its lock state may have changed there.
    LaunchedEffect(Unit) { if (vm.loaded) vm.refreshQuietly() }
    val focusManager = LocalFocusManager.current
    // A new search or filter starts at the top. Without this the keyed list would stay on
    // whichever device was first on screen, hiding the ones above it.
    val listState = rememberSaveable(vm.resultQuery, vm.resultFilter, saver = LazyListState.Saver) {
        LazyListState()
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = vm.query,
                onValueChange = vm::search,
                placeholder = { Text("Search by name") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                trailingIcon = {
                    if (vm.query.isNotEmpty()) {
                        TextButton(onClick = {
                            vm.search("")
                            vm.refresh()
                        }) { Text("Clear") }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onSearch = {
                    focusManager.clearFocus()
                    vm.refresh() // don't wait for the typing pause
                }),
                modifier = Modifier.fillMaxWidth(),
            )
            if (vm.isRootView) {
                OrganizationFilter(vm.organizationFilter, vm.organizations, vm::filterByOrganization)
            }
            vm.error?.let { ErrorAlert(it) }
            if (vm.loaded) {
                Text(
                    countText(vm.devices.size, vm.total),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        PullToRefreshBox(
            isRefreshing = vm.loading && vm.loaded,
            onRefresh = vm::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 16.dp)) {
                when {
                    !vm.loaded && vm.loading -> item { Empty("Loading devices…") }
                    !vm.loaded -> item { Empty("Pull down to try again.") } // first load failed
                    vm.devices.isEmpty() -> item { Empty(vm.emptyText) }
                    else -> items(vm.devices, key = { it.deviceId }) { device ->
                        DeviceRow(device, onClick = { onOpen(device.deviceId) })
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

/** "12 devices", or "Showing 50 of 120 devices" when the backend sent only the first page. */
private fun countText(shown: Int, total: Int): String {
    val devices = if (total == 1) "1 device" else "$total devices"
    return if (shown < total) "Showing $shown of $devices" else devices
}

@Composable
private fun Empty(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 32.dp),
    )
}

/** One device: its name with the lock chip beside it, and the description under both. */
@Composable
private fun DeviceRow(device: Device, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                device.label,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            device.lockInfo()?.badge()?.let { (label, tone) -> StatusBadge(label, tone) }
        }
        device.description?.trim()?.ifEmpty { null }?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrganizationFilter(selected: String, organizations: List<Organization>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val options = listOf("" to "All organizations", "none" to "Unassigned") +
        organizations.map { it.organizationId to it.displayName }

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = options.firstOrNull { it.first == selected }?.second ?: selected,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text("Organization") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (id, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        expanded = false
                        onSelect(id)
                    },
                )
            }
        }
    }
}
