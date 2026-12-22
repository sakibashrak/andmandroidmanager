package com.example.admandroidmanager.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.admandroidmanager.data.api.Me
import com.example.admandroidmanager.data.api.Permissions

private val PERMISSION_LABELS: List<Pair<String, (Permissions) -> Boolean>> = listOf(
    "View devices" to Permissions::viewDevices,
    "Ping devices" to Permissions::pingDevices,
    "Lock devices" to Permissions::lockDevices,
    "Unlock devices" to Permissions::unlockDevices,
    "Manage users" to Permissions::manageUsers,
    "Manage organizations" to Permissions::manageOrganizations,
    "Manage policies" to Permissions::managePolicies,
    "Assign devices to organizations" to Permissions::assignDevices,
    "View API logs" to Permissions::viewApiLogs,
)

/**
 * Who is logged in and what they may do: the top half of the web AccountView.vue.
 * For now it is the signed-in screen; step 6 of ANDROID_ADMIN_PLAN.md adds change password.
 */
@Composable
fun AccountScreen(user: Me) {
    val granted = PERMISSION_LABELS.filter { (_, has) -> has(user.permissions) }.map { it.first }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Your account", style = MaterialTheme.typography.headlineSmall)
        Field("Email", user.email)
        Field("Name", user.name ?: "—")
        Field("Organization", if (user.isRootAdmin) "None (root admin)" else user.organization?.name ?: "—")
        Field("Policy", if (user.isRootAdmin) "None needed" else user.policy?.name ?: "No policy")
        Field(
            "Can",
            if (granted.isEmpty()) "Nothing yet. Ask your organization admin to assign you a policy."
            else granted.joinToString("\n") { "• $it" },
        )
    }
}

@Composable
private fun Field(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
