package com.howdy.echowave.data.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.howdy.echowave.R

/** Creates and manages the download notification channel. */
object DownloadNotifications {
    const val CHANNEL_ID = "echowave_downloads"
    const val ACTION_CANCEL_DOWNLOAD = "com.howdy.echowave.action.CANCEL_DOWNLOAD"
    const val ACTION_RETRY_DOWNLOAD = "com.howdy.echowave.action.RETRY_DOWNLOAD"
    const val EXTRA_DOWNLOAD_KEY = "download_key"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        manager.runCatching {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.download_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.download_channel_description)
                setShowBadge(false)
                setLockscreenVisibility(android.app.Notification.VISIBILITY_PRIVATE)
            }
            manager.createNotificationChannel(channel)
        }.onFailure { error ->
            android.util.Log.w("DownloadNotifications", "Notification channel unavailable", error)
        }
    }
}
