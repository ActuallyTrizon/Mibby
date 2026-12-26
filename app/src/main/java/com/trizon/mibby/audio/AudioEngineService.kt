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

data class EngineState(
    val running: Boolean = false,
    val activeEffects: List<String> = emptyList(),
    val unavailableEffects: List<String> = emptyList(),
    val unavailableReasons: Map<String, String> = emptyMap(),
    val error: String? = null,
)

class AudioEngineService : Service() {

    inner class LocalBinder : Binder() {
        fun getService(): AudioEngineService = this@AudioEngineService
    }

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var repository: SettingsRepository
    private lateinit var effectManager: AudioEffectManager
    private lateinit var deviceMonitor: AudioDeviceMonitor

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
        effectManager = AudioEffectManager()
        _eqInfo.value = effectManager.equalizerInfo
        _engineState.value = EngineState(
            unavailableEffects = effectManager.unavailableEffects,
            unavailableReasons = effectManager.unavailableReasons,
        )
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
                    applyAndNotify(settings.value)
                }
            }
        }

        serviceScope.launch {
            settings.collect { current ->
                if (isForeground) {
                    applyAndNotify(current)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopEngine()
            ACTION_START -> startEngine()
            else -> {
                serviceScope.launch {
                    val current = repository.settings.first()
                    if (current.masterEnabled) {
                        startEngine()
                    } else {
                        stopSelf()
                    }
                }
            }
        }
        return if (isForeground) START_STICKY else START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!settings.value.masterEnabled) {
            stopEngine()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        deviceMonitor.stop()
        effectManager.release()
        isForeground = false
        super.onDestroy()
    }

    private fun startEngine() {
        isForeground = true
        val notification = buildNotification("Audio engine is starting")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        serviceScope.launch {
            repository.update { it.copy(masterEnabled = true) }
            applyAndNotify(repository.settings.first())
        }
    }

    fun updateSettings(transform: (MibbySettings) -> MibbySettings) {
        serviceScope.launch {
            repository.update(transform)
        }
    }

    private fun stopEngine() {
        isForeground = false
        effectManager.disableAll()
        _engineState.value = EngineState(
            running = false,
            unavailableEffects = effectManager.unavailableEffects,
            unavailableReasons = effectManager.unavailableReasons,
        )
        stopForeground(STOP_FOREGROUND_REMOVE)
        serviceScope.launch {
            repository.update { it.copy(masterEnabled = false) }
            stopSelf()
        }
    }

    private fun applyAndNotify(current: MibbySettings) {
        val result = effectManager.apply(current)
        _engineState.value = EngineState(
            running = true,
            activeEffects = result.activeEffects,
            unavailableEffects = result.unavailableEffects,
            unavailableReasons = result.unavailableReasons,
            error = result.error,
        )
        val summary = when {
            result.activeEffects.isEmpty() -> "Engine running - no effects active"
            else -> "Engine running - ${result.activeEffects.joinToString(", ")}"
        }
        val notification = buildNotification(summary)
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Audio engine",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Keeps Mibby audio effects running in the background"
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
            Intent(this, MainActivity::class.java),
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
            .addAction(0, "Turn off", stopIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "com.trizon.mibby.action.START_ENGINE"
        const val ACTION_STOP = "com.trizon.mibby.action.STOP_ENGINE"
        const val CHANNEL_ID = "mibby_audio_engine"
        const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, AudioEngineService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, AudioEngineService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}
