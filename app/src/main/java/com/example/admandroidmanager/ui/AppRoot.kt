package com.example.admandroidmanager.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.admandroidmanager.MdmApp
import com.example.admandroidmanager.data.api.ErrorInfo
import com.example.admandroidmanager.data.session.SessionState
import com.example.admandroidmanager.ui.components.BackendStatus
import com.example.admandroidmanager.ui.components.ErrorAlert
import com.example.admandroidmanager.ui.login.LoginScreen

/** Whichever screen the session calls for, like the branches of mdm_frontend's App.vue. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(app: MdmApp) {
    val state by app.session.state.collectAsStateWithLifecycle()

    val s = state
    if (s is SessionState.LoggedIn) {
        MainShell(app, s.user)
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("MDM Admin") },
                actions = { BackendStatus(app.api, Modifier.padding(end = 8.dp)) },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
        ) {
            when (s) {
                is SessionState.LoggedOut -> LoginScreen(app.session, s.reason)
                SessionState.Restoring -> Loading("Loading your account…")
                is SessionState.RestoreFailed -> RestoreFailed(s.error, app.session::restore, app.session::logout)
                is SessionState.LoggedIn -> Unit // handled above
            }
        }
    }
}

@Composable
private fun Loading(label: String) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A stored session that couldn't be checked: the backend is down, or answered with an error other than 401. */
@Composable
private fun RestoreFailed(error: ErrorInfo, onRetry: () -> Unit, onLogout: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Couldn't load your account", style = MaterialTheme.typography.headlineSmall)
            ErrorAlert(error)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onRetry) { Text("Try again") }
                TextButton(onClick = onLogout) { Text("Log out") }
            }
        }
    }
}
