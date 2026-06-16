package com.syncalarm.app.fcm

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.syncalarm.app.alarm.AlarmForegroundService
import com.syncalarm.app.alarm.AlarmScheduler
import com.syncalarm.app.sync.RingingController
import com.syncalarm.core.storage.AlarmStore
import com.syncalarm.data.auth.SessionProvider
import com.syncalarm.data.rest.SyncApiClient
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * WS 미연결(앱 종료 등) 시 해제/스누즈를 전달받는 FCM 백업 경로(PRD F5.2). data 메시지로 alarmId/firedAt 수신.
 * (활성화에는 google-services.json + google-services 플러그인 필요 — 미설정 시 inert.)
 */
@AndroidEntryPoint
class SyncFcmService : FirebaseMessagingService() {

    @Inject lateinit var store: AlarmStore
    @Inject lateinit var scheduler: AlarmScheduler
    @Inject lateinit var ringing: RingingController
    @Inject lateinit var session: SessionProvider
    @Inject lateinit var api: SyncApiClient

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val alarmId = data["alarmId"] ?: return
        val firedAt = data["firedAt"] ?: return
        when (data["type"]) {
            "dismiss" -> scope.launch {
                store.markDismissed(alarmId, firedAt, data["byDeviceId"])
                store.get(alarmId)?.let { scheduler.scheduleNext(it) }
                if (ringing.isActive(alarmId, firedAt)) {
                    AlarmForegroundService.stop(applicationContext)
                    ringing.notifyDismissed(alarmId, firedAt)
                }
            }
            // snooze 처리는 후속
        }
    }

    override fun onNewToken(token: String) {
        val deviceId = session.session?.deviceId ?: return
        scope.launch { runCatching { api.updateDeviceFcmToken(deviceId, token) } }
    }
}
