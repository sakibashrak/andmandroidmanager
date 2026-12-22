package com.example.admandroidmanager.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * Short messages for the user, like the web's useToasts.ts: "LOCK sent to Pixel 1".
 * App-wide, so a message still shows when the screen that sent it has closed.
 */
class Toasts {
    private val queue = Channel<Toast>(Channel.BUFFERED)
    val messages: Flow<Toast> = queue.receiveAsFlow()

    fun ok(text: String) = queue.trySend(Toast(text, error = false))
    fun error(text: String) = queue.trySend(Toast(text, error = true))
}

data class Toast(
    override val message: String,
    val error: Boolean,
) : SnackbarVisuals {
    override val actionLabel: String? get() = null
    override val withDismissAction: Boolean get() = error // errors stay longer, so let them be closed
    override val duration: SnackbarDuration get() = if (error) SnackbarDuration.Long else SnackbarDuration.Short
}

/** Shows [toasts] one after another; errors in the error colours. */
@Composable
fun ToastHost(toasts: Toasts, state: SnackbarHostState, modifier: Modifier = Modifier) {
    LaunchedEffect(toasts) {
        toasts.messages.collect { state.showSnackbar(it) }
    }
    SnackbarHost(state, modifier) { data ->
        if ((data.visuals as? Toast)?.error == true) {
            Snackbar(
                data,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                dismissActionContentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        } else {
            Snackbar(data)
        }
    }
}
