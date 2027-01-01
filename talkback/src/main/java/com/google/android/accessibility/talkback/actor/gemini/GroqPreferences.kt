/* Copyright 2026 can-talk contributors. SPDX-License-Identifier: Apache-2.0 */
package com.google.android.accessibility.talkback.actor.gemini

import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.google.android.accessibility.talkback.R
import com.google.android.accessibility.utils.SharedPreferencesUtils

/** The separate Groq credential in Automatic descriptions. */
object GroqPreferences {
  @JvmStatic
  fun setUp(fragment: PreferenceFragmentCompat) {
    val preference = fragment.findPreference<Preference>(GroqSettings.PREF_KEY) ?: return
    refreshUi(fragment)
    preference.setOnPreferenceClickListener {
      val context = fragment.requireContext()
      val prefs = SharedPreferencesUtils.getSharedPreferences(context)
      ApiKeysDialog(
        context,
        GroqSettings.PROVIDER,
        R.string.title_pref_groq_api_key,
        R.string.groq_api_key_message,
        GroqSettings.GET_KEY_URL,
        read = { GroqSettings.userKeys(prefs) },
        write = { GroqSettings.setUserKey(prefs, ApiKeys.join(it)) },
        changed = { refreshUi(fragment) },
      ).show()
      true
    }
  }

  @JvmStatic
  fun refreshUi(fragment: PreferenceFragmentCompat) {
    val context = fragment.context ?: return
    val keys = GroqSettings.userKeys(SharedPreferencesUtils.getSharedPreferences(context))
    fragment.findPreference<Preference>(GroqSettings.PREF_KEY)?.summary =
      if (keys.isEmpty()) context.getString(R.string.groq_api_key_not_set)
      else ApiKeysDialog.summary(context, keys, R.string.groq_api_key_set)
  }
}
