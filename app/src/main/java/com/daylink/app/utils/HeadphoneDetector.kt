/**
 * HeadphoneDetector.kt - Utility for detecting connected audio output devices
 *
 * Part of Feature 033 - Android Notifications System
 * Provides centralized headphone/audio device detection logic for TTS triggering.
 *
 * **Architecture Layer**: Utility Layer
 * **Usage**: Used by NotificationListenerService and BackgroundTtsService
 *
 * **Key Responsibilities**:
 * - Detect wired headphones/headsets
 * - Detect Bluetooth A2DP audio devices
 * - Detect Bluetooth SCO audio devices
 * - Support both modern (API 23+) and legacy detection methods
 *
 * **Detection Strategy**:
 * - API 23+ (Marshmallow+): Use AudioManager.getDevices() for accurate device detection
 * - API < 23 (Legacy): Use deprecated AudioManager methods (isWiredHeadsetOn, isBluetoothA2dpOn, etc.)
 *
 * **Thread Safety**: All methods are thread-safe and can be called from any thread
 *
 * @see com.daylink.app.services.NotificationListenerService
 * @see com.daylink.app.service.BackgroundTtsService
 */
package com.daylink.app.utils

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log

object HeadphoneDetector {
    private const val TAG = "HeadphoneDetector"

    /**
     * Check if any audio output device (headphones/Bluetooth) is connected
     *
     * Detects the following device types:
     * - Wired headphones (3.5mm jack)
     * - Wired headset (3.5mm with mic)
     * - Bluetooth A2DP (music/media audio)
     * - Bluetooth SCO (phone call audio)
     * - USB audio devices
     *
     * @param context Application or service context
     * @return true if any audio output device is connected, false otherwise
     */
    fun isHeadphoneConnected(context: Context): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager == null) {
            Log.e(TAG, "AudioManager not available")
            return false
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            // Modern detection (API 23+)
            isHeadphoneConnectedModern(audioManager)
        } else {
            // Legacy detection (API < 23)
            isHeadphoneConnectedLegacy(audioManager)
        }
    }

    /**
     * Modern headphone detection using AudioDeviceInfo (API 23+)
     *
     * This method provides accurate device-level detection with product names
     * and detailed device types.
     *
     * @param audioManager AudioManager instance
     * @return true if any audio output device is connected
     */
    @androidx.annotation.RequiresApi(Build.VERSION_CODES.M)
    private fun isHeadphoneConnectedModern(audioManager: AudioManager): Boolean {
        try {
            val audioDevices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)

            val connectedDevices = audioDevices.filter { device ->
                when (device.type) {
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> true
                    AudioDeviceInfo.TYPE_WIRED_HEADSET -> true
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> true
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> true
                    AudioDeviceInfo.TYPE_USB_HEADSET -> true
                    else -> false
                }
            }

            if (connectedDevices.isNotEmpty()) {
                val deviceNames = connectedDevices.joinToString(", ") { device ->
                    "${device.productName} (${getDeviceTypeName(device.type)})"
                }
                Log.d(TAG, "Headphones connected: $deviceNames")
                return true
            }

            Log.d(TAG, "No headphones connected")
            return false
        } catch (e: Exception) {
            Log.e(TAG, "Error detecting headphones (modern method): ${e.message}", e)
            // Fallback to legacy detection on error
            return isHeadphoneConnectedLegacy(audioManager)
        }
    }

    /**
     * Legacy headphone detection using deprecated AudioManager methods (API < 23)
     *
     * Uses deprecated methods that are still functional on older Android versions.
     * Less accurate than modern detection but works on all API levels.
     *
     * @param audioManager AudioManager instance
     * @return true if any audio output device is connected
     */
    @Suppress("DEPRECATION")
    private fun isHeadphoneConnectedLegacy(audioManager: AudioManager): Boolean {
        try {
            val wiredHeadset = audioManager.isWiredHeadsetOn
            val bluetoothA2dp = audioManager.isBluetoothA2dpOn
            val bluetoothSco = audioManager.isBluetoothScoOn

            if (wiredHeadset || bluetoothA2dp || bluetoothSco) {
                val deviceTypes = mutableListOf<String>()
                if (wiredHeadset) deviceTypes.add("Wired")
                if (bluetoothA2dp) deviceTypes.add("Bluetooth A2DP")
                if (bluetoothSco) deviceTypes.add("Bluetooth SCO")

                Log.d(TAG, "Headphones connected (legacy): ${deviceTypes.joinToString(", ")}")
                return true
            }

            Log.d(TAG, "No headphones connected (legacy)")
            return false
        } catch (e: Exception) {
            Log.e(TAG, "Error detecting headphones (legacy method): ${e.message}", e)
            return false
        }
    }

    /**
     * Get human-readable device type name for logging
     *
     * @param deviceType AudioDeviceInfo device type constant
     * @return Human-readable device type name
     */
    @androidx.annotation.RequiresApi(Build.VERSION_CODES.M)
    private fun getDeviceTypeName(deviceType: Int): String {
        return when (deviceType) {
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired Headphones"
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headset"
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth SCO"
            AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Headset"
            else -> "Unknown ($deviceType)"
        }
    }

    /**
     * Check if Bluetooth audio device is connected
     *
     * Convenience method for checking only Bluetooth devices.
     *
     * @param context Application or service context
     * @return true if Bluetooth audio device is connected
     */
    fun isBluetoothAudioConnected(context: Context): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager == null) {
            Log.e(TAG, "AudioManager not available")
            return false
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val audioDevices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                audioDevices.any { device ->
                    device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error detecting Bluetooth audio: ${e.message}", e)
                false
            }
        } else {
            @Suppress("DEPRECATION")
            audioManager.isBluetoothA2dpOn || audioManager.isBluetoothScoOn
        }
    }

    /**
     * Check if wired headphones are connected
     *
     * Convenience method for checking only wired devices.
     *
     * @param context Application or service context
     * @return true if wired headphones/headset is connected
     */
    fun isWiredHeadphoneConnected(context: Context): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager == null) {
            Log.e(TAG, "AudioManager not available")
            return false
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val audioDevices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                audioDevices.any { device ->
                    device.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    device.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error detecting wired headphones: ${e.message}", e)
                false
            }
        } else {
            @Suppress("DEPRECATION")
            audioManager.isWiredHeadsetOn
        }
    }
}
