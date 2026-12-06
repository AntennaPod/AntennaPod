package de.danoeh.antennapod.wearos

import android.app.Notification
import android.content.Context
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import de.danoeh.antennapod.ui.notifications.R as NotificationsR

object NotificationUtils {
    const val CHANNEL_ID_DOWNLOADING = "downloading"
    const val ID_DOWNLOADING = 1

    fun createChannels(context: Context) {
        NotificationManagerCompat.from(context).createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID_DOWNLOADING, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(context.getString(NotificationsR.string.notification_channel_downloading))
                .build()
        )
    }

    fun createDownloadNotification(context: Context, title: String): Notification {
        return NotificationCompat.Builder(context, CHANNEL_ID_DOWNLOADING)
            .setSmallIcon(R.drawable.ic_watch_download)
            .setContentTitle(title)
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }
}
