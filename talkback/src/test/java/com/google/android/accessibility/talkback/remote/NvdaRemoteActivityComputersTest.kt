/* Copyright 2026 CAN Talk contributors. SPDX-License-Identifier: Apache-2.0 */
package com.google.android.accessibility.talkback.remote

import android.app.Application
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.appcompat.app.AlertDialog
import com.google.android.accessibility.talkback.R
import com.google.android.accessibility.utils.FormFactorUtils
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NvdaRemoteActivityComputersTest {

  @Test
  fun savedComputersButtonOpensTheList() {
    FormFactorUtils.initialize(RuntimeEnvironment.getApplication())
    val activity = Robolectric.buildActivity(NvdaRemoteActivity::class.java).setup().get()
    val label = activity.getString(R.string.nvda_computers_title)
    val button = findButton(activity.window.decorView, label)
    assertNotNull("No button labelled $label", button)
    assertTrue(button!!.performClick())
    settle()
    val dialog = ShadowDialog.getLatestDialog() as? AlertDialog
    assertNotNull("The saved computers list did not open", dialog)
    assertTrue(dialog!!.isShowing)
  }

  @Test
  fun savedComputersOpenAfterUnlockingEvenIfTheLockWasRememberedWhileDisconnected() {
    FormFactorUtils.initialize(RuntimeEnvironment.getApplication())
    val activity = Robolectric.buildActivity(NvdaRemoteActivity::class.java).setup().get()
    // Locking with "disconnect" ends the session and stops listening for the unlock.
    NvdaRemoteConnection::class.java.getDeclaredField("screenLocked").apply { isAccessible = true }
      .setBoolean(NvdaRemoteConnection, true)
    try {
      findButton(activity.window.decorView, activity.getString(R.string.nvda_computers_title))!!.performClick()
      settle()
      val dialog = ShadowDialog.getLatestDialog() as? AlertDialog
      assertNotNull("The saved computers list did not open", dialog)
      assertTrue(dialog!!.isShowing)
    } finally {
      NvdaRemoteConnection.refreshScreenLock()
    }
  }

  private fun settle() {
    repeat(3) {
      shadowOf(Looper.getMainLooper()).idle()
      NvdaRemoteComputersStore.WORKER.submit {}.get()
      shadowOf(Looper.getMainLooper()).idle()
    }
  }

  private fun findButton(view: View, label: String): Button? {
    if (view is Button && view.text.toString().equals(label, ignoreCase = true)) return view
    if (view is ViewGroup) for (index in 0 until view.childCount) findButton(view.getChildAt(index), label)?.let { return it }
    return null
  }
}
