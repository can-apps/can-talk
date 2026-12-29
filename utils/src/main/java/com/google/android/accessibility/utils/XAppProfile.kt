package com.google.android.accessibility.utils

import android.graphics.Rect
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat

/**
 * How the X (Twitter) app is navigated: every post, notification, person, or trend is one stop, and
 * the buttons inside it are actions of that stop instead of stops of their own.
 *
 * X shows its lists in two shapes:
 * - A card: an item of a list that can be clicked, with its buttons inside. For posts, X adds a
 *   first child that covers the card and holds a summary of the post, and puts most of the buttons
 *   in the card's custom actions, but leaves the buttons focusable too.
 *   Ads and suggested people have one more view around the card.
 * - The opened post: its author, text, date, and buttons are separate items of the list, with
 *   nothing around them. Its text stands for all of it.
 *
 * Both are found by their structure, since the app has no useful resource IDs and is localized.
 *
 * Ads in the lists are not stops, but touching one still reads it.
 */
object XAppProfile {
  const val PACKAGE = "com.twitter.android"

  /** The buttons under a post: at least reply, repost, like, and share. */
  private const val MIN_BUTTONS_IN_ROW = 4
  private const val MAX_DEPTH = 40
  private const val MAX_LABEL_LENGTH = 80

  /** The part of an accessibility node used here, so that the rules can be tested without one. */
  interface Node {
    val packageName: String?
    val isImage: Boolean
    val isEditable: Boolean
    val isVisible: Boolean
    val isClickable: Boolean
    val isLongClickable: Boolean
    val isScreenReaderFocusable: Boolean
    val isScrollable: Boolean
    /** Whether this holds an Android view inside Compose, as ads are. */
    val isNativeView: Boolean
    val hasCustomActions: Boolean
    val text: CharSequence?
    val description: CharSequence?
    val clickLabel: CharSequence?
    val left: Int
    val top: Int
    val right: Int
    val parent: Node?
    val children: List<Node>
  }

  /** The opened post: [anchor] is the item that stands for [items], which end with [buttons]. */
  class OpenedPost(val anchor: Node, val items: List<Node>, val buttons: List<Node>)

  /** Something in a card or in the opened post that can be clicked, and its name. */
  class Action(val node: Node, val label: String)

  @JvmStatic
  fun isIn(node: AccessibilityNodeInfoCompat?): Boolean =
    node != null && PACKAGE.contentEquals(node.packageName ?: "")

  /** Whether [node] is part of another stop, which reads it and offers its action. */
  @JvmStatic
  fun isFolded(node: AccessibilityNodeInfoCompat): Boolean = isIn(node) && isFolded(wrap(node))

  /**
   * What to focus when [node] is touched and nothing around it is a stop: the text of the opened
   * post that it is a part of, or the ad that it is in.
   */
  @JvmStatic
  fun findAnchor(node: AccessibilityNodeInfoCompat?): AccessibilityNodeInfoCompat? {
    if (!isIn(node)) return null
    cardAround(wrap(node!!))?.takeIf(::isAd)?.let { return unwrap(it) }
    return generateSequence(wrap(node)) { it.parent }
      .take(MAX_DEPTH)
      .firstNotNullOfOrNull(::openedPostOf)
      ?.let { unwrap(it.anchor) }
  }

  /**
   * Whether [node] is a card that is on screen although X says that it isn't: it can keep saying so
   * after the card scrolls in, and the whole post would be skipped. Either something in the card is
   * visible, or the items before and after it are.
   */
  @JvmStatic
  fun isCardOnScreen(node: AccessibilityNodeInfoCompat): Boolean {
    if (!isIn(node) || !node.isClickable) return false
    val list = node.parent?.takeIf { it.isScrollable } ?: return false
    if (isShown(node)) return true
    val items = (0 until list.childCount).mapNotNull(list::getChild)
    return isBetweenShown(items.indexOf(node), items.size) { isShown(items[it]) }
  }

  /**
   * Whether the place of [node], a card that has the focus, is on the screen. X can say that it
   * isn't visible for seconds after a scroll, when it can already be read, opened, and acted on.
   */
  @JvmStatic
  fun isFocusOnScreen(node: AccessibilityNodeInfoCompat): Boolean {
    if (!isIn(node) || !node.isClickable) return false
    val list = node.parent?.takeIf { it.isScrollable && it.isVisibleToUser } ?: return false
    val bounds = Rect().also(node::getBoundsInScreen)
    return !bounds.isEmpty && Rect.intersects(bounds, Rect().also(list::getBoundsInScreen))
  }

