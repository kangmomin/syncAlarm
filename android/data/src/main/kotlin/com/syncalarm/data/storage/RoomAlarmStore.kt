package com.syncalarm.data.storage

import com.syncalarm.core.contract.AlarmDto
import com.syncalarm.core.contract.AlarmMapper
import com.syncalarm.core.contract.SyncJson
import com.syncalarm.core.model.Alarm
import com.syncalarm.core.storage.AlarmStore
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.time.OffsetDateTime
import java.time.ZoneOffset

/**
 * Room 기반 AlarmStore. 알람은 DTO JSON(+deletedAt)으로 직렬화해 저장하므로 wire 포맷과 일관된다.
 * 동기 메서드는 백그라운드 스레드(스케줄러/WS/동기화)에서 호출한다 — Room이 동시성을 보장한다.
 */
class RoomAlarmStore(private val dao: AlarmDao) : AlarmStore {

    override fun upsert(alarm: Alarm) {
        // toDto는 deletedAt를 채우지 않으므로 copy로 보존(로컬 round-trip 일관성).
        val dto = AlarmMapper.toDto(alarm).copy(deletedAt = alarm.deletedAt)
        dao.upsert(AlarmEntity(alarm.id, SyncJson.encodeToString(dto), alarm.updatedAt, alarm.deletedAt))
    }

    override fun delete(id: String) = dao.delete(id)

    override fun getActive(): List<Alarm> =
        dao.activeJson().map { AlarmMapper.toDomain(SyncJson.decodeFromString<AlarmDto>(it)) }

    override fun get(id: String): Alarm? =
        dao.jsonById(id)?.let { AlarmMapper.toDomain(SyncJson.decodeFromString<AlarmDto>(it)) }

    override fun getSyncCursor(): String? = dao.meta(CURSOR_KEY)

    override fun setSyncCursor(updatedAt: String) = dao.putMeta(MetaEntity(CURSOR_KEY, updatedAt))

    override fun markDismissed(alarmId: String, firedAt: String, byDeviceId: String?) =
        dao.insertDismissed(DismissedEntity(alarmId, firedAt, byDeviceId, nowIso()))

    override fun isDismissed(alarmId: String, firedAt: String): Boolean = dao.isDismissed(alarmId, firedAt)

    private fun nowIso(): String = OffsetDateTime.now(ZoneOffset.UTC).toString()

    private companion object {
        const val CURSOR_KEY = "sync_cursor"
    }
}
