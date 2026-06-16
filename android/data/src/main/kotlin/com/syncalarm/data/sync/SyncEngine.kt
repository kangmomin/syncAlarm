package com.syncalarm.data.sync

import com.syncalarm.core.model.Alarm
import com.syncalarm.core.storage.AlarmStore
import com.syncalarm.core.sync.LwwMerger
import com.syncalarm.data.rest.SyncApiClient
import com.syncalarm.data.rest.UpdateResult

/**
 * 서버 ↔ 로컬 저장소 동기화. 전체/델타 pull(LWW)과 로컬 변경 push. Windows SyncEngine.cs 미러.
 */
class SyncEngine(
    private val api: SyncApiClient,
    private val store: AlarmStore,
) {
    /** 커서가 있으면 델타(since), 없으면 전체. 삭제(deletedAt) 포함 반영. 커서는 본 updatedAt의 최댓값으로. */
    suspend fun sync() {
        val cursor = store.getSyncCursor()
        val alarms = api.getAlarms(cursor)

        var maxCursor = cursor
        for (server in alarms) {
            val local = store.get(server.id)
            val winner = if (local == null) server else LwwMerger.pickLatest(local, server)
            store.upsert(winner)

            if (maxCursor.isNullOrEmpty() || LwwMerger.compareUpdatedAt(server.updatedAt, maxCursor) > 0) {
                maxCursor = server.updatedAt
            }
        }
        if (!maxCursor.isNullOrEmpty()) store.setSyncCursor(maxCursor)
    }

    suspend fun create(alarm: Alarm): Alarm {
        val created = api.createAlarm(alarm)
        store.upsert(created)
        return created
    }

    /** LWW 수정. 409면 서버본을 채택해 로컬에 반영한다. */
    suspend fun update(alarm: Alarm): UpdateResult {
        val result = api.updateAlarm(alarm, alarm.updatedAt)
        store.upsert(result.alarm)
        return result
    }

    suspend fun delete(id: String) {
        api.deleteAlarm(id)
        store.delete(id)
    }
}
