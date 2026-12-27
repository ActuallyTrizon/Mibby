package com.trizon.mibby.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.trizon.mibby.MainActivity
import com.trizon.mibby.R
import com.trizon.mibby.data.MibbySettings
import com.trizon.mibby.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class EngineState(
    val running: Boolean = false,
    val activeEffects: List<String> = emptyList(),
    val unavailableEffects: List<String> = emptyList(),
    val unavailableReasons: Map<String, String> = emptyMap(),
    val effectErrors: Map<String, String> = emptyMap(),
    val error: String? = null,
)

class AudioEngineService : Service() {

    inner class LocalBinder : Binder() {
        fun getService(): AudioEngineService = this@AudioEngineService
    }

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var repository: SettingsRepository
    private lateinit var deviceMonitor: AudioDeviceMonitor

    // Created on a background thread when the engine starts, not on bind.
    private var effects: AudioEffectManager? = null
    private var lastAppliedAudio: MibbySettings? = null
    private var isForeground = false

    lateinit var settings: StateFlow<MibbySettings>
        private set

    lateinit var deviceInfo: StateFlow<AudioOutputInfo>
        private set

    private val _engineState = MutableStateFlow(EngineState())
    val engineState: StateFlow<EngineState> = _engineState.asStateFlow()

    private val _eqInfo = MutableStateFlow<EqInfo?>(null)
    val eqInfo: StateFlow<EqInfo?> = _eqInfo.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        repository = SettingsRepository(applicationContext)
        deviceMonitor = AudioDeviceMonitor(applicationContext)
        deviceMonitor.start()

        deviceInfo = deviceMonitor.outputDevice
        settings = repository.settings.stateIn(
            serviceScope,
            SharingStarted.Eagerly,
            MibbySettings(),
        )

        serviceScope.launch {
            deviceInfo.drop(1).collect {
                if (isForeground) {
                    applyCurrent(force = true)
                }
            }
        }

        serviceScope.launch {
            settings.collect { _ ->
                if (isForeground) applyCurrent()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopEngine()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                startEngine()
                return if (isForeground) START_STICKY else START_NOT_STICKY
            }
            else -> {
                serviceScope.launch {
                    val current = repository.settings.first()
                    if (current.masterEnabled && !isForeground) {
                        startEngine()
                    } else if (!current.masterEnabled && !isForeground) {
                        stopSelf()
                    }
                }
                // Be safe: if the process dies before the stored flag is read,
                // a sticky restart lets the coroutine stop the service cleanly
                // when the master switch is off.
                return START_STICKY
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!settings.value.masterEnabled) {
            stopEngine()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        val wasRunning = isForeground
        isForeground = false
        serviceScope.cancel()
        deviceMonitor.stop()
        releaseEffects()
        if (wasRunning) {
            // Do not keep the stored master flag on after a system teardown.
            runBlocking {
                withTimeoutOrNull(1500) {
                    repository.update { it.copy(masterEnabled = false) }
                }
            }
        }
        super.onDestroy()
    }

    private fun startEngine() {
        if (isForeground) return
        val notification = buildNotification(getString(R.string.notification_starting))
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (error: Throwable) {
            isForeground = false
            _engineState.value = EngineState(error = serviceErrorReason(error))
            serviceScope.launch {
                repository.update { it.copy(masterEnabled = false) }
                stopSelf()
            }
            return
        }
        isForeground = true
        lastAppliedAudio = null
        _engineState.value = EngineState(running = true)
        serviceScope.launch {
            repository.update { it.copy(masterEnabled = true) }
            applyCurrent()
        }
    }

    private fun stopEngine() {
        isForeground = false
        lastAppliedAudio = null
        effects?.disableAll()
        releaseEffects()
        _engineState.value = EngineState(running = false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        serviceScope.launch {
            repository.update { it.copy(masterEnabled = false) }
            stopSelf()
        }
    }

    private fun releaseEffects() {
        effects?.release()
        effects = null
        _eqInfo.value = null
    }

    private suspend fun ensureEffects(): AudioEffectManager {
        effects?.let { return it }
        val channels = deviceInfo.value.channels.firstOrNull() ?: 2
        val manager = withContext(Dispatchers.IO) {
            AudioEffectManager(preferredChannelCount = channels)
        }
        manager.onStatusChanged = {
            serviceScope.launch { refreshStatus() }
        }
        effects = manager
        _eqInfo.value = manager.equalizerInfo
        return manager
    }

    private suspend fun applyCurrent(force: Boolean = false) {
        if (!isForeground) return
        val manager = ensureEffects()
        if (force) manager.retryUnavailable()
        val current = settings.value
        val audioOnly = current.audioOnly()
        if (!force && audioOnly == lastAppliedAudio) return
        lastAppliedAudio = audioOnly
        _eqInfo.value = manager.equalizerInfo
        val result = manager.apply(current)
        _engineState.value = EngineState(
            running = true,
            activeEffects = result.activeEffects,
            unavailableEffects = result.unavailableEffects,
            unavailableReasons = result.unavailableReasons,
            effectErrors = result.effectErrors,
        )
        updateNotification(result.activeEffects)
    }

    private fun refreshStatus() {
        if (!isForeground) return
        val manager = effects ?: return
        val active = manager.activeEffects(settings.value)
        _engineState.value = _engineState.value.copy(
            running = true,
            activeEffects = active,
            unavailableEffects = manager.unavailableEffects,
            unavailableReasons = manager.unavailableReasons,
            effectErrors = manager.effectErrors,
        )
        updateNotification(active)
    }

    private fun updateNotification(active: List<String>) {
        val summary = if (active.isEmpty()) {
            getString(R.string.notification_no_effects)
        } else {
            getString(R.string.notification_running, active.joinToString(", "))
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(summary))
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(summary: String): Notification {
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, AudioEngineService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_mibby)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentIntent)
            .addAction(
                R.drawable.ic_stat_mibby,
                getString(R.string.notification_turn_off),
                stopIntent,
            )
            .build()
    }

    private fun serviceErrorReason(error: Throwable): String =
        error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName

    private fun MibbySettings.audioOnly(): MibbySettings = copy(
        masterEnabled = false,
        dynamicColor = false,
        themeMode = "",
        accentColor = "",
    )

    companion object {
        const val ACTION_START = "com.trizon.mibby.action.START_ENGINE"
        const val ACTION_STOP = "com.trizon.mibby.action.STOP_ENGINE"
        const val CHANNEL_ID = "mibby_audio_engine"
        const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, AudioEngineService::class.java).setAction(ACTION_START)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Throwable) {
                // The caller has no foreground permission. The UI stays off.
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, AudioEngineService::class.java).setAction(ACTION_STOP)
            try {
                context.startService(intent)
            } catch (_: Throwable) {
                // A background caller cannot start the service. Fall back to a
                // plain stop; onDestroy writes the master flag back.
                try {
                    context.stopService(Intent(context, AudioEngineService::class.java))
                } catch (_: Throwable) {
                    // The service is already gone.
                }
            }
        }
    }
}
