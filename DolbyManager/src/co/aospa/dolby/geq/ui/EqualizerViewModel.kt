/*
 * Copyright (C) 2024 Paranoid Android
 *           (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.dolby.geq.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import co.aospa.dolby.DolbyConstants.Companion.dlog
import co.aospa.dolby.geq.data.EqualizerRepository
import co.aospa.dolby.geq.data.Preset
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class EqualizerViewModel(
    private val repository: EqualizerRepository,
) : ViewModel() {

    private val _presets = MutableStateFlow(repository.builtInPresets)
    val presets = _presets.asStateFlow()

    private val _preset = MutableStateFlow(repository.defaultPreset)
    val preset = _preset.asStateFlow()

    private val pendingPersist = MutableSharedFlow<Preset>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private var presetRestored = false

    init {
        pendingPersist
            .onEach { updated ->
                repository.setBandGains(updated.bandGains)
                if (updated.isUserDefined) {
                    repository.addPreset(updated)
                }
            }
            .launchIn(viewModelScope)

        repository.userPresets
            .onEach { userList ->
                dlog(TAG, "updated userPresets: ${userList.size}")
                _presets.value = buildList {
                    addAll(userList)
                    addAll(repository.builtInPresets)
                }

                if (!presetRestored) {
                    reloadFromActiveDevice()
                    presetRestored = true
                }
            }
            .launchIn(viewModelScope)

        // Reload the GEQ curve without writing back when the active audio device changes
        repository.activeDevice
            .drop(1)
            .onEach {
                if (presetRestored) {
                    reloadFromActiveDevice()
                }
            }
            .launchIn(viewModelScope)
    }

    private suspend fun reloadFromActiveDevice() {
        val bandGains = repository.getBandGains()
        _preset.value = _presets.value.find { bandGains == it.bandGains }
            ?: Preset(name = "Custom", bandGains = bandGains, isMutated = true)
    }

    private fun applyAndPersist(updated: Preset) {
        _preset.value = updated
        pendingPersist.tryEmit(updated)
    }

    fun reset() {
        dlog(TAG, "reset()")
        val updated = if (_preset.value.isUserDefined) {
            _preset.value.copy(
                bandGains = repository.defaultPreset.bandGains,
                isMutated = false,
            )
        } else {
            repository.defaultPreset
        }
        applyAndPersist(updated)
    }

    fun resetBands() {
        dlog(TAG, "resetBands()")
        val updated = _preset.value.run {
            copy(
                name = "Custom",
                bandGains = bandGains.map { it.copy(gain = 0) },
                isUserDefined = false,
                isMutated = true,
            )
        }
        applyAndPersist(updated)
    }

    fun setPreset(preset: Preset) {
        dlog(TAG, "setPreset($preset)")
        applyAndPersist(preset.copy(isMutated = false))
    }

    fun setGain(index: Int, gain: Int) {
        val clamped = gain.coerceIn(-192, 192)
        val updated = _preset.value.run {
            copy(
                name = if (!isUserDefined) "Custom" else name,
                bandGains = bandGains
                    .toMutableList()
                    .apply { this[index] = this[index].copy(gain = clamped) }
                    .toList(),
                isMutated = !isUserDefined,
            )
        }
        applyAndPersist(updated)
    }

    fun setBandGains(gains: List<Int>) {
        val current = _preset.value
        if (gains.size != current.bandGains.size) return
        val updated = current.copy(
            name = if (!current.isUserDefined) "Custom" else current.name,
            bandGains = current.bandGains.mapIndexed { idx, bg ->
                bg.copy(gain = gains[idx].coerceIn(-192, 192))
            },
            isMutated = !current.isUserDefined,
        )
        applyAndPersist(updated)
    }

    private fun validatePresetName(name: String): PresetNameValidationError? {
        return if (_presets.value.any { it.name.equals(name.trim(), ignoreCase = true) }) {
            PresetNameValidationError.NAME_EXISTS
        } else if (name.length > 50) {
            PresetNameValidationError.NAME_TOO_LONG
        } else null
    }

    fun createNewPreset(name: String): PresetNameValidationError? {
        validatePresetName(name)?.let { return it }
        val updated = _preset.value.copy(
            name = name.trim(),
            isUserDefined = true,
            isMutated = false,
        )
        applyAndPersist(updated)
        return null
    }

    fun renamePreset(preset: Preset, name: String): PresetNameValidationError? {
        createNewPreset(name = name)?.let { return it }
        deletePreset(preset, shouldReset = false)
        return null
    }

    fun deletePreset(preset: Preset, shouldReset: Boolean = true) {
        viewModelScope.launch {
            repository.removePreset(preset)
        }
        if (shouldReset) {
            applyAndPersist(repository.defaultPreset)
        }
    }

    companion object {
        private const val TAG = "EqualizerViewModel"

        val Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]!!
                EqualizerViewModel(
                    repository = EqualizerRepository(app),
                )
            }
        }
    }
}
