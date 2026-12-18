package com.fidluc.moneymanager.core.utils

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object NotificationUtils {

    const val CHANNEL_ID_DEFAULT = "default_channel_id"
    const val CHANNEL_NAME_DEFAULT = "General Notifications"
    const val CHANNEL_DESC_DEFAULT = "Default notification channel for app alerts and campaigns."

    /**
     * Creates standard notification channels (Required for Android 8.0+ / API 26+).
     * Call this in Application.onCreate() or on app startup.
     */
    fun createDefaultNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID_DEFAULT,
                CHANNEL_NAME_DEFAULT,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = CHANNEL_DESC_DEFAULT
                enableLights(true)
                enableVibration(true)
            }

            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    /**
     * Displays a local notification.
     * Architectural Note: This method is designed to be fully compatible with future
     * Firebase Cloud Messaging (FCM) campaign payloads. When FCM is integrated, 
     * remote message data (title, body, extras) can be passed directly into this function.
     */
    @SuppressLint("MissingPermission", "NotificationPermission")
    fun showNotification(
        context: Context,
        notificationId: Int,
        title: String,
        message: String,
        intent: Intent? = null,
        channelId: String = CHANNEL_ID_DEFAULT
    ) {
        // Ensure channel exists
        createDefaultNotificationChannel(context)

        // Verify runtime permission for API 33+ (POST_NOTIFICATIONS)
        if (!PermissionManager.hasNotificationPermission(context)) {
            AppLogger.w(
                "NotificationUtils",
                "Attempted to show notification without POST_NOTIFICATIONS permission."
            )
            return
        }

        val pendingIntent = intent?.let {
            PendingIntent.getActivity(
                context,
                notificationId,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val builder = NotificationCompat.Builder(context, channelId)
            // Uses standard Android info icon as fallback placeholder
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)

        pendingIntent?.let {
            builder.setContentIntent(it)
        }

        try {
            with(NotificationManagerCompat.from(context)) {
                notify(notificationId, builder.build())
                AppLogger.d(
                    "NotificationUtils",
                    "Notification shown successfully: ID=$notificationId"
                )
            }
        } catch (e: SecurityException) {
            AppLogger.e("NotificationUtils", "SecurityException when showing notification", e)
        }
    }
}
