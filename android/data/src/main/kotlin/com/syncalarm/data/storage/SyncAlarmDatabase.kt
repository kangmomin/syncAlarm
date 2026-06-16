package com.syncalarm.data.storage

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [AlarmEntity::class, MetaEntity::class, DismissedEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class SyncAlarmDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao

    companion object {
        fun create(context: Context): SyncAlarmDatabase =
            Room.databaseBuilder(context.applicationContext, SyncAlarmDatabase::class.java, "syncalarm.db")
                .build()
    }
}
