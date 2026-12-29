package com.google.android.accessibility.talkback.compositor.roledescription

import android.content.Context
import android.icu.text.RelativeDateTimeFormatter
import android.icu.text.RelativeDateTimeFormatter.Direction
import android.icu.text.RelativeDateTimeFormatter.RelativeUnit
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.google.android.accessibility.talkback.R
import com.google.android.accessibility.talkback.compositor.AccessibilityNodeFeedbackUtils
import com.google.android.accessibility.talkback.compositor.GlobalVariables
import com.google.android.accessibility.utils.XAppProfile
import com.google.android.accessibility.utils.XPostSummary
import java.util.Locale

/** Reads a post, notification, person, or trend of the X app as a whole; see [XAppProfile]. */
object XPostDescription {
  /** The counts in the row under the opened post, in order. */
  private val COUNTS =
    listOf(R.plurals.x_replies, R.plurals.x_reposts, R.plurals.x_likes, R.plurals.x_bookmarks)

  /** Returns what [node] says, or null if it isn't a stop that stands for others in X. */
  @JvmStatic
  fun describe(
    node: AccessibilityNodeInfoCompat,
    context: Context,
    globalVariables: GlobalVariables,
  ): List<CharSequence>? {
    if (!XAppProfile.isIn(node)) return null
    fun speech(part: XAppProfile.Node): CharSequence =
      AccessibilityNodeFeedbackUtils.getNodeTextDescription(
        XAppProfile.unwrap(part), context, globalVariables)

    val stop = XAppProfile.wrap(node)
    if (XAppProfile.isCard(stop)) {
      val summary =
        XAppProfile.summaryOf(stop) ?: return XAppProfile.readableNodes(stop).map(::speech).ifEmpty { null }
      return describeQuoting(stop, summary, context) ?: listOf(speech(summary))
    }
    val post = XAppProfile.openedPostOf(stop)?.takeIf { it.anchor == stop } ?: return null
    val content =
      (post.items - post.buttons.toSet()).flatMap(XAppProfile::readableNodes).map(::speech)
    val counts =
      post.buttons.zip(COUNTS).mapNotNull { (button, label) ->
        XAppProfile.countOf(button)?.let { count ->
          context.resources.getQuantityString(label, if (count == "1") 1 else 1000, count)
        }
      }
    return content + counts
  }

  /**
   * Reads a post that quotes another in the order in which the web shows it: who, when, and what,
   * and then the same of the quoted post. Null if it doesn't quote another.
   */
  private fun describeQuoting(
    card: XAppProfile.Node,
    summary: XAppProfile.Node,
    context: Context,
  ): List<CharSequence>? {
    val post = XPostSummary.parseQuoting(summary.description.toString()) ?: return null
    val locale = context.resources.configuration.locales[0]
    fun badge(badge: String) =
      if (badge in XPostSummary.words.verified) context.getString(R.string.x_verified) else badge
    // Who wrote the quoted post is in the summary, but its handle and age are not.
    val quoted =
      XAppProfile.quotedPostOf(card)?.takeIf { post.quoted.startsWith(it.name + ". ") }
    return listOf(
      post.reposted,
      post.name,
      badge(post.badge),
      post.affiliation,
      post.handle,
      XPostSummary.sentenceCase(post.age, locale),
      post.replyingTo,
      post.text,
      context.getString(R.string.x_quote),
    ) + (
      if (quoted == null) listOf(post.quoted)
      else listOf(
        quoted.name,
        badge(quoted.badge),
        quoted.handle,
        ago(quoted.age, locale),
        post.quoted.removePrefix(quoted.name + ". "),
      )
    ) + post.counts
  }

  private val SHORT_AGE = Regex("""(\d+) ?(\p{L}+)\.?""")

  /** Writes out ages such as 5h. Others, which are dates, are left as they are. */
  private fun ago(age: String, locale: Locale): String {
    val (count, letters) = SHORT_AGE.matchEntire(age)?.destructured ?: return age
    val unit =
      when (letters.lowercase(locale)) {
        "s" -> RelativeUnit.SECONDS
        "m", "min" -> RelativeUnit.MINUTES
        "h" -> RelativeUnit.HOURS
        "d" -> RelativeUnit.DAYS
        else -> return age
      }
    return RelativeDateTimeFormatter.getInstance(locale)
      .format(count.toDouble(), Direction.LAST, unit)
      .replaceFirstChar { it.titlecase(locale) }
  }
}