  private fun isShown(node: AccessibilityNodeInfoCompat) =
    node.isVisibleToUser ||
      (0 until node.childCount).any { node.getChild(it)?.isVisibleToUser == true }

  /** Whether some item before [index], and some after it, of [count] items is shown. */
  fun isBetweenShown(index: Int, count: Int, isShown: (Int) -> Boolean): Boolean =
    index >= 0 && (index + 1 until count).any(isShown) && (index - 1 downTo 0).any(isShown)

  /**
   * Whether [node] holds the tabs of a screen side by side. Reading past the end of a list must not
   * change to the next tab.
   */
  @JvmStatic
  fun isTabPager(node: AccessibilityNodeInfoCompat): Boolean {
    if (!isIn(node)) return false
    val collection = node.collectionInfo ?: return false
    if (collection.rowCount != 1 || collection.columnCount <= 1) return false
    val root = AccessibilityNodeInfoUtils.getRoot(node) ?: return false
    val bounds = Rect().also(node::getBoundsInScreen)
    return bounds.height() * 2 > Rect().also(root::getBoundsInScreen).height()
  }

  /**
   * An ad on the screen in [list], to go on from when there is nothing else on it. The last one,
   * unless [backward].
   */
  @JvmStatic
  fun findAdOnScreen(
    list: AccessibilityNodeInfoCompat,
    backward: Boolean,
  ): AccessibilityNodeInfoCompat? {
    if (!isIn(list)) return null
    val ads =
      wrap(list).children.mapNotNull { item ->
        (if (item.isClickable) item else cardHeldBy(item))?.takeIf { it.isVisible && isAd(it) }
      }
    return (if (backward) ads.firstOrNull() else ads.lastOrNull())?.let(::unwrap)
  }

  /** Whether [node] is a post, all of which have actions, so that they need not be looked for. */
  @JvmStatic
  fun isPost(node: AccessibilityNodeInfoCompat): Boolean =
    isIn(node) && wrap(node).let { it.hasCustomActions && it.isPostCard() }

  @JvmStatic fun wrap(node: AccessibilityNodeInfoCompat): Node = CompatNode(node)

  @JvmStatic
  fun unwrap(node: Node): AccessibilityNodeInfoCompat = (node as CompatNode).compat

  fun isFolded(node: Node): Boolean {
    if (node.packageName != PACKAGE || node.isEditable) return false
    val card = cardAround(node)
    if (card != null && (card != node || isAd(card))) return true
    if (isLeftover(node)) return true
    // Some parts of the opened post, such as its author, look like cards.
    val opened =
      generateSequence(node) { it.parent }.take(MAX_DEPTH).firstNotNullOfOrNull(::openedPostOf)
    return opened != null && opened.anchor != node
  }

  /**
   * The card that [node] is or is in. The outermost one, since a card can hold a list of its own,
   * such as the images of a post.
   */
  fun cardAround(node: Node): Node? {
    var card: Node? = null
    var current: Node = node
    for (depth in 0 until MAX_DEPTH) {
      val parent = current.parent ?: break
      if (parent.isScrollable && !current.isScrollable) {
        if (current.isClickable) card = current else cardHeldBy(current)?.let { card = it }
      }
      current = parent
    }
    return card
  }

  /** The card that is all there is in [item], an item of a list. */
  private fun cardHeldBy(item: Node): Node? =
    item.children.singleOrNull()?.takeIf { it.isClickable && !it.isScrollable }

  /** Whether [card] is an ad: one from outside X, or a promoted post. */
  fun isAd(card: Node): Boolean =
    card.parent?.isNativeView == true || XPostSummary.isPromoted(summaryOf(card)?.description)

  /** The post that [card], a post, quotes. */
  class QuotedPost(val name: String, val badge: String, val handle: String, val age: String)

