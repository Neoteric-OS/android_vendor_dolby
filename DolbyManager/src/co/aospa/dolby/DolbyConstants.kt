/*
 * Copyright (C) 2023-24 Paranoid Android
 *           (C) 2026 Neoteric OS
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.dolby

import android.util.Log

class DolbyConstants {

    enum class DsParam(val id: Int, val length: Int = 1) {
        HEADPHONE_VIRTUALIZER(101),
        SPEAKER_VIRTUALIZER(102),
        VOLUME_LEVELER_ENABLE(103),
        IEQ_PRESET(104),
        DIALOGUE_ENHANCER_ENABLE(105),
        GEQ_ENABLE(106),
        IEQ_AMOUNT(107),
        DIALOGUE_ENHANCER_AMOUNT(108),
        GEQ_BAND_GAINS(110, 20),
        BASS_ENHANCER_ENABLE(111),
        STEREO_WIDENING_AMOUNT(113),
        REVERB_SUPPRESSION_ENABLE(114),
        REVERB_SUPPRESSION_AMOUNT(115);

        override fun toString(): String {
            return "${name}(${id})"
        }
    }

    enum class Toggle(val key: String, val param: DsParam) {
        HEADPHONES("dolby_virtualizer", DsParam.HEADPHONE_VIRTUALIZER),
        SPEAKER("dolby_spk_virtualizer", DsParam.SPEAKER_VIRTUALIZER),
        BASS("dolby_bass", DsParam.BASS_ENHANCER_ENABLE),
        VOLUME("dolby_volume", DsParam.VOLUME_LEVELER_ENABLE),
    }

    enum class Level(
        val key: String,
        val param: DsParam,
        val range: IntRange,
        val enable: DsParam? = null,
    ) {
        IEQ("dolby_ieq_strength", DsParam.IEQ_AMOUNT, 0..16),
        DIALOGUE(
            "dolby_dialogue",
            DsParam.DIALOGUE_ENHANCER_AMOUNT,
            0..12, // Sony's DeAmountTranslator caps the amount before it reaches DAP.
            DsParam.DIALOGUE_ENHANCER_ENABLE,
        ),
        REVERB(
            "dolby_reverb",
            DsParam.REVERB_SUPPRESSION_AMOUNT,
            0..9,
            DsParam.REVERB_SUPPRESSION_ENABLE,
        ),
        STEREO("dolby_stereo", DsParam.STEREO_WIDENING_AMOUNT, 4..160),
    }

    companion object {
        const val TAG = "Dolby"
        const val PREF_ENABLE = "dolby_enable"
        const val PREF_PROFILE = "dolby_profile"
        const val PREF_PRESET = "dolby_preset"
        const val PREF_IEQ = "dolby_ieq"

        fun dlog(tag: String, msg: String) {
            if (Log.isLoggable(TAG, Log.DEBUG)) {
                Log.d(tag, msg)
            }
        }
    }
}
