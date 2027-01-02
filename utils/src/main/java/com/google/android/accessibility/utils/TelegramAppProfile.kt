package com.google.android.accessibility.utils

import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat

/** What the official Telegram apps do differently from what they tell Android. */
object TelegramAppProfile {
  private const val PACKAGE_PREFIX = "org.telegram."
  private const val VIEW_CLASS = "android.view.View"

  @JvmStatic
  fun isTelegram(packageName: CharSequence?): Boolean =
    packageName != null && packageName.startsWith(PACKAGE_PREFIX)

  /**
   * The action that submits the text of [info]. Telegram sets no action on its message field, so
   * Android fills in "done", which only hides the keyboard. The field still sends on "send",
   * whether or not "send with Enter" is on in Telegram.
   */
  @JvmStatic
  fun submitAction(info: EditorInfo): Int {
    val action = info.imeOptions and EditorInfo.IME_MASK_ACTION
    val filledInByAndroid =
      action == EditorInfo.IME_ACTION_DONE &&
        info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
    val isMultiLineText =
      info.inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
        info.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0
    return if (isTelegram(info.packageName) && filledInByAndroid && isMultiLineText) {
      EditorInfo.IME_ACTION_SEND
    } else {
      action
    }
  }

  /**
   * Whether [node] is a button like Telegram's send button, which is wider than the circle it draws
   * and ignores touches outside the circle, its own middle included. It does act on ACTION_CLICK.
   * Telegram gives it no id and translates its label, but it is a bare view with only a label,
   * unlike messages, which have text.
   */
  @JvmStatic
  fun ignoresTouchInTheMiddle(node: AccessibilityNodeInfoCompat): Boolean =
    isTelegram(node.packageName) &&
      node.className?.toString() == VIEW_CLASS &&
      node.isClickable &&
      node.childCount == 0 &&
      node.text.isNullOrEmpty() &&
      !node.contentDescription.isNullOrEmpty()
}
