package com.google.android.accessibility.talkback

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.google.android.accessibility.talkback.compositor.AccessibilityFocusEventInterpretation
import com.google.android.accessibility.talkback.compositor.Compositor
import com.google.android.accessibility.talkback.compositor.EventInterpretation
import com.google.android.accessibility.talkback.compositor.rule.EventTypeViewAccessibilityFocusedFeedbackRule
import com.google.android.accessibility.talkback.menurules.NodeMenuRuleProcessor
import com.google.android.accessibility.utils.AccessibilityNodeInfoUtils
import com.google.android.accessibility.utils.Logger
import com.google.android.accessibility.utils.output.SpeechControllerImpl
import com.google.android.accessibility.utils.traversal.OrderedTraversalStrategy

/**
 * Lists where swiping stops in the active window, to audit how an app behaves:
 * `adb shell dumpsys activity service TalkBackService focus_order`.
 */
object FocusOrderDump {
  @JvmStatic
  fun dump(
    service: AccessibilityService,
    compositor: Compositor?,
    menus: NodeMenuRuleProcessor?,
    speech: SpeechControllerImpl?,
    logger: Logger,
  ) {
    val root = AccessibilityNodeInfoUtils.toCompat(service.rootInActiveWindow)
    if (root == null) {
      logger.log("%s", "No active window")
    } else {
      logger.log("%s", "Focus order of ${root.packageName}:")
      OrderedTraversalStrategy(root)
        .dumpTree()
        .filter(AccessibilityNodeInfoUtils::shouldFocusNode)
        .forEachIndexed { index, node -> logger.log("%s", describe(index, node, compositor, menus)) }
    }
    logger.log("%s", "Latest speech, oldest first:")
    speech?.recentUtterances?.forEach { logger.log("%s", "  \"$it\"") }
  }

  private fun describe(
    index: Int,
    node: AccessibilityNodeInfoCompat,
    compositor: Compositor?,
    menus: NodeMenuRuleProcessor?,
  ): String {
    val bounds = Rect().also(node::getBoundsInScreen)
    val focused = if (node.isAccessibilityFocused) "*" else " "
    val actions = menus?.getActionTitles(node).orEmpty()
    return "$focused$index ${bounds.toShortString()} \"${speechFor(node, compositor)}\"" +
      if (actions.isEmpty()) "" else " actions=$actions"
  }

  private fun speechFor(node: AccessibilityNodeInfoCompat, compositor: Compositor?): CharSequence? {
    val type = AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED
    val interpretation = EventInterpretation(type)
    interpretation.accessibilityFocusInterpretation = AccessibilityFocusEventInterpretation(type)
    interpretation.setReadOnly()
    @Suppress("DEPRECATION") val event = AccessibilityEvent.obtain(type)
    event.packageName = node.packageName
    event.className = node.className
    // Working the speech out moves the container title to the node's, so put it back after.
    val containerTitle = EventTypeViewAccessibilityFocusedFeedbackRule.currentContainerTitle
    return try {
      compositor?.getFeedback(event, node, interpretation)?.ttsOutput()?.orElse("")
    } catch (e: RuntimeException) {
      "error: $e"
    } finally {
      EventTypeViewAccessibilityFocusedFeedbackRule.currentContainerTitle = containerTitle
    }
  }
}
