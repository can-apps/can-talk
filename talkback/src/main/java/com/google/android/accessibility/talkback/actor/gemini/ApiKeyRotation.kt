/* Copyright 2026 can-talk contributors. SPDX-License-Identifier: Apache-2.0 */
package com.google.android.accessibility.talkback.actor.gemini

import android.os.SystemClock

/**
 * Chooses which of the keys of an AI service to use. A key that reached its usage limit, or that
 * the service rejected, is left aside for a while and the next key of the same service is used.
 * Nothing here ever moves a request to another service. The state is kept only in memory.
 */
class ApiKeyRotation(private val now: () -> Long = SystemClock::elapsedRealtime) {
  enum class State { READY, LIMITED, REJECTED }

  private data class Id(val service: String, val key: String)

  private class Block(val state: State, val until: Long, val groqLimit: GroqRateLimit?)

  private val blocks = HashMap<Id, Block>()
  private val working = HashMap<String, String>()

  /**
   * The key to use now: the last one that worked or the next available one. When none is
   * available, the one whose limit ends first. Null only when there are no [keys].
   */
  @Synchronized
  fun choose(service: String, keys: List<String>): String? =
    nextAvailable(service, keys, emptySet())
      ?: keys.minWithOrNull(compareBy({ state(service, it) }, { remainingMillis(service, it) }))

  /** The next key that is available and not in [tried], or null. */
  @Synchronized
  fun nextAvailable(service: String, keys: List<String>, tried: Set<String>): String? {
    val first = keys.indexOf(working[service]).coerceAtLeast(0)
    return (keys.drop(first) + keys.take(first))
      .firstOrNull { it !in tried && state(service, it) == State.READY }
  }

  @Synchronized
  fun state(service: String, key: String): State {
    val id = Id(service, key)
    val block = blocks[id] ?: return State.READY
    if (block.until > now()) return block.state
    blocks.remove(id)
    return State.READY
  }

  /** How long [key] is still left aside, or 0. */
  @Synchronized
  fun remainingMillis(service: String, key: String): Long =
    blocks[Id(service, key)]?.let { (it.until - now()).coerceAtLeast(0) } ?: 0

  /** What Groq said about the limit that [key] reached, while it lasts. */
  @Synchronized
  fun groqLimit(service: String, key: String): GroqRateLimit? =
    if (state(service, key) == State.LIMITED) blocks[Id(service, key)]?.groqLimit else null

  @JvmOverloads
  @Synchronized
  fun limited(service: String, key: String, waitMillis: Long, groqLimit: GroqRateLimit? = null) {
    blocks[Id(service, key)] = Block(State.LIMITED, now() + waitMillis, groqLimit)
  }

  @Synchronized
  fun rejected(service: String, key: String) {
    blocks[Id(service, key)] = Block(State.REJECTED, now() + LONG_WAIT_MS, null)
  }

  @Synchronized
  fun worked(service: String, key: String) {
    blocks.remove(Id(service, key))
    working[service] = key
  }

  /** Forgets [key], so that it starts afresh if it is added again. */
  @Synchronized
  fun forget(service: String, key: String) {
    blocks.remove(Id(service, key))
    if (working[service] == key) working.remove(service)
  }

  companion object {
    const val GEMINI = "gemini"

    /** Shared, so that settings show the keys that requests left aside. */
    @JvmField val SHARED = ApiKeyRotation()

    /** For a daily or account limit, or a rejected key, when the service gives no better time. */
    const val LONG_WAIT_MS = 60 * 60_000L
    private const val DEFAULT_WAIT_MS = 60_000L
    private val RETRY_DELAY =
      Regex("""(?:retry in |"retryDelay"\s*:\s*")([0-9]+(?:\.[0-9]+)?)s""", RegexOption.IGNORE_CASE)
    private val LONG_LIMIT =
      Regex("PerDay|per day|insufficient_quota|billing_hard_limit", RegexOption.IGNORE_CASE)

    /** How long to leave a key aside after the 429 answer with this [body]. */
    @JvmStatic
    fun waitMillis(body: String?): Long {
      val text = body.orEmpty().take(16_384)
      if (LONG_LIMIT.containsMatchIn(text)) return LONG_WAIT_MS
      val seconds = RETRY_DELAY.find(text)?.groupValues?.get(1)?.toDoubleOrNull()
      return seconds?.let { (it * 1000).toLong().coerceIn(1_000, LONG_WAIT_MS) } ?: DEFAULT_WAIT_MS
    }
  }
}
