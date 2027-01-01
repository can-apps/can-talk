/* Copyright 2026 can-talk contributors. SPDX-License-Identifier: Apache-2.0 */
package com.google.android.accessibility.talkback.actor.gemini

import com.google.android.accessibility.talkback.actor.gemini.ApiKeyRotation.State
import com.google.android.accessibility.talkback.directtouch.FakeSharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ApiKeysTest {
  private var time = 0L
  private val rotation = ApiKeyRotation { time }

  @Test fun pastedKeysAreSeparatedCleanedAndNotRepeated() {
    assertEquals(listOf("a1", "b2", "c3"), ApiKeys.parse(" a1\r\nb2  a1\u200B\u00A0c3\n"))
    assertEquals(ApiKeys.MAX_KEYS, ApiKeys.parse((1..30).joinToString(" ") { "k$it" }).size)
    assertEquals(emptyList<String>(), ApiKeys.parse(null))
  }

  @Test fun aKeySavedByAnEarlierVersionIsRead() {
    val prefs = FakeSharedPreferences()
    prefs.edit().putString(GeminiApiKey.PREF_KEY, "old").apply()
    assertEquals(listOf("old"), GeminiApiKey.userKeys(prefs))
    ApiKeys.write(prefs, GeminiApiKey.PREF_KEY, listOf("old", "new"))
    assertEquals("old\nnew", GeminiApiKey.effectiveKey(prefs, "built-in"))
    ApiKeys.write(prefs, GeminiApiKey.PREF_KEY, emptyList())
    assertFalse(prefs.contains(GeminiApiKey.PREF_KEY))
  }

  @Test fun chatGptKeysAreSavedSeparately() {
    val prefs = FakeSharedPreferences()
    ChatGptAuthManager.setManualApiKey(prefs, "sk-a sk-b")
    assertEquals(listOf("sk-a", "sk-b"), ChatGptAuthManager.getManualApiKeys(prefs))
    assertEquals("sk-a", ChatGptAuthManager.getValidAccessToken(prefs))
  }

  @Test fun rotationSkipsLimitedKeysUntilTheirTimeAndNeverMixesServices() {
    val keys = listOf("a", "b")
    rotation.limited("x", "a", 1000)
    assertEquals("b", rotation.choose("x", keys))
    assertEquals("a", rotation.choose("y", keys))
    rotation.limited("x", "b", 5000)
    assertEquals("a", rotation.choose("x", keys))
    assertEquals(State.LIMITED, rotation.state("x", "a"))
    time = 1000
    assertEquals(State.READY, rotation.state("x", "a"))
    assertNull(rotation.choose("x", emptyList()))
  }

  @Test fun aLimitedKeyIsPreferredToARejectedOneAndForgettingStartsAfresh() {
    rotation.rejected("x", "a")
    rotation.limited("x", "b", 2 * ApiKeyRotation.LONG_WAIT_MS)
    assertEquals("b", rotation.choose("x", listOf("a", "b")))
    rotation.forget("x", "a")
    assertEquals("a", rotation.choose("x", listOf("a", "b")))
  }

  @Test fun waitsComeFromTheAnswer() {
    assertEquals(34500L, ApiKeyRotation.waitMillis("Please retry in 34.5s."))
    assertEquals(12000L, ApiKeyRotation.waitMillis("{\"retryDelay\": \"12s\"}"))
    assertEquals(60000L, ApiKeyRotation.waitMillis(null))
    assertEquals(ApiKeyRotation.LONG_WAIT_MS,
      ApiKeyRotation.waitMillis("GenerateRequestsPerDayPerProject retry in 5s"))
  }
}
