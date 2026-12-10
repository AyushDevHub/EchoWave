package com.howdy.echowave.data.download

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.howdy.echowave.EchoWaveApp

/** Handles cancel actions from download notifications. */
class DownloadCancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val key = intent.getStringExtra(DownloadNotifications.EXTRA_DOWNLOAD_KEY)
        if (key == null || action != DownloadNotifications.ACTION_CANCEL_DOWNLOAD) return

        val app = context.applicationContext
        if (app is EchoWaveApp) {
            app.container.downloadManager.cancelDownload(key)
        }
    }
}
