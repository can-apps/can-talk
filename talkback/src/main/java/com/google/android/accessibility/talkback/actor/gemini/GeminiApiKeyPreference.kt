/*
 * Copyright 2026 Backtalk contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 */

package com.google.android.accessibility.talkback.actor.gemini

import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.google.android.accessibility.talkback.BuildConfig
import com.google.android.accessibility.talkback.R
import com.google.android.accessibility.utils.SharedPreferencesUtils

/** The "Gemini API keys" preference in Automatic descriptions settings. */
object GeminiApiKeyPreference {

  /** Sets up the preference, if the [fragment] has it. */
  @JvmStatic
  fun setUp(fragment: PreferenceFragmentCompat) {
    val preference = fragment.findPreference<Preference>(GeminiApiKey.PREF_KEY) ?: return
    updateSummary(preference)
    preference.setOnPreferenceClickListener {
      val context = fragment.requireContext()
      val prefs = SharedPreferencesUtils.getSharedPreferences(context)
      ApiKeysDialog(
        context,
        ApiKeyRotation.GEMINI,
        R.string.title_pref_gemini_api_key,
        R.string.gemini_api_key_dialog_message,
        GeminiApiKey.GET_KEY_URL,
        read = { GeminiApiKey.userKeys(prefs) },
        write = { GeminiApiKey.setUserKey(prefs, ApiKeys.join(it)) },
        changed = { updateSummary(preference) },
      ).show()
      true
    }
  }

  private fun updateSummary(preference: Preference) {
    val context = preference.context
    val keys = GeminiApiKey.userKeys(SharedPreferencesUtils.getSharedPreferences(context))
    preference.summary = when {
      keys.isNotEmpty() ->
        ApiKeysDialog.summary(context, keys, R.string.summary_pref_gemini_api_key_set)
      BuildConfig.GEMINI_API_KEY.isNotBlank() ->
        context.getString(R.string.summary_pref_gemini_api_key_built_in)
      else -> context.getString(R.string.summary_pref_gemini_api_key_not_set)
    }
  }
}
