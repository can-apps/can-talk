/* Copyright 2026 can-talk contributors. SPDX-License-Identifier: Apache-2.0 */
package com.google.android.accessibility.talkback.actor.gemini

import android.content.SharedPreferences
import com.google.android.accessibility.talkback.actor.gemini.local.OnDeviceAiSettings

/** Groq uses its own key; choosing it never sends the Gemini key to another service. */
object GroqSettings {
  const val PROVIDER = "groq"
  const val PREF_KEY = "pref_groq_api_key"
  const val MODEL = "qwen/qwen3.8-27b"
  const val URL = "https://api.groq.com/openai/v1/chat/completions"
  const val GET_KEY_URL = "https://console.groq.com/keys"
  const val TERMS_URL = "https://console.groq.com/docs/legal"

  @JvmStatic
  fun isSelected(prefs: SharedPreferences): Boolean =
    prefs.getString(OnDeviceAiSettings.PREF_PROVIDER, OnDeviceAiSettings.PROVIDER_CLOUD) == PROVIDER

  /** The keys the user entered, in the order they are tried. */
  @JvmStatic
  fun userKeys(prefs: SharedPreferences): List<String> = ApiKeys.read(prefs, PREF_KEY)

  /** The first key the user entered, or an empty string. */
  @JvmStatic
  fun userKey(prefs: SharedPreferences): String = userKeys(prefs).firstOrNull().orEmpty()

  fun setUserKey(prefs: SharedPreferences, text: String) =
    ApiKeys.write(prefs, PREF_KEY, ApiKeys.parse(text))
}
