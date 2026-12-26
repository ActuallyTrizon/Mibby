package com.trizon.mibby.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.trizon.mibby.audio.AudioEngineService
import com.trizon.mibby.audio.AudioOutputInfo
import com.trizon.mibby.audio.EngineState
import com.trizon.mibby.audio.EqInfo
import com.trizon.mibby.data.AccentColor
import com.trizon.mibby.data.MibbySettings
import com.trizon.mibby.data.ThemeMode
import com.trizon.mibby.ui.theme.MibbyTheme
import kotlinx.coroutines.flow.MutableStateFlow

private const val ROUTE_HOME = "home"
private const val ROUTE_SETTINGS = "settings"

@Composable
fun MibbyApp() {
    val service = bindAudioEngine()
    val fallbackSettings = remember { MutableStateFlow(MibbySettings()) }
    val fallbackDevice = remember { MutableStateFlow(AudioOutputInfo()) }
    val fallbackEngineState = remember { MutableStateFlow(EngineState()) }
    val fallbackEqInfo = remember { MutableStateFlow<EqInfo?>(null) }

    val settings by (service?.settings ?: fallbackSettings).collectAsStateWithLifecycle()
    val deviceInfo by (service?.deviceInfo ?: fallbackDevice).collectAsStateWithLifecycle()
    val engineState by (service?.engineState ?: fallbackEngineState).collectAsStateWithLifecycle()
    val eqInfo by (service?.eqInfo ?: fallbackEqInfo).collectAsStateWithLifecycle()

    val context = LocalContext.current
    val updateSettings: ((MibbySettings) -> MibbySettings) -> Unit = { transform ->
        service?.updateSettings(transform)
    }

    MibbyTheme(
        themeMode = ThemeMode.fromName(settings.themeMode),
        dynamicColor = settings.dynamicColor,
        accentColor = AccentColor.fromName(settings.accentColor),
    ) {
        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route ?: ROUTE_HOME

        Scaffold(
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == ROUTE_HOME,
                        onClick = { navController.navigate(ROUTE_HOME) { launchSingleTop = true } },
                        icon = { Text("♫") },
                        label = { Text("Home") },
                    )
                    NavigationBarItem(
                        selected = currentRoute == ROUTE_SETTINGS,
                        onClick = { navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true } },
                        icon = { Text("⚙") },
                        label = { Text("Settings") },
                    )
                }
            },
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = ROUTE_HOME,
                modifier = Modifier.padding(innerPadding),
            ) {
                composable(ROUTE_HOME) {
                    HomeScreen(
                        settings = settings,
                        engineState = engineState,
                        deviceInfo = deviceInfo,
                        eqInfo = eqInfo,
                        onUpdateSettings = updateSettings,
                        onStartEngine = { AudioEngineService.start(context) },
                        onStopEngine = { AudioEngineService.stop(context) },
                    )
                }
                composable(ROUTE_SETTINGS) {
                    SettingsScreen(
                        settings = settings,
                        deviceInfo = deviceInfo,
                        onUpdateSettings = updateSettings,
                    )
                }
            }
        }
    }
}

@Composable
private fun bindAudioEngine(): AudioEngineService? {
    val context = LocalContext.current.applicationContext
    var service by remember { mutableStateOf<AudioEngineService?>(null) }

    DisposableEffect(context) {
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                service = (binder as? AudioEngineService.LocalBinder)?.getService()
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                service = null
            }
        }
        val bound = try {
            context.bindService(
                Intent(context, AudioEngineService::class.java),
                connection,
                Context.BIND_AUTO_CREATE,
            )
        } catch (_: Exception) {
            false
        }
        onDispose {
            if (bound) {
                try {
                    context.unbindService(connection)
                } catch (_: Exception) {
                    // Already unbound.
                }
            }
            service = null
        }
    }
    return service
}
