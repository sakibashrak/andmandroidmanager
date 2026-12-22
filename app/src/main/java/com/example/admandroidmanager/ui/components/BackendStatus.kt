package com.example.admandroidmanager.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.admandroidmanager.data.api.ApiClient
import com.example.admandroidmanager.data.api.ApiException
import com.example.admandroidmanager.ui.theme.Tone

/**
 * The web header's "Backend online / offline" pill. It checks GET /api/health
 * once when shown; tap it to check again (handy when the phone changes network).
 */
@Composable
fun BackendStatus(api: ApiClient, modifier: Modifier = Modifier) {
    var online by remember { mutableStateOf<Boolean?>(null) } // null = checking
    var checks by remember { mutableIntStateOf(0) }

    LaunchedEffect(checks) {
        online = null
        online = try {
            api.health().ok
        } catch (_: ApiException) {
            false
        }
    }

    val (label, dot) = when (online) {
        null -> "Checking…" to MaterialTheme.colorScheme.outline
        true -> "Online" to Tone.Ok.color
        false -> "Offline" to Tone.Err.color
    }
    Surface(
        onClick = { checks++ },
        enabled = online != null,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.semantics {
            contentDescription = when (online) {
                null -> "Checking backend"
                true -> "Backend online. Tap to check again."
                false -> "Backend offline. Tap to check again."
            }
        },
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(dot, CircleShape))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}
