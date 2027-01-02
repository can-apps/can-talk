package com.google.android.accessibility.talkback.focusmanagement

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.google.android.accessibility.talkback.Feedback
import com.google.android.accessibility.talkback.Pipeline
import com.google.android.accessibility.talkback.focusmanagement.record.FocusActionInfo
import com.google.android.accessibility.utils.AccessibilityEventListener
import com.google.android.accessibility.utils.AccessibilityNodeInfoUtils
import com.google.android.accessibility.utils.Performance.EVENT_ID_UNTRACKED
import com.google.android.accessibility.utils.Performance.EventId
import com.google.android.libraries.accessibility.utils.log.LogUtils

/**
 * Moves the focus to Send when WhatsApp starts to record a voice message. The microphone that was
 * activated goes away and the focus lands on Pause, so a double tap to finish would pause instead.
 *
 * It only moves the focus that came to Pause on its own, right after something else was activated,
 * and once, so Pause can still be reached by swiping or touching it.
 */
class VoiceMessageFocus(
  private val service: AccessibilityService,
  private val pipeline: Pipeline.FeedbackReturner,
) : AccessibilityEventListener {
  private val handler = Handler(Looper.getMainLooper())
  private var activatedAt: Long? = null

  /** Called before [node] is activated. */
  fun onActivating(node: AccessibilityNodeInfoCompat) {
    handler.removeCallbacksAndMessages(null)
    activatedAt =
      SystemClock.uptimeMillis().takeIf {
        node.packageName?.toString() in PACKAGES && !isRecordingControl(node)
      }
  }

  override fun getEventTypes(): Int = AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED

  override fun onAccessibilityEvent(event: AccessibilityEvent, eventId: EventId?) {
    val since = activatedAt ?: return
    // Any move of the focus makes a pending one pointless.
    handler.removeCallbacksAndMessages(null)
    if (SystemClock.uptimeMillis() - since > MAX_START_MS) {
      activatedAt = null
      return
    }
    if (event.packageName?.toString() !in PACKAGES) return
    val node = AccessibilityNodeInfoUtils.toCompat(event.source) ?: return
    if (!isRecordingControl(node)) return
    activatedAt = null
    if (idOf(node) in PAUSE_IDS) moveToSend(node, MAX_TRIES)
  }

  /** Focuses Send, which can appear a moment after Pause. */
  private fun moveToSend(pause: AccessibilityNodeInfoCompat, tries: Int) {
    if (!pause.refresh() || !pause.isAccessibilityFocused) return
    val send = findSend(pause.packageName)
    if (send != null) {
      val info =
        FocusActionInfo.builder().setSourceAction(FocusActionInfo.ENSURE_ON_SCREEN).build()
      val moved = pipeline.returnFeedback(EVENT_ID_UNTRACKED, Feedback.focus(send, info))
      LogUtils.d(TAG, "Recording started, focus moved to Send=%b", moved)
    } else if (tries > 0) {
      handler.postDelayed({ moveToSend(pause, tries - 1) }, RETRY_MS)
    }
  }

  private fun findSend(packageName: CharSequence): AccessibilityNodeInfoCompat? {
    val root = AccessibilityNodeInfoUtils.toCompat(service.rootInActiveWindow) ?: return null
    return SEND_IDS.firstNotNullOfOrNull { id ->
      root.findAccessibilityNodeInfosByViewId("$packageName:id/$id")?.firstOrNull {
        it.isVisibleToUser && AccessibilityNodeInfoUtils.shouldFocusNode(it)
      }
    }
  }

  private fun isRecordingControl(node: AccessibilityNodeInfoCompat): Boolean {
    val id = idOf(node) ?: return false
    return id in PAUSE_IDS || id.startsWith("voice_note_draft")
  }

  private fun idOf(node: AccessibilityNodeInfoCompat): String? =
    node.viewIdResourceName?.substringAfter(":id/", "")

  private companion object {
    const val TAG = "VoiceMessageFocus"
    val PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")
    val PAUSE_IDS =
      setOf("voice_note_draft_pause_resume_btn", "voice_note_draft_stop_btn_v2", "ptt_stop_button")
    val SEND_IDS = listOf("draft_send_v2", "voice_note_draft_send_btn", "send")
    /** From activating the microphone until the focus reaches Pause. */
    const val MAX_START_MS = 3000L
    const val RETRY_MS = 100L
    const val MAX_TRIES = 10
  }
}
