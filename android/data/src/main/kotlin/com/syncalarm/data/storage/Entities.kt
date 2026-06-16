package com.syncalarm.data.storage

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 알람은 DTO JSON으로 저장하고, 질의용으로 updatedAt/deletedAt을 별도 컬럼에 둔다(Windows SqliteAlarmStore 미러). */
@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey val id: String,
    val json: String,
    val updatedAt: String,
    val deletedAt: String?,
)

@Entity(tableName = "meta")
data class MetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)

@Entity(tableName = "dismissed", primaryKeys = ["alarmId", "firedAt"])
data class DismissedEntity(
    val alarmId: String,
    val firedAt: String,
    val byDeviceId: String?,
    val createdAt: String,
)
