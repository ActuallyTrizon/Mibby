package com.trizon.mibby.ui

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.trizon.mibby.R
import com.trizon.mibby.audio.AudioEngineService
import com.trizon.mibby.audio.AudioOutputInfo
import com.trizon.mibby.audio.EngineState
import com.trizon.mibby.audio.EqInfo
import com.trizon.mibby.data.AccentColor
import com.trizon.mibby.data.MibbySettings
import com.trizon.mibby.data.SettingsRepository
import com.trizon.mibby.data.ThemeMode
import com.trizon.mibby.ui.theme.MibbyTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private const val ROUTE_HOME = "home"
private const val ROUTE_SETTINGS = "settings"

@Composable
fun MibbyApp() {
    val context = LocalContext.current.applicationContext
    val repository = remember(context) { SettingsRepository(context) }
    val scope = rememberCoroutineScope()
    val service = bindAudioEngine()
    val fallbackDevice = remember { MutableStateFlow(AudioOutputInfo()) }
    val fallbackEngineState = remember { MutableStateFlow(EngineState()) }
    val fallbackEqInfo = remember { MutableStateFlow<EqInfo?>(null) }

    // Use the stored settings as the only source. Do not emit defaults first.
    val storedSettings by repository.settings.collectAsStateWithLifecycle(initialValue = null)
    val deviceInfo by (service?.deviceInfo ?: fallbackDevice).collectAsStateWithLifecycle()
    val engineState by (service?.engineState ?: fallbackEngineState).collectAsStateWithLifecycle()
    val eqInfo by (service?.eqInfo ?: fallbackEqInfo).collectAsStateWithLifecycle()

    val settings = storedSettings ?: return
    val updateSettings: ((MibbySettings) -> MibbySettings) -> Unit = { transform ->
        scope.launch {
            repository.update(transform)
        }
    }

    // If the stored master flag is on but the engine is not running (cold
    // launch, restore, or a service teardown), start it once from the activity.
    var autoStartChecked by remember { mutableStateOf(false) }
    LaunchedEffect(settings.masterEnabled) {
        if (!autoStartChecked) {
            autoStartChecked = true
            if (settings.masterEnabled) {
                AudioEngineService.start(context)
            }
        }
    }

    val themeMode = ThemeMode.fromName(settings.themeMode)
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val view = LocalView.current
    val activity = LocalContext.current as? Activity
    SideEffect {
        val window = (view.context as? Activity ?: activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MibbyTheme(
        themeMode = themeMode,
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
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.Home,
                                contentDescription = null,
                            )
                        },
                        label = { Text(stringResource(R.string.nav_home)) },
                    )
                    NavigationBarItem(
                        selected = currentRoute == ROUTE_SETTINGS,
                        onClick = {
                            navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true }
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = null,
                            )
                        },
                        label = { Text(stringResource(R.string.nav_settings)) },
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
