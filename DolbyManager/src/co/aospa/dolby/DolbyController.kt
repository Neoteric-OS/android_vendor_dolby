/*
 * Copyright (C) 2023-24 Paranoid Android
 *           (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.dolby

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioManager.AudioPlaybackCallback
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.util.Log
import androidx.preference.PreferenceManager
import co.aospa.dolby.DolbyConstants.Companion.dlog
import co.aospa.dolby.DolbyConstants.DsParam
import co.aospa.dolby.DolbyConstants.Level
import co.aospa.dolby.DolbyConstants.Toggle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class DolbyController private constructor(
    private val context: Context
) {
    private var dolbyEffect = DolbyAudioEffect(EFFECT_PRIORITY, audioSession = 0)
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(context.mainLooper)

    private val _activeDevice = MutableStateFlow(resolveDeviceKey())
    val activeDevice: StateFlow<String> = _activeDevice.asStateFlow()
    private var deviceSettingsApplied = false

    private var activeDeviceKey: String
        get() = _activeDevice.value
        set(value) {
            _activeDevice.value = value
        }

    // Restore current profile on every media session
    private val playbackCallback = object : AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) {
            val isPlaying = configs.any {
                it.playerState == AudioPlaybackConfiguration.PLAYER_STATE_STARTED
            }
            dlog(TAG, "onPlaybackConfigChanged: isPlaying=$isPlaying")
            if (isPlaying) {
                if (!syncActiveDevice() && dsOn) {
                    setCurrentProfile()
                }
            }
        }
    }

    // Automatically switch per-device Dolby settings when the active output route changes
    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>) {
            dlog(TAG, "onAudioDevicesAdded")
            onAudioRouteChanged()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<AudioDeviceInfo>) {
            dlog(TAG, "onAudioDevicesRemoved")
            onAudioRouteChanged()
        }
    }

    private var registerPlaybackCallback = false
        set(value) {
            if (field == value) return
            field = value
            dlog(TAG, "setRegisterPlaybackCallback($value)")
            if (value) {
                audioManager?.registerAudioPlaybackCallback(playbackCallback, handler)
            } else {
                audioManager?.unregisterAudioPlaybackCallback(playbackCallback)
            }
        }

    var dsOn: Boolean
        get() =
            dolbyEffect.dsOn.also {
                dlog(TAG, "getDsOn: $it")
            }
        set(value) {
            dlog(TAG, "setDsOn: $value")
            checkEffect()
            dolbyEffect.dsOn = value
            registerPlaybackCallback = value
            if (value)
                setCurrentProfile()
        }

    var profile: Int
        get() =
            dolbyEffect.profile.also {
                dlog(TAG, "getProfile: $it")
            }
        set(value) {
            dlog(TAG, "setProfile: $value")
            checkEffect()
            dolbyEffect.profile = value
        }

    init {
        dlog(TAG, "initialized (device=$activeDeviceKey)")
        // Keep device callback registered even when Dolby is off on one device so
        // switching to another device with Dolby enabled restores it automatically.
        audioManager?.registerAudioDeviceCallback(audioDeviceCallback, handler)
    }

    private fun devicePrefs(deviceKey: String = activeDeviceKey) =
        context.getSharedPreferences("device_$deviceKey", Context.MODE_PRIVATE)

    private fun profilePrefs(profile: Int = this.profile, deviceKey: String = activeDeviceKey) =
        context.getSharedPreferences("profile_${deviceKey}_$profile", Context.MODE_PRIVATE)

    private fun resolveDeviceKey(): String {
        val device = audioManager?.getDevicesForAttributes(ATTRIBUTES_MEDIA)?.firstOrNull()
            ?: return DEVICE_SPEAKER
        return when (device.type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> DEVICE_SPEAKER

            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL -> DEVICE_WIRED

            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> {
                val id = sanitizeKey(device.name).ifEmpty { sanitizeKey(device.address) }
                if (id.isNotEmpty()) "usb_$id" else DEVICE_USB
            }

            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST,
            AudioDeviceInfo.TYPE_HEARING_AID -> {
                val addr = sanitizeKey(device.address)
                val name = sanitizeKey(device.name)
                when {
                    addr.isNotEmpty() -> "bt_$addr"
                    name.isNotEmpty() -> "bt_$name"
                    else -> DEVICE_BLUETOOTH
                }
            }

            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_HDMI_ARC,
            AudioDeviceInfo.TYPE_HDMI_EARC,
            AudioDeviceInfo.TYPE_AUX_LINE -> DEVICE_HDMI

            else -> DEVICE_SPEAKER
        }
    }

    fun isOnSpeaker(): Boolean {
        val device = audioManager?.getDevicesForAttributes(ATTRIBUTES_MEDIA)?.firstOrNull()
            ?: return true
        return device.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ||
            device.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE
    }

    @Synchronized
    private fun onAudioRouteChanged() {
        val newKey = resolveDeviceKey()
        if (!deviceSettingsApplied || newKey != activeDeviceKey) {
            dlog(TAG, "Audio device changed: $activeDeviceKey -> $newKey")
            applyDeviceSettings(newKey)
        } else if (dsOn) {
            setCurrentProfile()
        }
    }

    @Synchronized
    fun syncActiveDevice(): Boolean {
        val newKey = resolveDeviceKey()
        if (!deviceSettingsApplied || newKey != activeDeviceKey) {
            dlog(TAG, "syncActiveDevice: $activeDeviceKey -> $newKey")
            applyDeviceSettings(newKey)
            return true
        }
        return false
    }

    fun onBootCompleted() {
        dlog(TAG, "onBootCompleted")
        applyDeviceSettings(resolveDeviceKey())
    }

    @Synchronized
    private fun applyDeviceSettings(deviceKey: String) {
        dlog(TAG, "applyDeviceSettings(device=$deviceKey)")
        checkEffect()

        val defaultPrefs = PreferenceManager.getDefaultSharedPreferences(context)
        val devPrefs = devicePrefs(deviceKey)
        val enabled = devPrefs.getBoolean(
            DolbyConstants.PREF_ENABLE,
            defaultPrefs.getBoolean(DolbyConstants.PREF_ENABLE, true)
        )
        val targetProfile = devPrefs.getString(
            DolbyConstants.PREF_PROFILE,
            defaultPrefs.getString(DolbyConstants.PREF_PROFILE, "0")
        )?.toIntOrNull() ?: 0

        // Reset each DSP profile to factory defaults before re-applying this device's overrides
        // so settings from the previously active audio device never bleed into a new device.
        context.resources.getStringArray(R.array.dolby_profile_values)
            .map { it.toInt() }
            .forEach { p ->
                dolbyEffect.resetProfileSpecificSettings(p)
                restoreSavedSettingsToDsp(p, deviceKey)
            }

        dolbyEffect.profile = targetProfile
        dolbyEffect.dsOn = enabled
        registerPlaybackCallback = enabled
        activeDeviceKey = deviceKey
        deviceSettingsApplied = true
    }

    private fun restoreSavedSettingsToDsp(profile: Int, deviceKey: String) {
        val saved = profilePrefs(profile, deviceKey).all
        if (saved.isEmpty()) return

        dlog(TAG, "restoreSavedSettingsToDsp(device=$deviceKey, profile=$profile)")
        val preset = saved[DolbyConstants.PREF_PRESET] as? String
        if (!preset.isNullOrEmpty()) {
            applyPresetToDsp(preset, profile)
        }
        (saved[DolbyConstants.PREF_IEQ] as? String)?.toIntOrNull()?.let { value ->
            dolbyEffect.setDapParameter(DsParam.IEQ_PRESET, value, profile)
        }
        for (toggle in Toggle.entries) {
            val enabled = toggle.savedState(saved) ?: continue
            applyToggle(toggle, enabled, profile)
        }
        for (level in Level.entries) {
            level.savedAmount(saved)?.let { applyLevel(level, it, profile) }
        }
    }

    private fun checkEffect() {
        if (!dolbyEffect.hasControl()) {
            Log.w(TAG, "lost control, recreating effect")
            dolbyEffect.release()
            dolbyEffect = DolbyAudioEffect(EFFECT_PRIORITY, audioSession = 0)
        }
    }

    private fun setCurrentProfile() {
        dlog(TAG, "setCurrentProfile(device=$activeDeviceKey)")
        val defaultPrefs = PreferenceManager.getDefaultSharedPreferences(context)
        val saved = devicePrefs().getString(
            DolbyConstants.PREF_PROFILE,
            defaultPrefs.getString(DolbyConstants.PREF_PROFILE, "0")
        )
        profile = saved?.toIntOrNull() ?: 0
    }

    fun setDsOnAndPersist(dsOn: Boolean) {
        syncActiveDevice()
        this.dsOn = dsOn
        devicePrefs().edit()
            .putBoolean(DolbyConstants.PREF_ENABLE, dsOn)
            .apply()
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putBoolean(DolbyConstants.PREF_ENABLE, dsOn)
            .apply()
    }

    fun setProfileAndPersist(profile: Int) {
        syncActiveDevice()
        this.profile = profile
        devicePrefs().edit()
            .putString(DolbyConstants.PREF_PROFILE, profile.toString())
            .apply()
    }

    fun getProfileName(profileId: Int = dolbyEffect.profile): String? {
        val profileStr = profileId.toString()
        val profiles = context.resources.getStringArray(R.array.dolby_profile_values)
        val profileIndex = profiles.indexOf(profileStr)
        dlog(TAG, "getProfileName: profile=$profileStr index=$profileIndex")
        return if (profileIndex == -1) null else context.resources.getStringArray(
            R.array.dolby_profile_entries
        )[profileIndex]
    }

    fun resetProfileSpecificSettings() {
        syncActiveDevice()
        val currentProfile = profile
        dlog(TAG, "resetProfileSpecificSettings(device=$activeDeviceKey, profile=$currentProfile)")
        checkEffect()
        dolbyEffect.resetProfileSpecificSettings(currentProfile)
        context.deleteSharedPreferences("profile_${activeDeviceKey}_$currentProfile")
    }

    fun getPreset(profile: Int = this.profile): String {
        profilePrefs(profile).getString(DolbyConstants.PREF_PRESET, null)?.let { saved ->
            if (saved.isNotEmpty()) return saved
        }
        val gains = dolbyEffect.getDapParameter(DsParam.GEQ_BAND_GAINS, profile)
        return gains.joinToString(separator = ",").also {
            dlog(TAG, "getPreset: $it")
        }
    }

    private fun applyPresetToDsp(value: String, profile: Int) {
        val gains = value.split(",")
            .map { it.toInt() }
            .toIntArray()
        val hasGains = gains.any { it != 0 }
        try {
            dolbyEffect.setDapParameter(DsParam.GEQ_ENABLE, hasGains, profile)
        } catch (e: Exception) {
            dlog(TAG, "setPreset GEQ_ENABLE failed: ${e.message}")
        }
        dolbyEffect.setDapParameter(DsParam.GEQ_BAND_GAINS, gains, profile)
    }

    fun setPreset(value: String, profile: Int = this.profile) {
        syncActiveDevice()
        dlog(TAG, "setPreset(device=$activeDeviceKey, profile=$profile): $value")
        checkEffect()
        applyPresetToDsp(value, profile)
        profilePrefs(profile).edit().putString(DolbyConstants.PREF_PRESET, value).apply()
    }

    fun getPresetName(): String {
        val currentGains = getPreset()
        val userPresets = context.getSharedPreferences("presets", Context.MODE_PRIVATE)
        userPresets.all.entries.firstOrNull { it.value.toString() == currentGains }?.let {
            return it.key
        }
        val presets = context.resources.getStringArray(R.array.dolby_preset_values)
        val presetIndex = presets.indexOf(currentGains)
        return if (presetIndex == -1) {
            context.getString(R.string.dolby_profile_custom)
        } else {
            context.resources.getStringArray(R.array.dolby_preset_entries)[presetIndex]
        }
    }

    private fun Toggle.savedState(saved: Map<String, *>): Boolean? {
        val value = saved[key] ?: return null
        if (value is Boolean) return value
        // The old Volume Leveler slider used zero for off.
        if (this != Toggle.VOLUME) return null
        return value.toString().toIntOrNull()?.let { it > 0 }
    }

    fun getToggle(toggle: Toggle, profile: Int): Boolean {
        toggle.savedState(profilePrefs(profile).all)?.let { return it }
        return try {
            dolbyEffect.getDapParameterBool(toggle.param, profile)
        } catch (e: Exception) {
            dlog(TAG, "Cannot read $toggle for profile $profile: ${e.message}")
            false
        }
    }

    private fun applyToggle(toggle: Toggle, enabled: Boolean, profile: Int): Boolean {
        return try {
            dolbyEffect.setDapParameter(toggle.param, enabled, profile)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to apply $toggle for profile $profile", e)
            false
        }
    }

    fun setToggle(toggle: Toggle, enabled: Boolean): Boolean {
        syncActiveDevice()
        checkEffect()
        val currentProfile = profile
        if (!applyToggle(toggle, enabled, currentProfile)) return false
        profilePrefs(currentProfile).edit().putBoolean(toggle.key, enabled).apply()
        return true
    }

    private fun Level.savedAmount(saved: Map<String, *>): Int? {
        // Older versions stored dialogue and stereo as strings.
        val amount = when (val value = saved[key]) {
            is Int -> value
            is String -> value.toIntOrNull()
            else -> null
        }
        return amount?.coerceIn(range)
    }

    fun getLevel(level: Level, profile: Int): Int {
        level.savedAmount(profilePrefs(profile).all)?.let { return it }
        return try {
            if (level.enable != null && !dolbyEffect.getDapParameterBool(level.enable, profile)) {
                return 0
            }
            dolbyEffect.getDapParameterInt(level.param, profile).coerceIn(level.range)
        } catch (e: Exception) {
            dlog(TAG, "Cannot read $level for profile $profile: ${e.message}")
            level.range.first
        }
    }

    private fun applyLevel(level: Level, amount: Int, profile: Int): Boolean {
        return try {
            if (level == Level.DIALOGUE) {
                // Apply the dialogue enable flag first and clear the amount when switched off.
                dolbyEffect.setDapParameter(DsParam.DIALOGUE_ENHANCER_ENABLE, amount > 0, profile)
                dolbyEffect.setDapParameter(level.param, amount, profile)
            } else {
                if (level.enable == null || amount > 0) {
                    dolbyEffect.setDapParameter(level.param, amount, profile)
                }
                level.enable?.let { dolbyEffect.setDapParameter(it, amount > 0, profile) }
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to apply $level amount $amount for profile $profile", e)
            false
        }
    }

    fun setLevel(level: Level, amount: Int): Boolean {
        syncActiveDevice()
        checkEffect()
        val currentProfile = profile
        val value = amount.coerceIn(level.range)
        if (!applyLevel(level, value, currentProfile)) return false
        profilePrefs(currentProfile).edit().putInt(level.key, value).apply()
        return true
    }

    fun getIeqPreset(profile: Int = this.profile): Int {
        val prefs = profilePrefs(profile)
        if (prefs.contains(DolbyConstants.PREF_IEQ)) {
            return prefs.getString(DolbyConstants.PREF_IEQ, "0")?.toIntOrNull() ?: 0
        }
        return dolbyEffect.getDapParameterInt(DsParam.IEQ_PRESET, profile)
    }

    fun setIeqPreset(value: Int, profile: Int = this.profile) {
        syncActiveDevice()
        checkEffect()
        dolbyEffect.setDapParameter(DsParam.IEQ_PRESET, value, profile)
        profilePrefs(profile).edit().putString(DolbyConstants.PREF_IEQ, value.toString()).apply()
    }

    companion object {
        private const val TAG = "DolbyController"
        private const val EFFECT_PRIORITY = 100

        private const val DEVICE_SPEAKER = "speaker"
        private const val DEVICE_WIRED = "wired"
        private const val DEVICE_USB = "usb"
        private const val DEVICE_BLUETOOTH = "bluetooth"
        private const val DEVICE_HDMI = "hdmi"

        private val ATTRIBUTES_MEDIA = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .build()

        private val NON_ALNUM = Regex("[^a-z0-9]+")

        private fun sanitizeKey(raw: String): String =
            raw.lowercase()
                .replace(NON_ALNUM, "_")
                .trim('_')
                .take(32)

        @Volatile
        private var instance: DolbyController? = null

        fun getInstance(context: Context) =
            instance ?: synchronized(this) {
                instance ?: DolbyController(context.applicationContext).also { instance = it }
            }
    }
}
