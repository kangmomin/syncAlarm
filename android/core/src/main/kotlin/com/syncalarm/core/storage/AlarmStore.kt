package com.syncalarm.core.storage

import com.syncalarm.core.model.Alarm

/** 알람·동기화 커서·해제 회차의 로컬 영속 저장소(오프라인 발령의 진실 원천). Windows IAlarmStore 미러. */
interface AlarmStore {
    fun upsert(alarm: Alarm)              // deletedAt 포함 저장(삭제 동기화 반영)
    fun delete(id: String)               // 로컬 완전 제거
    fun getActive(): List<Alarm>         // deletedAt 없는 알람만
    fun get(id: String): Alarm?

    fun getSyncCursor(): String?
    fun setSyncCursor(updatedAt: String)

    fun markDismissed(alarmId: String, firedAt: String, byDeviceId: String?)
    fun isDismissed(alarmId: String, firedAt: String): Boolean
}
