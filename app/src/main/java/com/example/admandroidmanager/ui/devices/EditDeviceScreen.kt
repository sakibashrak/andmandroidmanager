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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.admandroidmanager.data.api.Device
import kotlinx.coroutines.launch

private const val NAME_MAX_LENGTH = 100
private const val DESCRIPTION_MAX_LENGTH = 500 // as on the web

/**
 * Edit a device's name and description. [onDone] runs once the backend saved them; on failure
 * the screen stays, with the text kept, and a toast says what went wrong.
 */
@Composable
fun EditDeviceScreen(vm: DeviceViewModel, onDone: () -> Unit) {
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
        } else {
            EditForm(vm, device, onDone)
        }
    }
}

@Composable
private fun EditForm(vm: DeviceViewModel, device: Device, onDone: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(device.name.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(device.description.orEmpty()) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(NAME_MAX_LENGTH) },
        label = { Text("Name") },
        supportingText = if (name.isBlank()) {
            { Text("Empty: the device ID is shown instead.") }
        } else null,
        singleLine = true,
        enabled = !vm.saving,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
    )

    OutlinedTextField(
        value = description,
        onValueChange = { description = it.take(DESCRIPTION_MAX_LENGTH) },
        label = { Text("Description") },
        placeholder = { Text("e.g. Front desk tablet") },
        supportingText = { Text("${description.length}/$DESCRIPTION_MAX_LENGTH") },
        minLines = 3,
        enabled = !vm.saving,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth(),
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        TextButton(onClick = onDone, enabled = !vm.saving) { Text("Cancel") }
        Button(
            onClick = {
                focusManager.clearFocus() // close the keyboard so the result toast is visible
                scope.launch { if (vm.save(name, description)) onDone() }
            },
            enabled = !vm.saving && device.changes(name, description).isNotEmpty(),
        ) {
            if (vm.saving) {
                CircularProgressIndicator(
                    Modifier.padding(end = 8.dp).size(16.dp),
                    strokeWidth = 2.dp,
                    color = LocalContentColor.current, // the disabled button's colour while saving
                )
            }
            Text("Save")
        }
    }
}
