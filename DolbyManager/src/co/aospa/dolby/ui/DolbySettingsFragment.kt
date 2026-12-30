/*
 * Copyright (C) 2023-24 Paranoid Android
 *           (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.dolby.ui

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.InsetDrawable
import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.MenuProvider
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import androidx.preference.PreferenceViewHolder
import androidx.preference.SwitchPreferenceCompat
import co.aospa.dolby.DolbyConstants
import co.aospa.dolby.DolbyConstants.Level
import co.aospa.dolby.DolbyConstants.Toggle
import co.aospa.dolby.R
import co.aospa.dolby.geq.EqualizerActivity
import com.android.settingslib.spa.framework.theme.SettingsTheme
import com.android.settingslib.widget.LayoutPreference
import com.android.settingslib.widget.MainSwitchPreference
import com.android.settingslib.widget.SegmentedButtonPreference
import com.android.settingslib.widget.SettingsBasePreferenceFragment
import com.android.settingslib.widget.SettingsPreferenceGroupAdapter
import com.android.settingslib.widget.SliderPreference
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

class DolbySettingsFragment : SettingsBasePreferenceFragment(), MenuProvider {
    private val viewModel: DolbyViewModel by viewModels { DolbyViewModel.Factory }
    private val mainSwitch by preference<MainSwitchPreference>(DolbyConstants.PREF_ENABLE)
    private val profiles by preference<LayoutPreference>(DolbyConstants.PREF_PROFILE)
    private val ieq by preference<SegmentedButtonPreference>(DolbyConstants.PREF_IEQ)
    private val preset by preference<Preference>(DolbyConstants.PREF_PRESET)
    private val switches by lazy {
        Toggle.entries.associateWith {
            requireNotNull(findPreference<SwitchPreferenceCompat>(it.key))
        }
    }
    private val sliders by lazy {
        Level.entries.associateWith { requireNotNull(findPreference<SliderPreference>(it.key)) }
    }
    private val ieqValues by lazy {
        resources.getStringArray(R.array.dolby_ieq_values).map { it.toInt() }
    }
    private var resetItem: MenuItem? = null
    private var resetDialog: AlertDialog? = null

    private fun <T : Preference> preference(key: String) = lazy {
        requireNotNull(findPreference<T>(key)) { "Missing preference: $key" }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.dolby_settings, rootKey)
        mainSwitch.setOnPreferenceChangeListener { _, value ->
            viewModel.setDsOn(value as Boolean)
            true
        }
        switches.forEach { (toggle, pref) ->
            pref.setOnPreferenceChangeListener { _, value ->
                viewModel.setToggle(toggle, value as Boolean)
            }
        }
        preset.setOnPreferenceClickListener {
            startActivity(Intent(requireContext(), EqualizerActivity::class.java))
            true
        }

        val labels = resources.getStringArray(R.array.dolby_ieq_entries)
        // Expand the wide EQ curves from 24dp to 36dp without resizing the buttons.
        val iconInset = -(6 * resources.displayMetrics.density).roundToInt()
        ieqValues.forEachIndexed { index, id ->
            val icon = when (id) {
                1 -> R.drawable.ic_ieq_detailed
                2 -> R.drawable.ic_ieq_balanced
                3 -> R.drawable.ic_ieq_warm
                else -> R.drawable.ic_ieq_off
            }
            val drawable = InsetDrawable(ieq.context.getDrawable(icon), iconInset)
            ieq.setUpButton(index, labels[index], drawable)
            ieq.setButtonVisibility(index, true)
        }
        ieq.setOnButtonClickListener { group, id, checked ->
            if (checked && ieq.isEnabled) {
                val index = group.indexOfChild(group.findViewById<View>(id))
                ieqValues.getOrNull(index)?.let(viewModel::setIeqPreset)
            }
        }

        sliders.forEach { (level, slider) ->
            slider.setTickVisible(level != Level.STEREO)
            slider.setLabelFormater { levelLabel(level, it.roundToInt()) }
            slider.setOnPreferenceChangeListener { _, value ->
                viewModel.setLevel(level, value as Int)
            }
        }
        updatePreferences(viewModel.uiState.value)
    }

    override fun onCreateAdapter(preferenceScreen: PreferenceScreen): SettingsPreferenceGroupAdapter =
        object : SettingsPreferenceGroupAdapter(preferenceScreen, footerDataMap) {
            override fun onBindViewHolder(holder: PreferenceViewHolder, position: Int) {
                super.onBindViewHolder(holder, position)
                if (getItem(position) !== ieq || ieq.isEnabled) return

                // SettingsLib clears the checked button at index -1 but leaves its label bold.
                val labels = holder.findViewById(R.id.button_group_text) as? ViewGroup ?: return
                for (i in 0 until labels.childCount) {
                    val label = labels.getChildAt(i) as? TextView ?: continue
                    val normal = Typeface.create(label.typeface, Typeface.NORMAL)
                    label.setTypeface(normal, Typeface.NORMAL)
                }
            }
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        requireActivity().addMenuProvider(this, viewLifecycleOwner)
        profiles.findViewById<ComposeView>(R.id.profile_grid).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val state by viewModel.uiState.collectAsState()
                SettingsTheme {
                    ProfileGrid(state.profile, state.dsOn, viewModel::setProfile)
                }
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect(::updatePreferences)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refresh()
    }

    private fun updatePreferences(state: DolbyUiState) {
        val enabled = state.controlsEnabled
        mainSwitch.isChecked = state.dsOn
        resetItem?.isEnabled = enabled
        ieq.isEnabled = enabled
        ieq.setCheckedIndex(if (enabled) ieqValues.indexOf(state.ieqPreset) else -1)
        preset.isEnabled = enabled
        preset.summary = state.presetName
        switches.forEach { (toggle, pref) ->
            pref.isEnabled = enabled && (toggle != Toggle.HEADPHONES || !state.isOnSpeaker)
            pref.isChecked = state.toggles[toggle] == true
        }
        switches.getValue(Toggle.HEADPHONES).setSummary(
            if (state.isOnSpeaker) R.string.dolby_connect_headphones
            else R.string.dolby_hp_virtualizer_summary
        )
        sliders.forEach { (level, slider) ->
            slider.isEnabled = enabled && when (level) {
                Level.IEQ -> state.ieqPreset != 0
                Level.STEREO -> !state.isOnSpeaker && state.toggles[Toggle.HEADPHONES] == true
                else -> true
            }
            slider.value = state.levels[level] ?: level.range.first
            slider.summary = if (level == Level.STEREO && state.isOnSpeaker) {
                getString(R.string.dolby_connect_headphones)
            } else {
                levelLabel(level, slider.value)
            }
        }
    }

    private fun levelLabel(level: Level, value: Int): String {
        if (level == Level.STEREO) {
            val percent = (value - level.range.first) * 100f / (level.range.last - level.range.first)
            return "${percent.roundToInt()}%"
        }
        return if (value == 0 && level != Level.IEQ) getString(R.string.dolby_off) else value.toString()
    }

    override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
        resetItem = menu.add(R.string.dolby_reset_profile).apply {
            setIcon(R.drawable.ic_reset_profile)
            setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
            isEnabled = viewModel.uiState.value.controlsEnabled
        }
    }

    override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
        if (menuItem != resetItem) return false
        val state = viewModel.uiState.value
        resetDialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.dolby_reset_profile)
            .setMessage(getString(R.string.dolby_reset_profile_prompt, state.profileName))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val name = viewModel.resetCurrentProfile()
                Toast.makeText(
                    requireContext(),
                    getString(R.string.dolby_reset_profile_toast, name),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            .show()
        return true
    }

    override fun onDestroyView() {
        resetDialog?.dismiss()
        resetDialog = null
        resetItem = null
        super.onDestroyView()
    }
}
