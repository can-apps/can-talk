/* Copyright 2026 can-talk contributors. SPDX-License-Identifier: Apache-2.0 */
package com.google.android.accessibility.talkback.actor.gemini

import android.app.Application
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import com.google.android.accessibility.talkback.R
import com.google.android.accessibility.talkback.remote.NvdaRemoteActivity
import com.google.android.accessibility.utils.FormFactorUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
@Config(sdk = [34], application = Application::class, qualifiers = "es")
class ApiKeysDialogTest {
  private var keys = emptyList<String>()
  private var changes = 0
  private val rotation = ApiKeyRotation { 0L }

  private fun open() {
    FormFactorUtils.initialize(RuntimeEnvironment.getApplication())
    // Any screen with the app's theme.
    val activity = Robolectric.buildActivity(NvdaRemoteActivity::class.java).setup().get()
    ApiKeysDialog(activity, "x", R.string.title_pref_gemini_api_key, R.string.gemini_api_key_dialog_message,
      "https://example.com", { keys }, { keys = it }, { changes++ }, rotation).show()
    idle()
  }

  private fun idle() = shadowOf(Looper.getMainLooper()).idle()
  private fun dialog() = ShadowDialog.getLatestDialog() as AlertDialog
  private fun press(button: Int) { dialog().getButton(button).performClick(); idle() }
  private fun rows() = dialog().listView.adapter.let { a -> (0 until a.count).map { a.getItem(it).toString() } }
  private fun field(view: View = dialog().window!!.decorView): EditText? = when (view) {
    is EditText -> view
    is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { field(view.getChildAt(it)) }
    else -> null
  }

  @Test fun withoutKeysItAsksForOneDirectlyAndEndsAfterSaving() {
    open()
    field()!!.setText("uno1111 dos2222")
    press(AlertDialog.BUTTON_POSITIVE)
    assertEquals(listOf("uno1111", "dos2222"), keys)
    assertEquals(1, changes)
    assertFalse(dialog().isShowing)
  }

  @Test fun theListSaysEachKeysEndingAndStateButNotTheKey() {
    keys = listOf("secreta1111", "secreta2222", "secreta3333")
    rotation.limited("x", "secreta1111", 1000)
    rotation.rejected("x", "secreta3333")
    open()
    assertEquals(listOf("Clave 1, termina en 1111. Llegó a su límite", "Clave 2, termina en 2222. En uso",
      "Clave 3, termina en 3333. Rechazada por el servicio"), rows())
  }

  @Test fun addingAndDeletingReturnToTheList() {
    keys = listOf("uno1111")
    open()
    press(AlertDialog.BUTTON_POSITIVE)
    field()!!.setText("dos2222")
    press(AlertDialog.BUTTON_POSITIVE)
    assertEquals(2, rows().size)
    dialog().listView.performItemClick(null, 0, 0)
    idle()
    press(AlertDialog.BUTTON_POSITIVE)
    assertEquals(listOf("dos2222"), keys)
    assertEquals(1, rows().size)
    assertTrue(dialog().isShowing)
  }
}
