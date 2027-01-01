/* Copyright 2026 can-talk contributors. SPDX-License-Identifier: Apache-2.0 */
package com.google.android.accessibility.talkback.actor.gemini

import android.content.SharedPreferences

/**
 * The API keys of one AI service, stored in one preference with a key per line. A single key is
 * stored as it always was, so keys saved by earlier versions, and their backups, keep working.
 */
object ApiKeys {
  const val MAX_KEYS = 10

  /** Keys are printable ASCII, so spaces, line breaks and invisible characters separate them. */
  private val SEPARATORS = Regex("[^\\x21-\\x7E]+")

  /** The different keys in [text], in order. */
  @JvmStatic
  fun parse(text: String?): List<String> =
    text.orEmpty().split(SEPARATORS).filter { it.isNotEmpty() }.distinct().take(MAX_KEYS)

  /** One key per line, as [parse] reads them. */
  @JvmStatic
  fun join(keys: List<String>): String = keys.joinToString("\n")

  fun read(prefs: SharedPreferences, preference: String): List<String> =
    parse(prefs.getString(preference, null))

  /** Saves [keys], or removes the preference when there are none. */
  fun write(prefs: SharedPreferences, preference: String, keys: List<String>) {
    val text = join(parse(join(keys)))
    val editor = prefs.edit()
    if (text.isEmpty()) editor.remove(preference) else editor.putString(preference, text)
    editor.apply()
  }

  /** The end of [key], which tells keys apart without reading a whole key aloud. */
  fun ending(key: String): String = key.takeLast(4)
}
