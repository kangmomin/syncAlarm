package com.syncalarm.app.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

/** 알람 발령용 알림 채널/상수. 소리는 MediaPlayer(USAGE_ALARM)가 직접 재생하므로 채널 사운드는 끈다. */
object AlarmNotifications {
    const val CHANNEL_ID = "alarm"
    const val FGS_NOTIFICATION_ID = 1001

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "알람",
            NotificationManager.IMPORTANCE_HIGH, // full-screen intent + heads-up 위해 HIGH
        ).apply {
            description = "알람 발령"
            setSound(null, null) // 중복 방지: 소리는 앱이 직접 재생
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }
}