  /** Returns who wrote the post that [card] quotes, and when, if that is on the screen. */
  fun quotedPostOf(card: Node): QuotedPost? {
    val words = XPostSummary.words
    val parts = quoteIn(card)?.children?.drop(1) ?: return null
    val texts = parts.mapNotNull { it.text?.toString() }
    val handle = texts.indexOfFirst { it.startsWith("@") }
    if (handle < 1) return null
    return QuotedPost(
      name = texts[0],
      badge = parts.firstNotNullOfOrNull { part ->
        part.description?.toString()?.takeIf { it in words.badges }
      }.orEmpty(),
      handle = texts[handle],
      age = texts.getOrNull(handle + 1)?.takeIf { it.startsWith("·") }?.drop(1)?.trim().orEmpty(),
    )
  }

  /** The part of [node] that holds the post that it quotes. */
  private fun quoteIn(node: Node, depth: Int = 0): Node? {
    if (depth > MAX_DEPTH) return null
    if (node.children.firstOrNull()?.description?.toString() in XPostSummary.words.quote) return node
    return node.children.firstNotNullOfOrNull { quoteIn(it, depth + 1) }
  }

  /** Whether [link], in [card], is a whole text of the quoted post, which just opens that post. */
  fun isTextOfQuote(card: Node, link: CharSequence): Boolean =
    quoteIn(card)?.let(::leaves)?.any { normalize(it.text) == normalize(link) } == true

  /** The items that X puts after an ad, over it: its menu button, and an empty one. */
  private fun leftoversOf(card: Node): List<Node> {
    val holder = card.parent?.takeIf { it.isNativeView } ?: return emptyList()
    val siblings = holder.parent?.children ?: return emptyList()
    return siblings.drop(siblings.indexOf(holder) + 1).takeWhile(::isBareButton)
  }

  private fun isBareButton(node: Node) = node.isClickable && node.children.isEmpty()

  /** Whether [node] goes with the ad before it, or is an item as wide as its list with no name. */
  private fun isLeftover(node: Node): Boolean {
    if (!isBareButton(node)) return false
    val list = node.parent?.takeIf { it.isScrollable } ?: return false
    if (!node.isImage && nameOf(node).isEmpty() && node.left == list.left && node.right == list.right) {
      return true
    }
    val siblings = list.children
    return siblings.take(siblings.indexOf(node).coerceAtLeast(0)).lastOrNull { !isBareButton(it) }
      ?.let { it.isNativeView && cardHeldBy(it) != null } == true
  }

  /** Whether [node] is a card with buttons in it, unlike a tab or a plain row. */
  fun isCard(node: Node): Boolean =
    node.packageName == PACKAGE &&
      node.isClickable &&
      (summaryOf(node) != null || hasButton(node)) &&
      cardAround(node) == node

  /** The opened post that [item], an item of the list it is in, belongs to. */
  fun openedPostOf(item: Node): OpenedPost? {
    val list = item.parent?.takeIf { it.isScrollable } ?: return null
    val siblings = list.children
    // Not by their tops, which differ while the row is partly behind the bar under the list.
    fun isInRow(node: Node) = isRowButton(node) && (node.right - node.left) * 2 < list.right - list.left
    var rowStart = 0
    var rowEnd = 0
    while (rowEnd - rowStart < MIN_BUTTONS_IN_ROW) {
      rowStart = (rowEnd until siblings.size).firstOrNull { isInRow(siblings[it]) } ?: break
      rowEnd = rowStart
      while (rowEnd < siblings.size && isInRow(siblings[rowEnd])) rowEnd++
    }
    if (rowEnd - rowStart < MIN_BUTTONS_IN_ROW) {
      // The row of a long post is not in the list until it scrolls in, but its author tells it.
      if (siblings.indices.none { isAuthorOfOpenedPost(siblings, it) }) return null
      rowStart = siblings.size
      rowEnd = siblings.size
    }
    // The posts that it replies to come before it, as cards.
    val start = siblings.subList(0, rowStart).indexOfLast { it.hasCustomActions && it.isPostCard() } + 1
    val items = siblings.subList(start, rowEnd)
    if (item !in items) return null
    val anchor =
      items.firstOrNull {
        it.isVisible && it.isScreenReaderFocusable && !it.isClickable && !it.text.isNullOrBlank()
      } ?: return null
    return OpenedPost(anchor, items, siblings.subList(rowStart, rowEnd))
  }

  /** The author of the opened post has its menu button beside it, as another item of the list. */
  private fun isAuthorOfOpenedPost(siblings: List<Node>, index: Int): Boolean {
    val author = siblings[index]
    return author.isClickable && author.children.firstOrNull()?.isImage == true &&
      siblings.drop(index + 1).take(2).any {
        isBareButton(it) && it.text.isNullOrBlank() && !it.description.isNullOrBlank() &&
          it.left >= author.right
      }
  }

