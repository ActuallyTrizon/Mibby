package com.trizon.mibby.audio

import android.media.AudioDeviceInfo

/**
 * Lower value means a better guess for the active output route.
 */
internal fun devicePriority(type: Int): Int = when (type) {
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_BLE_SPEAKER,
    AudioDeviceInfo.TYPE_BLE_HEARING_AID -> 0

    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> 1

    AudioDeviceInfo.TYPE_USB_HEADSET,
    AudioDeviceInfo.TYPE_USB_DEVICE,
    AudioDeviceInfo.TYPE_USB_ACCESSORY -> 2

    AudioDeviceInfo.TYPE_HEARING_AID -> 3
    AudioDeviceInfo.TYPE_HDMI,
    AudioDeviceInfo.TYPE_HDMI_ARC,
    AudioDeviceInfo.TYPE_HDMI_EARC,
    AudioDeviceInfo.TYPE_AUX_LINE,
    AudioDeviceInfo.TYPE_LINE_ANALOG,
    AudioDeviceInfo.TYPE_LINE_DIGITAL,
    AudioDeviceInfo.TYPE_DOCK,
    AudioDeviceInfo.TYPE_FM -> 4

    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> 5
    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> 6
    AudioDeviceInfo.TYPE_TELEPHONY -> 7
    else -> 8
}
