package com.google.android.accessibility.utils

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

/**
 * What X says in the summary of a post, such as "Ana. @ana. Verified. Quote. Luis. Hello. Ana added.
 * Look. 3 HOURS AGO. 2 likes": it tells the quoted post first, and the age at the end.
 */
object XPostSummary {
  /** The words of X that tell the parts of a summary apart, in every language it may be using. */
  class Words(
    val quote: Set<String>,
    /** What comes before the text of who quotes, with {name} for who it is. */
    val added: Set<String>,
    val promoted: Set<String>,
    val verified: Set<String>,
    /** All kinds of verified accounts. */
    val badges: Set<String>,
    /** What comes after the age of a post that was edited. */
    val edited: Set<String>,
  )

  @Volatile
  var words =
    Words(
      quote = setOf("Citar", "Quote"),
      added = setOf("{name} añadió", "{name} added"),
      promoted = setOf("Promocionado", "Promoted"),
      verified = setOf("Verificada", "Verified"),
      badges = setOf("Verificada", "Empresa verificada", "Cuenta gubernamental verificada",
        "Verified", "Verified Business", "Verified Governmental Account"),
      edited = setOf("Esta es la versión más reciente de este post", "This is the latest version of this post"),
    )
    private set

  /** Adds the words of the X app for the language in use. Slow, since it opens the app's package. */
  @JvmStatic
  fun loadWords(context: Context) {
    val resources =
      runCatching {
        val configuration = Configuration().apply { setLocale(Resources.getSystem().configuration.locales[0]) }
        context.createPackageContext(XAppProfile.PACKAGE, 0)
          .createConfigurationContext(configuration).resources
      }.getOrNull() ?: return
    fun word(name: String): String? {
      val id = resources.getIdentifier(name, "string", XAppProfile.PACKAGE)
      return if (id == 0) null else runCatching { resources.getString(id) }.getOrNull()
    }
    val old = words
    val verified = listOfNotNull(word("a11y_badge_verified"))
    words = Words(
      quote = old.quote + listOfNotNull(word("quote_post_a11y_label")),
      added = old.added + listOfNotNull(word("post_a11y_quote_added")).filter { NAME in it },
      promoted = old.promoted + listOfNotNull(word("promoted_without_advertiser")),
      verified = old.verified + verified,
      badges = old.badges + verified + listOfNotNull(
        word("a11y_badge_verified_business"), word("a11y_badge_verified_government")),
      edited = old.edited + listOf("edit_outdated_tweet_navigation_message", "tweet_accessibility_text_latest_edit").mapNotNull(::word)
        .map { it.removeSuffix(".") },
    )
  }

  private const val NAME = "{name}"
  private const val END = ". "
  /** What can come after the mark of a promoted post: its media, date, and counts. */
  private const val MAX_LENGTH_AFTER_PROMOTED = 120
  /** The longest list of people that a post can reply to, before the mark of a quote. */
  private const val MAX_LENGTH_BEFORE_QUOTE = 300
  private const val MAX_LENGTH_OF_AFFILIATION = 60

  private val HANDLE = Regex("""\. (@\w+)\. """)
  /** The age at the end, such as 3 HOURS AGO, NOW, 08 nov, or Nov 8, 2024, and the counts. */
  private val AGE_AND_COUNTS = Regex(
    """(?:^|\. )([\p{Lu}\p{M}\d ]*\p{Lu}[\p{Lu}\p{M}\d ]*|\d{1,2} \p{L}{3,4}\.?(?: \d{2,4})?|""" +
      """\p{L}{3,} \d{1,2}(?:, \d{4})?)((?:\. \d[\d.,]* ?\p{L}[^.]*)*)\.?$""")

  /** Whether [summary] is that of an ad. */
  fun isPromoted(summary: CharSequence?): Boolean {
    if (summary.isNullOrEmpty()) return false
    return words.promoted.any { word ->
      val index = summary.lastIndexOf(END + word)
      val end = index + END.length + word.length
      index >= 0 && summary.length - end <= MAX_LENGTH_AFTER_PROMOTED &&
        (end == summary.length || summary[end] == '.' || summary[end] == ' ')
    }
  }

  /** The parts of a post that quotes another. */
  class Quoting(
    /** Who reposted it, or empty. */
    val reposted: String,
    val name: String,
    val badge: String,
    /** The company that the account belongs to, or empty. */
    val affiliation: String,
    val handle: String,
    val age: String,
    /** Whom it replies to, or empty. */
    val replyingTo: String,
    val text: String,
    /** The name and the text of the quoted post. */
    val quoted: String,
    val counts: String,
  )

  /** Returns the parts of [summary], or null if it isn't of a post that quotes with text. */
  fun parseQuoting(summary: String): Quoting? {
    val handle = HANDLE.find(summary) ?: return null
    val head = summary.substring(0, handle.range.first)
    var rest = summary.substring(handle.range.last + 1)
    val badge = words.badges.firstOrNull { rest.startsWith(it + END) }.orEmpty()
    if (badge.isNotEmpty()) rest = rest.substring(badge.length + END.length)

    var affiliation = ""
    var replyingTo = ""
    var quoteWord = words.quote.firstOrNull { rest.startsWith(it + END) }
    if (quoteWord == null) {
      quoteWord = words.quote.firstOrNull { (END + it + END) in rest } ?: return null
      val before = rest.substringBefore(END + quoteWord + END)
      if ('@' in before && before.length <= MAX_LENGTH_BEFORE_QUOTE) replyingTo = before
      else if (badge.isNotEmpty() && before.length <= MAX_LENGTH_OF_AFFILIATION) affiliation = before
      else return null
      rest = rest.substring(before.length + END.length)
    }
    rest = rest.substring(quoteWord.length + END.length)

    // Who reposted it may come before the name, which can have periods of its own.
    var nameStart = 0
    while (true) {
      val name = head.substring(nameStart)
      for (added in words.added) {
        val mark = END + added.replace(NAME, name) + END
        val index = rest.indexOf(mark)
        if (index < 0) continue
        val tail = rest.substring(index + mark.length)
        val edited = words.edited.firstOrNull { END + it in tail }
        val own = if (edited == null) tail else tail.replaceFirst(END + edited, "")
        val end = AGE_AND_COUNTS.find(own)
        return Quoting(
          reposted = head.substring(0, nameStart).removeSuffix(END),
          name = name,
          badge = badge,
          affiliation = affiliation,
          handle = handle.groupValues[1],
          age = end?.groupValues?.get(1).orEmpty(),
          replyingTo = replyingTo,
          text = if (end == null) own else own.substring(0, end.range.first),
          quoted = rest.substring(0, index),
          counts =
            listOf(edited.orEmpty(), end?.groupValues?.get(2).orEmpty().removePrefix(END))
              .filter(String::isNotEmpty).joinToString(END),
        )
      }
      val next = head.indexOf(END, nameStart)
      if (next < 0) return null
      nameStart = next + END.length
    }
  }

  /** Writes ages such as 3 HOURS AGO as in a sentence. */
  fun sentenceCase(text: String, locale: Locale): String =
    if (text.any(Char::isLowerCase)) text
    else text.lowercase(locale).replaceFirstChar { it.titlecase(locale) }
}
