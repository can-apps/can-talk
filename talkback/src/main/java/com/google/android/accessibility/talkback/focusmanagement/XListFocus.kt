package com.google.android.accessibility.talkback.focusmanagement

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.google.android.accessibility.utils.AccessibilityNodeInfoUtils
import com.google.android.accessibility.utils.XAppProfile
import kotlin.math.abs

/**
 * The last post focused in the X app. X can take a post off the screen for a moment while its list
 * settles after a scroll, and the focus goes with it. Focus must then come back to that post, or go
 * on from its place, instead of starting again from the top of the screen.
 *
 * X also builds its screens anew on Back, so the posts that were opened are remembered too, to
 * return to them.
 */
object XListFocus {
  private const val MAX_DEPTH = 40
  /** Enough to tell posts apart, without the counts and the age, which change. */
  private const val IDENTITY_LENGTH = 80
  private const val MAX_OPENED = 20
  private const val MAX_SEARCHED_NODES = 400

  private var item: AccessibilityNodeInfoCompat? = null
  private var list: AccessibilityNodeInfoCompat? = null
  private var identity: String? = null
  private var top = 0

  /** The posts whose screens led to the current one, the last one at the end. */
  private val opened = ArrayDeque<String>()
  /** Whether something was activated since the last focus, which can open another screen. */
  private var activated = false

  /** Remembers [node], which has just been focused. */
  @JvmStatic
  fun onFocused(node: AccessibilityNodeInfoCompat) {
    item = null
    list = null
    activated = false
    if (!XAppProfile.isIn(node)) return
    // The outermost list, since a carousel in it can scroll away.
    list =
      generateSequence(node.parent) { it.parent }
        .take(MAX_DEPTH)
        .lastOrNull { it.isScrollable && !XAppProfile.isTabPager(it) } ?: return
    item = node
    identity = identityOf(node)
    top = topOf(node)
  }

  @JvmStatic
  fun onNodeAction(actionId: Int) {
    // Custom actions, such as Open profile, have resource IDs.
    if (item != null && (actionId == AccessibilityNodeInfoCompat.ACTION_CLICK || actionId > 0xFFFFFF)) {
      activated = true
    }
  }

  /**
   * Returns the post to focus instead of [node], which was chosen since the screen changed: the one
   * that had the focus, or the one that was opened before if the user went back to its screen.
   */
  @JvmStatic
  fun findReturnTarget(node: AccessibilityNodeInfoCompat): AccessibilityNodeInfoCompat? {
    if (!XAppProfile.isIn(node)) return null
    val current = identity?.takeIf { item != null }
    if (current != null && identityOf(node) == current) return null
    // What was activated can be over the post, such as a menu, so don't look for it then.
    if (activated && current != null) {
      opened.addLast(current)
      if (opened.size > MAX_OPENED) opened.removeFirst()
      return null
    }
    val root = AccessibilityNodeInfoUtils.getRoot(node) ?: return null
    if (current != null) findPost(root, current)?.let { return it }
    return opened.lastOrNull()?.let { findPost(root, it) }?.also { opened.removeLast() }
  }

  private fun findPost(root: AccessibilityNodeInfoCompat, identity: String): AccessibilityNodeInfoCompat? {
    val queue = ArrayDeque(listOf(root))
    var searched = 0
    while (queue.isNotEmpty() && searched++ < MAX_SEARCHED_NODES) {
      val node = queue.removeFirst()
      // The text of the opened post, which stands for it, can't be clicked.
      if (identityOf(node) == identity && isStop(node)) return node
      if (!node.isClickable) {
        (0 until node.childCount).mapNotNullTo(queue, node::getChild)
      }
    }
    return null
  }

  /** Whether the list that had the focus is still on the active window. */
  @JvmStatic
  fun isListOnScreen(service: AccessibilityService): Boolean {
    val list = list ?: return false
    return service.rootInActiveWindow?.windowId == list.windowId &&
      list.refresh() &&
      list.isVisibleToUser
  }

  /** The post that had the focus, if it is there again. */
  @JvmStatic
  fun findItem(): AccessibilityNodeInfoCompat? {
    val item = item ?: return null
    if (item.refresh() && identityOf(item) == identity && isStop(item)) return item
    if (identity == null) return null
    return stops().firstOrNull { identityOf(it) == identity }
  }

  /** The post to go on from: the one that had the focus, or else the nearest to its place. */
  @JvmStatic
  fun findPivot(): AccessibilityNodeInfoCompat? =
    findItem()
      ?: stops().minByOrNull { abs(topOf(it) - top) }
      ?: list?.let { XAppProfile.findAdOnScreen(it, /* backward= */ false) }

  private fun stops(): List<AccessibilityNodeInfoCompat> {
    val list = list ?: return emptyList()
    return (0 until list.childCount).mapNotNull(list::getChild).filter(::isStop)
  }

  private fun isStop(node: AccessibilityNodeInfoCompat) =
    AccessibilityNodeInfoUtils.shouldFocusNode(node)

  private fun topOf(node: AccessibilityNodeInfoCompat) =
    Rect().also(node::getBoundsInScreen).top

  private fun identityOf(node: AccessibilityNodeInfoCompat): String? =
    (node.contentDescription
        ?: node.text
        ?: node.takeIf { it.childCount > 0 }?.getChild(0)?.contentDescription)
      ?.take(IDENTITY_LENGTH)
      ?.toString()
}
