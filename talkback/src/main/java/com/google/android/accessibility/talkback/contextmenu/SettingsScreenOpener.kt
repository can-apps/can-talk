package com.google.android.accessibility.talkback.contextmenu

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.MainThread
import androidx.annotation.StringRes
import androidx.annotation.VisibleForTesting
import com.google.android.accessibility.talkback.R
import com.google.android.accessibility.talkback.preference.TalkBackPreferencesActivity
import com.google.android.libraries.accessibility.utils.log.LogUtils

/**
 * Opens CAN Talk's settings from the service and says so if they do not open. Xiaomi's Android
 * drops screens opened from the background, without an error, unless the user allows the app to
 * open them, so the menu item would seem to do nothing.
 */
class SettingsScreenOpener(
  private val application: Application,
  private val startActivity: (Intent) -> Unit,
  private val onNotOpened: (Int) -> Unit,
) {
  private val handler = Handler(Looper.getMainLooper())
  private var waiting = false

  private val lifecycle =
    object : Application.ActivityLifecycleCallbacks {
      override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        if (activity is TalkBackPreferencesActivity) {
          stopWaiting()
          BackgroundWindowsHelp.dismiss(application)
        }
      }

      override fun onActivityStarted(activity: Activity) {}

      override fun onActivityResumed(activity: Activity) {}

      override fun onActivityPaused(activity: Activity) {}

      override fun onActivityStopped(activity: Activity) {}

      override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

      override fun onActivityDestroyed(activity: Activity) {}
    }

  private val timedOut = Runnable { notOpened() }

  /** Opens [intent], which must create a new [TalkBackPreferencesActivity]. */
  @MainThread
  fun open(intent: Intent) {
    stopWaiting()
    waiting = true
    application.registerActivityLifecycleCallbacks(lifecycle)
    handler.postDelayed(timedOut, MAX_WAIT_MS)
    try {
      startActivity(intent)
    } catch (e: RuntimeException) {
      LogUtils.w(TAG, "Cannot open the settings: %s", e)
      notOpened()
    }
  }

  private fun notOpened() {
    stopWaiting()
    LogUtils.w(TAG, "The settings did not open")
    onNotOpened(messageFor(Build.MANUFACTURER))
  }

  private fun stopWaiting() {
    if (!waiting) return
    waiting = false
    handler.removeCallbacks(timedOut)
    application.unregisterActivityLifecycleCallbacks(lifecycle)
  }

  companion object {
    private const val TAG = "SettingsScreenOpener"

    /** Well over what a slow phone takes to create the screen. */
    @VisibleForTesting internal const val MAX_WAIT_MS = 4000L

    /** Xiaomi, Redmi and POCO phones all report Xiaomi as the manufacturer. */
    @VisibleForTesting
    @StringRes
    internal fun messageFor(manufacturer: String?): Int =
      if (manufacturer.equals("Xiaomi", ignoreCase = true)) {
        R.string.settings_not_opened_xiaomi
      } else {
        R.string.settings_not_opened
      }
  }
}