  private fun isRowButton(node: Node) = node.isClickable && node.isLongClickable && !node.isImage

  private fun Node.isPostCard() = isClickable && summaryOf(this) != null

  /** The child in which X puts everything that a post says, or null if [card] isn't a post. */
  fun summaryOf(card: Node): Node? =
    card.children.firstOrNull()?.takeIf {
      // The bounds leave out what is off screen, not always at once, so compare only the width.
      !it.description.isNullOrBlank() && !it.isClickable && it.children.isEmpty() &&
        it.left == card.left && it.right == card.right
    }

  /**
   * The nodes of [root], a card without a summary or an item of the opened post, whose text or
   * description is to be read, in order. Buttons are read only if they show text, such as Follow,
   * which tells whether the user follows someone; one that is only an icon is just an action.
   * Images and videos, which can be held too, are read, except the icons of an ad.
   */
  fun readableNodes(root: Node): List<Node> {
    val result = ArrayList<Node>()
    val isAd = root.parent?.isNativeView == true
    fun visit(node: Node, inButton: Boolean, depth: Int) {
      if (depth > MAX_DEPTH) return
      val button = inButton || (node.isClickable && !node.isLongClickable && (isAd || !node.isImage) &&
        !(node == root && isCard(node)))
      if (!node.description.isNullOrBlank()) {
        // Profile pictures are described as a group too, and the text beside them has the names.
        if (!button && !hasButton(node)) result += node
        return
      }
      if (!node.text.isNullOrBlank()) result += node
      node.children.forEach { visit(it, button, depth + 1) }
    }
    visit(root, inButton = false, depth = 0)
    val seen = HashSet<String>()
    return result.filter { seen.add(normalize(it.description ?: it.text)) }
  }

  private fun hasButton(node: Node): Boolean =
    node.children.any { it.isClickable || hasButton(it) }

  /** The number that [button], in the row under the opened post, shows, or null if none. */
  fun countOf(button: Node): String? = leaves(button).firstNotNullOfOrNull { leaf ->
    leaf.text?.let(::normalize)?.takeIf(::isCount)
  }

  /** The buttons in [card] that are not in [existing], the names of its custom actions. */
  fun actionsOfCard(card: Node, existing: Collection<String>, openQuote: String): List<Action> {
    val isPost = summaryOf(card) != null
    val known = existing.map(::normalize).toSet()
    val texts = leaves(card).mapNotNull { it.text?.let(::normalize) }.toSet()
    val found = ArrayList<Action>()
    val isAd = card.parent?.isNativeView == true
    val quote = quoteIn(card)
    for (button in buttonsIn(card) + leftoversOf(card)) {
      if (button == quote) {
        found += Action(button, openQuote)
        continue
      }
      // Every text of an ad opens it, as the ad itself does.
      if (isAd && !button.text.isNullOrBlank()) continue
      val isPicture = button.isImage && normalize(button.description) in texts
      // X's own actions include every button of the row under a post.
      val isInRow =
        isPost && known.size >= MIN_BUTTONS_IN_ROW && isRowButton(button) &&
          leaves(button).all { it.text.isNullOrBlank() || isCount(normalize(it.text)) }
      if (isPicture || isInRow) continue
      val label = labelOf(button)
      if (label.isNotEmpty() && label !in known && normalize(nameOf(button)) !in known) {
        found += Action(button, label)
      }
    }
    return numberRepeated(found)
  }

  /** The buttons of [post], those of the row under it first. */
  fun actionsOfOpenedPost(post: OpenedPost, openProfile: String): List<Action> {
    val found = post.buttons.mapTo(ArrayList()) { Action(it, labelOf(it)) }
    for (item in post.items - post.buttons.toSet()) {
      val isAuthor = item.isClickable && item.children.firstOrNull()?.isImage == true
      if (isAuthor) {
        // The picture opens the same profile.
        found += Action(item, openProfile)
        continue
      }
      if (item.isClickable && item.isVisible) found += Action(item, labelOf(item))
      buttonsIn(item).mapTo(found) { Action(it, labelOf(it)) }
    }
    return numberRepeated(found.filter { it.label.isNotEmpty() && it.node.isVisible })
  }

