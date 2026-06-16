package com.syncalarm.app.alarm

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.syncalarm.app.ringing.RingingActivity
import com.syncalarm.app.sync.RingingController
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * 발령 중 사운드를 재생하고 full-screen intent 알림으로 RingingActivity를 띄우는 포그라운드 서비스.
 * FGS 타입은 mediaPlayback(Android 14 의무 선언). Windows의 AlarmPlayer + RingingWindow 기동 대응.
 */
@AndroidEntryPoint
class AlarmForegroundService : Service() {

    @Inject lateinit var player: AlarmSoundPlayer
    @Inject lateinit var ringing: RingingController

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            AlarmIntents.ACTION_STOP -> {
                player.stop()
                ringing.clear()
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            else -> {
                val alarmId = intent?.getStringExtra(AlarmIntents.EXTRA_ALARM_ID)
                val firedAt = intent?.getStringExtra(AlarmIntents.EXTRA_FIRED_AT)
                if (alarmId == null || firedAt == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val label = intent.getStringExtra(AlarmIntents.EXTRA_LABEL).orEmpty()
                ringing.setActive(alarmId, firedAt) // 타 기기 해제 매칭용
                ServiceCompat.startForeground(
                    this,
                    AlarmNotifications.FGS_NOTIFICATION_ID,
                    buildNotification(alarmId, firedAt, label),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
                player.start()
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        player.stop()
        ringing.clear()
        super.onDestroy()
    }

    private fun buildNotification(alarmId: String, firedAt: String, label: String): Notification {
        val fullScreen = Intent(this, RingingActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmIntents.EXTRA_FIRED_AT, firedAt)
            putExtra(AlarmIntents.EXTRA_LABEL, label)
        }
        val pi = PendingIntent.getActivity(
            this,
            AlarmIntents.requestCode(alarmId),
            fullScreen,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, AlarmNotifications.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(label.ifEmpty { "알람" })
            .setContentText("알람이 울리고 있습니다")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .build()
    }

    companion object {
        fun start(context: Context, alarmId: String, firedAt: String, label: String) {
            val intent = Intent(context, AlarmForegroundService::class.java).apply {
                action = AlarmIntents.ACTION_FIRE
                putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId)
                putExtra(AlarmIntents.EXTRA_FIRED_AT, firedAt)
                putExtra(AlarmIntents.EXTRA_LABEL, label)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, AlarmForegroundService::class.java).apply {
                action = AlarmIntents.ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
