package com.syncalarm.app.sync

import android.content.Context
import com.syncalarm.app.alarm.AlarmForegroundService
import com.syncalarm.app.alarm.AlarmScheduler
import com.syncalarm.app.alarm.MissedAlarmRecovery
import com.syncalarm.core.storage.AlarmStore
import com.syncalarm.data.auth.SessionProvider
import com.syncalarm.data.sync.SyncEngine
import com.syncalarm.data.ws.SyncSocket
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 실시간 동기화 오케스트레이션. WS 콜백 배선 + 초기/재연결 동기화 + 타 기기 해제 시 발령 정지.
 * Windows AlarmCoordinator의 동기화 부분 대응(발령/복구는 별도).
 */
@Singleton
class AppSyncManager @Inject constructor(
    @ApplicationContext context: Context,
    private val socket: SyncSocket,
    private val syncEngine: SyncEngine,
    private val store: AlarmStore,
    private val scheduler: AlarmScheduler,
    private val session: SessionProvider,
    private val ringing: RingingController,
    private val recovery: MissedAlarmRecovery,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var started = false

    fun start() {
        if (started) return
        started = true

        socket.onConnectionChanged = { connected ->
            if (connected) scope.launch { syncSafely() } // 재연결 시 누락분 당겨오기(F2)
        }
        socket.onAlarmUpdated = { alarm ->
            scope.launch {
                store.upsert(alarm)
                scheduler.rescheduleAll()
            }
        }
        socket.onDismiss = { d ->
            if (d.byDeviceId != myDeviceId()) onRemoteDismiss(d.alarmId, d.firedAt, d.byDeviceId)
        }
        socket.onSnooze = { /* 스누즈 UI는 후속 단계 */ }

        // 인증과 무관하게: 놓친 회차 복구(E9) + 로컬 예약 재설치
        scope.launch {
            scheduler.rescheduleAll()
            recovery.recoverOnce(appContext)
        }

        if (session.isAuthenticated) {
            scope.launch { syncSafely() } // 시작 시 초기 동기화(F2/F7)
            socket.start()
        }
    }

    fun stop() = socket.stop()

    private fun myDeviceId(): String = session.session?.deviceId ?: ""

    private suspend fun syncSafely() {
        // best-effort: 오프라인이면 로컬 스케줄로 계속 동작
        runCatching {
            syncEngine.sync()
            scheduler.rescheduleAll()
        }
    }

    private fun onRemoteDismiss(alarmId: String, firedAt: String, byDeviceId: String) {
        scope.launch {
            store.markDismissed(alarmId, firedAt, byDeviceId)
            store.get(alarmId)?.let { scheduler.scheduleNext(it) }
            if (ringing.isActive(alarmId, firedAt)) {
                AlarmForegroundService.stop(appContext) // 소리/서비스 정지
                ringing.notifyDismissed(alarmId, firedAt) // 발령 화면 종료
            }
        }
    }
}
