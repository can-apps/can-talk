package com.google.android.accessibility.talkback.contextmenu

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.google.android.accessibility.talkback.R
import com.google.android.accessibility.talkback.utils.NotificationUtils

/**
 * Explains how to let CAN Talk open its settings on Xiaomi phones. The steps are spoken, and kept in
 * a notification that opens CAN Talk's page in the phone's settings. CAN Talk can't open that page
 * itself, since the phone would drop it too, but it opens when the user taps the notification.
 */
internal object BackgroundWindowsHelp {
  private const val NOTIFICATION_ID = 0x0BAC7A1E

  /** Shows the notification, and returns what to speak. */
  @JvmStatic
  fun show(context: Context): String {
    val steps = context.getString(R.string.settings_not_opened_xiaomi)
    if (!NotificationUtils.canShowNotifications(context)) return steps
    val manager = context.getSystemService(NotificationManager::class.java) ?: return steps
    val appPage =
      Intent(
          Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
          Uri.fromParts("package", context.packageName, null),
        )
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val title = context.getString(R.string.settings_not_opened_notification_title)
    val text = context.getString(R.string.settings_not_opened_notification_text)
    manager.notify(
      NOTIFICATION_ID,
      NotificationUtils.createDefaultNotificationBuilder(context)
        .setTicker(title)
        .setContentTitle(title)
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setContentIntent(
          PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            appPage,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
          )
        )
        .build(),
    )
    return steps + " " + context.getString(R.string.settings_not_opened_see_notification)
  }

  /** Removes the notification, once the settings could be opened. */
  fun dismiss(context: Context) {
    context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
  }
}
