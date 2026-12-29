package com.example.admandroidmanager.ui.devices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.admandroidmanager.data.api.Device
import com.example.admandroidmanager.ui.components.ErrorAlert
import com.example.admandroidmanager.ui.components.StatusBadge

/**
 * One device: its name and description (with Edit beside them for admins, [onEdit]), when the device was added
 * (with Check status beside it), how the last status check went, the lock state and lock screen message, then the
 * Lock and Unlock buttons the user's policy allows. Lock opens the lock screen ([onLock]).
 */
@Composable
fun DeviceScreen(vm: DeviceViewModel, onLock: () -> Unit, onEdit: () -> Unit) {
    var confirmUnlock by rememberSaveable { mutableStateOf(false) }
    val device = vm.device

    PullToRefreshBox(isRefreshing = vm.loading && device != null, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when {
                vm.notFound -> NotFound(vm)
                device == null -> {
                    vm.error?.let { ErrorAlert(it) }
                    Muted(if (vm.loading) "Loading device…" else "Pull down to try again.")
                }
                else -> {
                    vm.error?.let { ErrorAlert(it) } // a refresh failed; the device shown is the last one loaded
                    Header(device, onEdit = if (vm.canEdit) onEdit else null)
                    Section("Device added to system") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(fullTime(device.createdAt), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            if (vm.canPing) {
                                OutlinedButton(onClick = vm::ping, enabled = !vm.busy) { Text("Check status") }
                            }
                        }
                    }
                    device.pingInfo()?.let { PingSection(it) }
                    val lock = device.lockInfo()
                    lock?.let { LockSection(it) }
                    // What a lock asked the device to show; an unlock replaces it, so it's gone then.
                    lock?.message?.let { message ->
                        Section("Lock screen message") { Text(message, style = MaterialTheme.typography.bodyLarge) }
                    }
                    if (vm.canLock || vm.canUnlock) {
                        HorizontalDivider()
                        CommandButtons(vm, onLock = onLock, onUnlock = { confirmUnlock = true })
                    }
                }
            }
        }
    }

    if (confirmUnlock && device != null) {
        AlertDialog(
            onDismissRequest = { confirmUnlock = false },
            title = { Text("Unlock ${device.label}?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmUnlock = false
                    vm.unlock()
                }) { Text("Unlock") }
            },
            dismissButton = { TextButton(onClick = { confirmUnlock = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun NotFound(vm: DeviceViewModel) {
    Text("Device not found", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
    vm.error?.let { ErrorAlert(it) }
    Muted("No device with ID ${vm.deviceId} exists, or it belongs to another organization.")
}

@Composable
private fun Header(device: Device, onEdit: (() -> Unit)?) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(device.label, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            device.description?.trim()?.ifEmpty { null }?.let {
                Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (onEdit != null) OutlinedButton(onClick = onEdit) { Text("Edit") }
    }
}

/** Lock (red, like the web's danger button) and Unlock. Both wait while a command is on its way. */
@Composable
private fun CommandButtons(vm: DeviceViewModel, onLock: () -> Unit, onUnlock: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (vm.canLock) {
                Button(
                    onClick = onLock,
                    enabled = !vm.busy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.weight(1f),
                ) { Text("Lock") }
            }
            if (vm.canUnlock) {
                OutlinedButton(onClick = onUnlock, enabled = !vm.busy, modifier = Modifier.weight(1f)) { Text("Unlock") }
            }
        }
        if (vm.busy) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Muted("Sending request…")
            }
        }
    }
}

/** The latest status check: its badge, and when its latest step happened. */
@Composable
private fun PingSection(info: PingInfo) {
    Section("Last status check") {
        val (label, tone) = info.badge()
        StatusBadge(label, tone)
        info.time?.let { Muted(fullTime(it)) }
    }
}

/** The latest lock or unlock: its badge, coloured by how far the command got. */
@Composable
private fun LockSection(info: LockInfo) {
    Section("Lock state") {
        val (label, tone) = info.badge()
        StatusBadge(label, tone)
    }
}

/** A titled block under a divider. */
@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider()
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        content()
    }
}

@Composable
private fun Muted(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
