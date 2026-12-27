package com.trizon.mibby.audio

import android.media.AudioDeviceInfo
import org.junit.Assert.assertTrue
import org.junit.Test

class DevicePriorityTest {

    @Test
    fun bluetoothBeatsWiredAndSpeaker() {
        assertTrue(
            devicePriority(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) <
                devicePriority(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
        )
        assertTrue(
            devicePriority(AudioDeviceInfo.TYPE_WIRED_HEADPHONES) <
                devicePriority(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
        )
    }

    @Test
    fun usbBeatsSpeaker() {
        assertTrue(
            devicePriority(AudioDeviceInfo.TYPE_USB_HEADSET) <
                devicePriority(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
        )
    }

    @Test
    fun unknownTypesComeLast() {
        assertTrue(
            devicePriority(Int.MIN_VALUE) >= devicePriority(AudioDeviceInfo.TYPE_TELEPHONY)
        )
    }
}