  private fun buttonsIn(root: Node): List<Node> {
    val result = ArrayList<Node>()
    fun visit(node: Node, depth: Int) {
      if (depth > MAX_DEPTH) return
      for (child in node.children) {
        if (child.isClickable && child.isVisible) result += child
        visit(child, depth + 1)
      }
    }
    visit(root, 0)
    return result
  }

  private fun labelOf(button: Node): String {
    val clickLabel = normalize(button.clickLabel)
    val label = clickLabel.ifEmpty { nameOf(button) }
    return if (label.length <= MAX_LABEL_LENGTH) label
    else label.take(MAX_LABEL_LENGTH).trimEnd() + "…"
  }

  /** What [button] says: its description, that of its icon, or its text, without any count. */
  private fun nameOf(button: Node): String {
    val leaves = leaves(button)
    val texts = leaves.mapNotNull { leaf ->
      leaf.text?.let(::normalize)?.takeIf { it.isNotEmpty() && !isCount(it) }
    }
    val descriptions = leaves.mapNotNull { leaf ->
      leaf.description?.let(::normalize)?.takeIf(String::isNotEmpty)
    }
    return (texts.ifEmpty { descriptions.take(1) }).distinct().joinToString(", ")
  }

  private fun leaves(root: Node): List<Node> {
    val result = ArrayList<Node>()
    fun visit(node: Node, depth: Int) {
      if (depth > MAX_DEPTH) return
      if (!node.text.isNullOrBlank() || !node.description.isNullOrBlank()) result += node
      node.children.forEach { visit(it, depth + 1) }
    }
    visit(root, 0)
    return result
  }

  /** Tells apart actions of the same name, such as those of several images. */
  private fun numberRepeated(actions: List<Action>): List<Action> {
    val totals = actions.groupingBy { it.label }.eachCount()
    val used = HashMap<String, Int>()
    return actions.map {
      if (totals[it.label] == 1) return@map it
      val number = (used[it.label] ?: 0) + 1
      used[it.label] = number
      Action(it.node, "${it.label} $number")
    }
  }

  /** Whether [text] is a count such as 87, 1.4K, or 25,5 mil, in any script's digits. */
  private fun isCount(text: String) =
    text.firstOrNull()?.isDigit() == true && text.length <= 8 && text.count(Char::isLetter) <= 3

  private fun normalize(text: CharSequence?): String =
    text?.toString()?.replace(WHITESPACE, " ")?.trim().orEmpty()

  private val WHITESPACE = Regex("[\\s\\p{Z}]+")

  private class CompatNode(val compat: AccessibilityNodeInfoCompat) : Node {
    override val packageName get() = compat.packageName?.toString()
    override val isImage get() = "android.widget.ImageView".contentEquals(compat.className ?: "")
    override val isEditable get() = compat.isEditable
    override val isVisible get() = AccessibilityNodeInfoUtils.isVisible(compat)
    override val isClickable get() = AccessibilityNodeInfoUtils.isClickable(compat)
    override val isLongClickable get() = AccessibilityNodeInfoUtils.isLongClickable(compat)
    override val isScreenReaderFocusable get() = compat.isScreenReaderFocusable
    override val isScrollable by lazy { AccessibilityNodeInfoUtils.isScrollable(compat) }
    override val hasCustomActions get() =
      AccessibilityNodeInfoUtils.getCustomActions(compat).isNotEmpty()
    override val text get() = AccessibilityNodeInfoUtils.getText(compat)
    override val description get() = compat.contentDescription
    override val clickLabel get() =
      compat.actionList
        .firstOrNull { it.id == AccessibilityNodeInfoCompat.ACTION_CLICK }
        ?.label
    override val isNativeView get() = compat.className?.endsWith("ViewHolder") == true
    override val left get() = bounds.left
    override val top get() = bounds.top
    override val right get() = bounds.right
    private val bounds: Rect by lazy { Rect().also(compat::getBoundsInScreen) }
    override val parent by lazy { compat.parent?.let(::CompatNode) }
    override val children by lazy {
      // The page of an ad has nothing to read, and can be large.
      if (Role.getRole(compat) == Role.ROLE_WEB_VIEW) emptyList()
      else (0 until compat.childCount).mapNotNull { compat.getChild(it)?.let(::CompatNode) }
    }

    override fun equals(other: Any?) = other is CompatNode && other.compat == compat

    override fun hashCode() = compat.hashCode()
  }
}
