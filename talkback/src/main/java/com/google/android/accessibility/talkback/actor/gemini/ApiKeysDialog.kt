/* Copyright 2026 can-talk contributors. SPDX-License-Identifier: Apache-2.0 */
package com.google.android.accessibility.talkback.actor.gemini

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.InputType
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.google.android.accessibility.talkback.R
import com.google.android.accessibility.utils.widget.KeyboardSafeEditText

/**
 * The same way to manage the API keys of every AI service. Without keys it asks for one. With keys
 * it lists them with their state; pressing one offers to delete it.
 *
 * @param service the name of the service in [ApiKeyRotation]
 * @param changed called after the keys change
 */
class ApiKeysDialog(
  private val context: Context,
  private val service: String,
  private val title: Int,
  private val message: Int,
  private val getKeyUrl: String,
  private val read: () -> List<String>,
  private val write: (List<String>) -> Unit,
  private val changed: () -> Unit,
  private val rotation: ApiKeyRotation = ApiKeyRotation.SHARED,
) {
  fun show() = if (read().isEmpty()) showAdd(fromList = false) else showList()

  private fun showList() {
    val keys = read()
    val inUse = rotation.choose(service, keys)
    val builder = AlertDialog.Builder(context)
      .setTitle(title)
      .setItems(keys.mapIndexed { index, key -> describe(index, key, key == inUse) }.toTypedArray()) { _, which ->
        showDelete(which, keys[which])
      }
      .setNegativeButton(R.string.chatgpt_btn_close, null)
    if (keys.size < ApiKeys.MAX_KEYS) {
      builder.setPositiveButton(R.string.api_keys_add) { _, _ -> showAdd(fromList = true) }
    }
    builder.show()
  }

  private fun describe(index: Int, key: String, inUse: Boolean): String {
    val name = context.getString(R.string.api_keys_item, index + 1, ApiKeys.ending(key))
    val state = when (rotation.state(service, key)) {
      ApiKeyRotation.State.LIMITED -> R.string.api_keys_state_limited
      ApiKeyRotation.State.REJECTED -> R.string.api_keys_state_rejected
      ApiKeyRotation.State.READY -> if (inUse) R.string.api_keys_state_in_use else return name
    }
    return context.getString(R.string.api_keys_item_with_state, name, context.getString(state))
  }

  private fun showDelete(index: Int, key: String) {
    AlertDialog.Builder(context)
      .setTitle(R.string.api_keys_delete_title)
      .setMessage(context.getString(R.string.api_keys_item, index + 1, ApiKeys.ending(key)))
      .setPositiveButton(R.string.api_keys_delete) { _, _ ->
        write(read() - key)
        rotation.forget(service, key)
        changed()
        toast(context.getString(R.string.api_keys_deleted))
        if (read().isNotEmpty()) showList()
      }
      .setNegativeButton(android.R.string.cancel) { _, _ -> showList() }
      .show()
  }

  private fun showAdd(fromList: Boolean) {
    // A visible password field, so that the key is not learned by the keyboard or offered as a
    // suggestion, but can still be read back after pasting it.
    val field = KeyboardSafeEditText(context).apply {
      inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
      isSingleLine = true
      setHint(R.string.gemini_api_key_hint)
    }
    // Lines the field up with the dialog's message.
    val padding = (24 * context.resources.displayMetrics.density).toInt()
    val container = FrameLayout(context).apply {
      setPadding(padding, 0, padding, 0)
      addView(field)
    }
    val several = context.getString(R.string.api_keys_several, ApiKeys.MAX_KEYS)
    AlertDialog.Builder(context)
      .setTitle(if (fromList) R.string.api_keys_add else title)
      .setMessage(if (fromList) several else context.getString(message) + "\n\n" + several)
      .setView(container)
      .setPositiveButton(R.string.gemini_api_key_save) { _, _ ->
        add(field.text?.toString().orEmpty())
        if (fromList) showList()
      }
      .setNeutralButton(R.string.gemini_api_key_get) { _, _ ->
        try {
          context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(getKeyUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
          // No browser. The message still names the address.
        }
      }
      .setNegativeButton(android.R.string.cancel) { _, _ -> if (fromList) showList() }
      .show()
  }

  private fun add(text: String) {
    val entered = ApiKeys.parse(text)
    val before = read()
    val after = (before + entered).distinct().take(ApiKeys.MAX_KEYS)
    val added = after.size - before.size
    if (added == 0) {
      toast(context.getString(
        if (entered.isEmpty()) R.string.api_keys_none_found else R.string.api_keys_already_saved))
      return
    }
    write(after)
    changed()
    toast(context.resources.getQuantityString(R.plurals.api_keys_added, added, added))
  }

  private fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

  companion object {
    /** The summary for several [keys], or [single] for just one. */
    fun summary(context: Context, keys: List<String>, single: Int): String =
      if (keys.size == 1) context.getString(single)
      else context.resources.getQuantityString(R.plurals.api_keys_summary, keys.size, keys.size)
  }
}
