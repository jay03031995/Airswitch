package app.airswitch.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.airswitch.ui.AirSwitchViewModel
import app.airswitch.ui.screens.AudioScreen
import app.airswitch.ui.screens.DashboardScreen
import app.airswitch.ui.screens.DevicesScreen
import app.airswitch.ui.screens.NotificationsScreen
import app.airswitch.ui.screens.PermissionsScreen
import app.airswitch.ui.screens.RulesScreen
import app.airswitch.ui.screens.SettingsScreen
import app.airswitch.ui.theme.AirColors

object Routes {
    const val DASHBOARD = "dashboard"
    const val DEVICES = "devices"
    const val AUDIO = "audio"
    const val RULES = "rules"
    const val SETTINGS = "settings"
    const val NOTIFICATIONS = "notifications"
    const val PERMISSIONS = "permissions"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.DASHBOARD, "Home", Icons.Rounded.Home),
    Tab(Routes.DEVICES, "Devices", Icons.Rounded.Headphones),
    Tab(Routes.AUDIO, "Audio", Icons.Rounded.GraphicEq),
    Tab(Routes.RULES, "Rules", Icons.Rounded.Tune),
    Tab(Routes.SETTINGS, "Settings", Icons.Rounded.Settings),
)

@Composable
fun AirSwitchRoot(vm: AirSwitchViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }

    if (!state.settings.loaded) {
        Box(Modifier.fillMaxSize())
        return
    }
    if (!state.settings.onboarded) {
        PermissionsScreen(vm = vm, welcome = true, onBack = null)
        return
    }

    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route

    fun go(route: String) {
        nav.navigate(route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = AirColors.Background,
        bottomBar = {
            NavigationBar(containerColor = AirColors.Surface, tonalElevation = androidx.compose.ui.unit.Dp(0f)) {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = current == tab.route,
                        onClick = { go(tab.route) },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = AirColors.ElectricBlue,
                            selectedTextColor = AirColors.TextPrimary,
                            indicatorColor = AirColors.ElectricBlue.copy(alpha = 0.14f),
                            unselectedIconColor = AirColors.TextMuted,
                            unselectedTextColor = AirColors.TextMuted,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Routes.DASHBOARD, modifier = Modifier.padding(padding).consumeWindowInsets(padding)) {
            composable(Routes.DASHBOARD) { DashboardScreen(vm, navigate = { go(it) }, open = { nav.navigate(it) }) }
            composable(Routes.DEVICES) { DevicesScreen(vm) }
            composable(Routes.AUDIO) { AudioScreen(vm) }
            composable(Routes.RULES) { RulesScreen(vm) }
            composable(Routes.SETTINGS) { SettingsScreen(vm, open = { nav.navigate(it) }) }
            composable(Routes.NOTIFICATIONS) { NotificationsScreen(vm, onBack = { nav.popBackStack() }) }
            composable(Routes.PERMISSIONS) { PermissionsScreen(vm, welcome = false, onBack = { nav.popBackStack() }) }
        }
    }
}

