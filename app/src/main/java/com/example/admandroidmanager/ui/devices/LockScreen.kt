package com.example.admandroidmanager.ui.devices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private const val DEFAULT_MESSAGE = "Your device has been locked by your administrator."
private const val MAX_LENGTH = 500 // the server's limit

/**
 * Lock one device, like the web's LockDialog.vue: its name, then the message the device shows
 * while locked. [onDone] runs once the backend accepted the lock; on failure the screen stays,
 * with the message kept, and a toast says what went wrong.
 */
@Composable
fun LockScreen(vm: DeviceViewModel, onDone: () -> Unit) {
    var message by rememberSaveable { mutableStateOf(DEFAULT_MESSAGE) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val device = vm.device

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (device == null) {
            Text(
                if (vm.loading) "Loading device…" else "This device couldn't be loaded.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }

        Text(device.label, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })

        OutlinedTextField(
            value = message,
            onValueChange = { message = it.take(MAX_LENGTH) },
            label = { Text("Lock screen message") },
            supportingText = {
                Row {
                    Text(
                        if (message.isBlank()) "Empty: the device locks without a message." else "Shown on the device while it is locked.",
                        modifier = Modifier.weight(1f),
                    )
                    Text("${message.length}/$MAX_LENGTH")
                }
            },
            minLines = 3,
            enabled = !vm.busy,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            TextButton(onClick = onDone, enabled = !vm.busy) { Text("Cancel") }
            Button(
                onClick = {
                    focusManager.clearFocus() // close the keyboard so the result toast is visible
                    scope.launch { if (vm.lock(message)) onDone() }
                },
                enabled = !vm.busy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                if (vm.busy) {
                    CircularProgressIndicator(
                        Modifier.padding(end = 8.dp).size(16.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current, // the disabled button's colour while sending
                    )
                }
                Text("Lock device")
            }
        }
    }
}
