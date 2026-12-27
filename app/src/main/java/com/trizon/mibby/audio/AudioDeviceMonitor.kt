package com.trizon.mibby.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.trizon.mibby.R
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor

data class AudioOutputInfo(
    val name: String = "No output device",
    val type: String = "Unknown",
    val id: Int = -1,
    val channels: List<Int> = emptyList(),
    val encodings: List<String> = emptyList(),
    val sampleRates: List<Int> = emptyList(),
)

class AudioDeviceMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = Executor { command -> mainHandler.post(command) }
    private var modeListener: Any? = null
    private var communicationDeviceListener: Any? = null

    private val _outputDevice = MutableStateFlow(readCurrentDevice())
    val outputDevice: StateFlow<AudioOutputInfo> = _outputDevice.asStateFlow()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>?) {
            refresh()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<AudioDeviceInfo>?) {
            refresh()
        }
    }

    fun start() {
        audioManager.registerAudioDeviceCallback(callback, mainHandler)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val listener = AudioManager.OnModeChangedListener { refresh() }
                audioManager.addOnModeChangedListener(mainExecutor, listener)
                modeListener = listener
            } catch (_: Throwable) {
                modeListener = null
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val listener = AudioManager.OnCommunicationDeviceChangedListener { refresh() }
                audioManager.addOnCommunicationDeviceChangedListener(mainExecutor, listener)
                communicationDeviceListener = listener
            } catch (_: Throwable) {
                communicationDeviceListener = null
            }
        }
        refresh()
    }

    fun stop() {
        try {
            audioManager.unregisterAudioDeviceCallback(callback)
        } catch (_: Exception) {
            // Already unregistered.
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = modeListener as? AudioManager.OnModeChangedListener
            if (listener != null) {
                try {
                    audioManager.removeOnModeChangedListener(listener)
                } catch (_: Throwable) {
                    // Already removed.
                }
            }
        }
        modeListener = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val listener = communicationDeviceListener
                as? AudioManager.OnCommunicationDeviceChangedListener
            if (listener != null) {
                try {
                    audioManager.removeOnCommunicationDeviceChangedListener(listener)
                } catch (_: Throwable) {
                    // Already removed.
                }
            }
        }
        communicationDeviceListener = null
    }

    fun refresh() {
        _outputDevice.value = readCurrentDevice()
    }

    private fun readCurrentDevice(): AudioOutputInfo {
        val devices = try {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .filter { it.isSink }
        } catch (_: Exception) {
            emptyList()
        }
        if (devices.isEmpty()) {
            return AudioOutputInfo(
                name = appContext.getString(R.string.device_no_output),
                type = appContext.getString(R.string.device_type_unknown),
            )
        }

        // getDevices() lists every connected output, not the current route. In
        // a call, the platform exposes the active communication device, so use
        // it when there is one. For other routes, take the best priority guess.
        val communicationDevice = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isCommunicationMode()
        ) {
            try {
                audioManager.communicationDevice
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
        val routed = communicationDevice?.takeIf { candidate ->
            candidate.isSink && devices.any { it.id == candidate.id }
        }
        val active = routed ?: devices.minByOrNull { devicePriority(it.type) } ?: devices.first()
        return AudioOutputInfo(
            name = deviceName(active),
            type = typeName(active.type),
            id = active.id,
            channels = active.channelCounts?.toList() ?: emptyList(),
            encodings = active.encodings?.map { encodingName(it) }?.distinct() ?: emptyList(),
            sampleRates = active.sampleRates?.toList() ?: emptyList(),
        )
    }

    private fun isCommunicationMode(): Boolean = when (audioManager.mode) {
        AudioManager.MODE_IN_COMMUNICATION, AudioManager.MODE_IN_CALL -> true
        else -> false
    }

    private fun deviceName(device: AudioDeviceInfo): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val productName = try {
                device.productName?.toString()
            } catch (_: Exception) {
                null
            }
            if (!productName.isNullOrBlank()) return productName
        }
        return typeName(device.type)
    }

    private fun typeName(type: Int): String = appContext.getString(
        when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> R.string.device_type_builtin_speaker
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> R.string.device_type_builtin_earpiece
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> R.string.device_type_wired_headset
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> R.string.device_type_wired_headphones
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> R.string.device_type_bluetooth_a2dp
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> R.string.device_type_bluetooth_sco
            AudioDeviceInfo.TYPE_USB_DEVICE -> R.string.device_type_usb_device
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> R.string.device_type_usb_accessory
            AudioDeviceInfo.TYPE_USB_HEADSET -> R.string.device_type_usb_headset
            AudioDeviceInfo.TYPE_HEARING_AID -> R.string.device_type_hearing_aid
            AudioDeviceInfo.TYPE_BLE_HEADSET -> R.string.device_type_ble_headset
            AudioDeviceInfo.TYPE_BLE_SPEAKER -> R.string.device_type_ble_speaker
            AudioDeviceInfo.TYPE_BLE_HEARING_AID -> R.string.device_type_ble_hearing_aid
            AudioDeviceInfo.TYPE_HDMI -> R.string.device_type_hdmi
            AudioDeviceInfo.TYPE_HDMI_ARC -> R.string.device_type_hdmi_arc
            AudioDeviceInfo.TYPE_HDMI_EARC -> R.string.device_type_hdmi_earc
            AudioDeviceInfo.TYPE_AUX_LINE -> R.string.device_type_aux_line
            AudioDeviceInfo.TYPE_LINE_ANALOG -> R.string.device_type_line_analog
            AudioDeviceInfo.TYPE_LINE_DIGITAL -> R.string.device_type_line_digital
            AudioDeviceInfo.TYPE_DOCK -> R.string.device_type_dock
            AudioDeviceInfo.TYPE_FM -> R.string.device_type_fm
            AudioDeviceInfo.TYPE_TELEPHONY -> R.string.device_type_telephony
            AudioDeviceInfo.TYPE_IP -> R.string.device_type_ip
            else -> R.string.device_type_unknown
        }
    )

    private fun encodingName(encoding: Int): String {
        val resource = when (encoding) {
            AudioFormat.ENCODING_PCM_8BIT -> R.string.encoding_pcm_8bit
            AudioFormat.ENCODING_PCM_16BIT -> R.string.encoding_pcm_16bit
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> R.string.encoding_pcm_24bit
            AudioFormat.ENCODING_PCM_32BIT -> R.string.encoding_pcm_32bit
            AudioFormat.ENCODING_PCM_FLOAT -> R.string.encoding_pcm_float
            AudioFormat.ENCODING_AC3 -> R.string.encoding_ac3
            AudioFormat.ENCODING_E_AC3 -> R.string.encoding_eac3
            AudioFormat.ENCODING_DTS -> R.string.encoding_dts
            AudioFormat.ENCODING_DTS_HD -> R.string.encoding_dts_hd
            AudioFormat.ENCODING_DOLBY_TRUEHD -> R.string.encoding_dolby_truehd
            AudioFormat.ENCODING_AAC_LC -> R.string.encoding_aac_lc
            AudioFormat.ENCODING_AAC_HE_V1 -> R.string.encoding_aac_he_v1
            AudioFormat.ENCODING_AAC_HE_V2 -> R.string.encoding_aac_he_v2
            AudioFormat.ENCODING_AAC_ELD -> R.string.encoding_aac_eld
            AudioFormat.ENCODING_AAC_XHE -> R.string.encoding_aac_xhe
            AudioFormat.ENCODING_OPUS -> R.string.encoding_opus
            else -> null
        }
        return if (resource != null) {
            appContext.getString(resource)
        } else {
            appContext.getString(R.string.encoding_other, encoding)
        }
    }
}
