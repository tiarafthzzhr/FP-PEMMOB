package com.snapmap.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.snapmap.app.MainActivity
import com.snapmap.app.R

/** Channel & builder notifikasi SnapMap. */
object NotificationHelper {
    const val CHANNEL_TRIP = "trip_tracking"
    const val CHANNEL_REMINDER = "reminders"
    const val ID_TRIP = 1001
    const val ID_REMINDER = 1002

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_TRIP, context.getString(R.string.notif_channel_trip), NotificationManager.IMPORTANCE_LOW)
                .apply { description = context.getString(R.string.notif_channel_trip_desc) }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDER, context.getString(R.string.notif_channel_reminder), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.notif_channel_reminder_desc) }
        )
    }

    /** PendingIntent membuka aplikasi lewat deep link, mis. snapmap://camera. */
    private fun deepLink(context: Context, uri: String, requestCode: Int): PendingIntent {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri), context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun tripNotification(context: Context, tripId: Long, title: String, steps: Int, photoCount: Int): Notification {
        val endIntent = PendingIntent.getService(
            context, 2,
            Intent(context, TripTrackingService::class.java).setAction(TripTrackingService.ACTION_END_TRIP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, CHANNEL_TRIP)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notif_trip_title, title))
            .setContentText(context.getString(R.string.notif_trip_text, steps, photoCount))
            .setContentIntent(deepLink(context, "snapmap://trip/$tripId", 0))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .addAction(0, context.getString(R.string.fab_camera), deepLink(context, "snapmap://camera", 1))
            .addAction(0, context.getString(R.string.trip_end), endIntent)
            .build()
    }

    fun showNewPlaceReminder(context: Context, placeName: String?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val text = if (placeName != null) context.getString(R.string.notif_reminder_text_place, placeName)
        else context.getString(R.string.notif_reminder_text)
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDER)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notif_reminder_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(deepLink(context, "snapmap://camera", 3))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(ID_REMINDER, notification)
    }
}
