package com.example.admandroidmanager.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.admandroidmanager.MdmApp
import com.example.admandroidmanager.R
import com.example.admandroidmanager.data.api.Me
import com.example.admandroidmanager.data.api.Permissions
import com.example.admandroidmanager.ui.account.AccountScreen
import com.example.admandroidmanager.ui.components.BackendStatus
import com.example.admandroidmanager.ui.components.ToastHost
import com.example.admandroidmanager.ui.devices.DeviceScreen
import com.example.admandroidmanager.ui.devices.DeviceViewModel
import com.example.admandroidmanager.ui.devices.DevicesScreen
import com.example.admandroidmanager.ui.devices.DevicesViewModel
import com.example.admandroidmanager.ui.devices.EditDeviceScreen
import com.example.admandroidmanager.ui.devices.LockScreen
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
object DevicesRoute

@Serializable
object AccountRoute

/** One device's page, opened from the list. */
@Serializable
data class DeviceRoute(val deviceId: String)

/** Lock a device with a message, opened from its page. */
@Serializable
data class LockRoute(val deviceId: String)

/** Edit a device's name and description, opened from its page. */
@Serializable
data class EditDeviceRoute(val deviceId: String)

/**
 * The pages a user may open, like the web header's nav. Hiding a page only
 * spares the user a 403: the server enforces the same rules.
 * Users, Organizations, Policies and API logs come in later steps.
 */
private enum class Page(val label: String, val route: Any, val allowed: (Permissions) -> Boolean) {
    Devices("Devices", DevicesRoute, { it.viewDevices }),
    Account("Account", AccountRoute, { true }),
}

/** The signed-in app: a drawer with the user's pages, the top bar, and the current page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainShell(app: MdmApp, user: Me) {
    val nav = rememberNavController()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val pages = Page.entries.filter { it.allowed(user.permissions) }
    val entry by nav.currentBackStackEntryAsState()
    val current = pages.firstOrNull { entry?.destination?.hasRoute(it.route::class) == true }
    // A page opened from another one: the top bar gets a back arrow instead of the menu.
    val subTitle = when {
        current != null -> null
        entry?.destination?.hasRoute<DeviceRoute>() == true -> "Device"
        entry?.destination?.hasRoute<LockRoute>() == true -> "Lock device"
        entry?.destination?.hasRoute<EditDeviceRoute>() == true -> "Edit device"
        else -> null
    }
    val snackbar = remember { SnackbarHostState() }

    // Back closes the open drawer instead of leaving the app.
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }

    fun open(page: Page) {
        scope.launch { drawer.close() }
        nav.navigate(page.route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = subTitle == null || drawer.isOpen,
        drawerContent = {
            ModalDrawerSheet {
                Column(Modifier.padding(horizontal = 28.dp, vertical = 20.dp)) {
                    Text(user.label, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (user.isRootAdmin) "Root admin" else user.organization?.name.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                pages.forEach { page ->
                    NavigationDrawerItem(
                        label = { Text(page.label) },
                        selected = page == current,
                        onClick = { open(page) },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )
                }
                Spacer(Modifier.weight(1f))
                HorizontalDivider()
                NavigationDrawerItem(
                    label = { Text("Log out") },
                    selected = false,
                    onClick = app.session::logout,
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).padding(vertical = 8.dp),
                )
            }
        },
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(current?.label ?: subTitle ?: "MDM Admin") },
                    navigationIcon = {
                        if (subTitle != null) {
                            IconButton(onClick = { nav.navigateUp() }) {
                                Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                            }
                        } else {
                            IconButton(onClick = { scope.launch { drawer.open() } }) {
                                Icon(painterResource(R.drawable.ic_menu), contentDescription = "Menu")
                            }
                        }
                    },
                    actions = { BackendStatus(app.api, Modifier.padding(end = 8.dp)) },
                )
            },
            snackbarHost = { ToastHost(app.toasts, snackbar) },
        ) { padding ->
            NavHost(
                navController = nav,
                // Someone whose policy can't view devices lands on their account page instead.
                startDestination = if (user.permissions.viewDevices) DevicesRoute else AccountRoute,
                modifier = Modifier
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .imePadding(),
            ) {
                composable<DevicesRoute> {
                    DevicesScreen(
                        viewModel { DevicesViewModel(app.session, app.devicesApi, app.organizationsApi, user) },
                        onOpen = { nav.navigate(DeviceRoute(it)) },
                    )
                }
                composable<DeviceRoute> { entry ->
                    val deviceId = entry.toRoute<DeviceRoute>().deviceId
                    DeviceScreen(
                        deviceViewModel(app, user, entry),
                        onLock = { nav.navigate(LockRoute(deviceId)) },
                        onEdit = { nav.navigate(EditDeviceRoute(deviceId)) },
                    )
                }
                composable<LockRoute> { entry ->
                    // Shares the device page's model, so the page shows the new lock state when this closes.
                    val parent = remember(entry) { nav.getBackStackEntry<DeviceRoute>() }
                    LockScreen(deviceViewModel(app, user, parent), onDone = { nav.popBackStack<LockRoute>(inclusive = true) })
                }
                composable<EditDeviceRoute> { entry ->
                    // Shares the device page's model, so the page shows the saved text when this closes.
                    val parent = remember(entry) { nav.getBackStackEntry<DeviceRoute>() }
                    EditDeviceScreen(
                        deviceViewModel(app, user, parent),
                        onDone = { nav.popBackStack<EditDeviceRoute>(inclusive = true) },
                    )
                }
                composable<AccountRoute> { AccountScreen(user) }
            }
        }
    }
}

/** The model of the device in [owner], a [DeviceRoute] back stack entry. */
@Composable
private fun deviceViewModel(app: MdmApp, user: Me, owner: NavBackStackEntry): DeviceViewModel =
    viewModel(viewModelStoreOwner = owner) {
        DeviceViewModel(
            app.session, app.devicesApi, app.commands, app.toasts, user,
            owner.toRoute<DeviceRoute>().deviceId,
        )
    }
