/*
 * Copyright (C) 2023-24 Paranoid Android
 *           (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.dolby.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import co.aospa.dolby.DolbyConstants.Level
import co.aospa.dolby.DolbyConstants.Toggle
import co.aospa.dolby.DolbyController
import co.aospa.dolby.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

data class DolbyUiState(
    val dsOn: Boolean = false,
    val profile: Int = 0,
    val profileName: String = "",
    val presetName: String = "",
    val ieqPreset: Int = 0,
    val toggles: Map<Toggle, Boolean> = emptyMap(),
    val levels: Map<Level, Int> = emptyMap(),
    val isOnSpeaker: Boolean = true,
) {
    val controlsEnabled: Boolean get() = dsOn && profile != -1
}

class DolbyViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val controller = DolbyController.getInstance(context)

    private val _uiState = MutableStateFlow(DolbyUiState())
    val uiState: StateFlow<DolbyUiState> = _uiState.asStateFlow()

    init {
        refresh()
        // Refresh UI whenever DolbyController finishes switching settings for a new audio device
        controller.activeDevice
            .drop(1)
            .onEach { refresh() }
            .launchIn(viewModelScope)
    }

    fun refresh() {
        controller.syncActiveDevice()
        val dsOn = controller.dsOn
        val profile = controller.profile
        val isOnSpeaker = controller.isOnSpeaker()
        val unknown = context.getString(R.string.dolby_unknown)
        val profileName = controller.getProfileName(profile) ?: unknown

        if (!dsOn || profile == -1) {
            _uiState.value = _uiState.value.copy(
                dsOn = dsOn,
                profile = profile,
                profileName = profileName,
                isOnSpeaker = isOnSpeaker,
            )
            return
        }

        _uiState.value = DolbyUiState(
            dsOn = dsOn,
            profile = profile,
            profileName = profileName,
            presetName = controller.getPresetName(),
            ieqPreset = controller.getIeqPreset(profile),
            toggles = Toggle.entries.associateWith { toggle ->
                if (toggle == Toggle.HEADPHONES && isOnSpeaker) false
                else controller.getToggle(toggle, profile)
            },
            levels = Level.entries.associateWith { level ->
                if (level == Level.STEREO && isOnSpeaker) _uiState.value.levels[level] ?: 103
                else controller.getLevel(level, profile)
            },
            isOnSpeaker = isOnSpeaker,
        )
    }

    fun setDsOn(enabled: Boolean) {
        controller.setDsOnAndPersist(enabled)
        refresh()
    }

    fun setProfile(profile: Int) {
        controller.setProfileAndPersist(profile)
        refresh()
    }

    fun setIeqPreset(value: Int) {
        controller.setIeqPreset(value)
        refresh()
    }

    fun setToggle(toggle: Toggle, enabled: Boolean): Boolean {
        if (!controller.setToggle(toggle, enabled)) return false
        refresh()
        return true
    }

    fun setLevel(level: Level, amount: Int): Boolean {
        if (!controller.setLevel(level, amount)) return false
        // Avoid querying every DSP parameter on each slider step.
        val state = _uiState.value
        _uiState.value = state.copy(levels = state.levels + (level to amount))
        return true
    }

    fun resetCurrentProfile(): String {
        val name = controller.getProfileName() ?: context.getString(R.string.dolby_unknown)
        controller.resetProfileSpecificSettings()
        refresh()
        return name
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                DolbyViewModel(
                    this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]!!
                )
            }
        }
    }
}
