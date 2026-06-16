package com.syncalarm.data.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface AlarmDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(entity: AlarmEntity)

    @Query("DELETE FROM alarms WHERE id = :id")
    fun delete(id: String)

    @Query("SELECT json FROM alarms WHERE deletedAt IS NULL")
    fun activeJson(): List<String>

    @Query("SELECT json FROM alarms WHERE id = :id")
    fun jsonById(id: String): String?

    @Query("SELECT value FROM meta WHERE key = :key")
    fun meta(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun putMeta(entity: MetaEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertDismissed(entity: DismissedEntity)

    @Query("SELECT EXISTS(SELECT 1 FROM dismissed WHERE alarmId = :alarmId AND firedAt = :firedAt)")
    fun isDismissed(alarmId: String, firedAt: String): Boolean
}
