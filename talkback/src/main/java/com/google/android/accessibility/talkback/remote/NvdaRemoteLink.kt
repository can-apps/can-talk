/* Copyright 2026 CAN Talk contributors. SPDX-License-Identifier: Apache-2.0 */
package com.google.android.accessibility.talkback.remote

import java.net.URLDecoder

/**
 * A link that NVDA's Remote Access copies: `nvdaremote://host:port?key=KEY&mode=MODE`. The mode is
 * the one that whoever receives the link takes: `leader` or `master` controls the computer,
 * `follower` or `slave` is controlled by it. Links come from other people's messages, so anything
 * that is not exactly of that form is refused. Adapted from SandFly.
 */
internal class NvdaRemoteLink private constructor(
  val endpoint: NvdaRemoteEndpoint,
  val key: String,
  /** Whether this phone would control the computer, which is all that CAN Talk does. */
  val controlsComputer: Boolean,
) {
  // Never let an accidental diagnostic expose the key.
  override fun toString() = "NvdaRemoteLink"

  companion object {
    private const val SCHEME = "nvdaremote://"
    private const val DEFAULT_PORT = "6837"
    private const val MAX_LINK = 4096
    private const val MAX_TEXT = 20_000
    private const val MAX_TRIED = 10
    private val LINK = Regex("nvdaremote://[^\\s\"'<>]+", RegexOption.IGNORE_CASE)
    private val BAD_ESCAPE = Regex("%(?![0-9a-fA-F]{2})")

    /** Punctuation that ends a sentence or encloses a link rather than belonging to it. */
    private const val TRAILING = ".,;:!?)]}>"

    /** The first valid link in [text], which may be a whole message, or null. */
    fun find(text: CharSequence?): NvdaRemoteLink? =
      LINK.findAll(text?.take(MAX_TEXT) ?: "").take(MAX_TRIED).firstNotNullOfOrNull {
        parse(it.value.trimEnd { char -> char in TRAILING }) ?: parse(it.value)
      }

    fun parse(link: String): NvdaRemoteLink? {
      if (link.length > MAX_LINK || !link.startsWith(SCHEME, ignoreCase = true) || '#' in link) return null
      val rest = link.substring(SCHEME.length)
      if ('?' !in rest) return null
      val address = rest.substringBefore('?').removeSuffix("/")
      val endpoint = NvdaRemoteEndpoint.parse(address, DEFAULT_PORT) ?: return null
      val parameters = HashMap<String, String>()
      for (part in rest.substringAfter('?').split('&').filter { it.isNotEmpty() }) {
        val name = decode(part.substringBefore('=')) ?: return null
        val value = decode(part.substringAfter('=', "")) ?: return null
        if (parameters.put(name, value) != null) return null
      }
      // The key is kept exactly as it is, as when it is typed.
      val key = parameters["key"]?.takeIf { it.isNotBlank() && it.length <= 1024 } ?: return null
      val controls = when (parameters["mode"]?.lowercase()) {
        "leader", "master" -> true
        "follower", "slave" -> false
        else -> return null
      }
      return NvdaRemoteLink(endpoint, key, controls)
    }

    private fun decode(text: String): String? {
      if (BAD_ESCAPE.containsMatchIn(text)) return null
      return URLDecoder.decode(text, "UTF-8").takeIf { '\uFFFD' !in it }
    }
  }
}
