package com.howdy.echowave.ui.update

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.howdy.echowave.R
import com.howdy.echowave.data.remote.update.LatestAppRelease
import com.howdy.echowave.data.remote.update.ReleaseUpdateRepository

/** Posts a local notification only; it never downloads or installs an APK. */
object UpdateNotifier {
    const val CHANNEL_ID = "app_updates"
    const val ACTION_DISMISS = "com.howdy.echowave.action.DISMISS_UPDATE"
    const val EXTRA_VERSION = "release_version"
    private const val NOTIFICATION_ID = 101

    fun permissionGranted(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "EchoWave updates", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Stable EchoWave release notifications"
                setShowBadge(false)
            },
        )
    }

    fun wasHandled(context: Context, release: LatestAppRelease): Boolean =
        ReleaseUpdateRepository(context).wasNotificationShown(release.version)

    @SuppressLint("MissingPermission")
    fun notifyIfAllowed(context: Context, release: LatestAppRelease): Boolean {
        if (!permissionGranted(context) || !NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        val repository = ReleaseUpdateRepository(context)
        if (repository.wasNotificationShown(release.version)) return false
        createChannel(context)

        val updateNow = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(Intent.ACTION_VIEW, Uri.parse(release.releaseUrl)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val dismiss = PendingIntent.getBroadcast(
            context,
            NOTIFICATION_ID + 1,
            Intent(context, UpdateDismissReceiver::class.java)
                .setAction(ACTION_DISMISS)
                .putExtra(EXTRA_VERSION, release.version),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("EchoWave update available")
            .setContentText("Version ${release.version}: ${release.summary}")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Version ${release.version}\n${release.summary}"))
            .setContentIntent(updateNow)
            .addAction(0, "Update Now", updateNow)
            .addAction(0, "Dismiss", dismiss)
            .setDeleteIntent(dismiss)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            repository.markNotificationShown(release.version)
            true
        }.getOrDefault(false)
    }
}

class UpdateDismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != UpdateNotifier.ACTION_DISMISS) return
        val version = intent.getStringExtra(UpdateNotifier.EXTRA_VERSION)?.takeIf(String::isNotBlank) ?: return
        ReleaseUpdateRepository(context).markNotificationDismissed(version)
        NotificationManagerCompat.from(context).cancel(101)
    }
}
