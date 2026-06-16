package com.syncalarm.app.mission

import com.syncalarm.app.alarm.AlarmScheduler
import com.syncalarm.core.storage.AlarmStore
import com.syncalarm.data.auth.SessionProvider
import com.syncalarm.data.rest.SyncApiClient
import com.syncalarm.data.ws.SyncSocket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 해제 오케스트레이션: 로컬 기록 → 다음 회차 재스케줄 → 서버 전파(WS 우선, 미연결 시 REST 폴백).
 * 한 기기에서 모든 미션 완료 시 (alarmId,firedAt)로 양 기기 모두 해제(PRD F5.1). Windows OnLocalDismissAsync 대응.
 */
@Singleton
class AlarmDismisser @Inject constructor(
    private val store: AlarmStore,
    private val scheduler: AlarmScheduler,
    private val session: SessionProvider,
    private val api: SyncApiClient,
    private val socket: SyncSocket,
) {
    suspend fun dismiss(alarmId: String, firedAt: String) {
        // 동기 Room 호출은 호출자 디스패처(예: Main)를 막을 수 있으므로 IO로 명시 분리.
        withContext(Dispatchers.IO) {
            store.markDismissed(alarmId, firedAt, session.session?.deviceId)
            store.get(alarmId)?.let { scheduler.scheduleNext(it) }
        }
        // WS 우선, 큐잉 실패(미연결) 시 REST 폴백(둘 다 멱등). 실패해도 다음 동기화/resync에서 수렴.
        if (!socket.sendDismiss(alarmId, firedAt)) {
            runCatching { api.dismiss(alarmId, firedAt) }
        }
    }
}
