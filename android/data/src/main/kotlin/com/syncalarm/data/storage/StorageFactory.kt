package com.syncalarm.data.storage

import android.content.Context
import com.syncalarm.core.storage.AlarmStore

/** Room 세부를 :app에서 숨기고 AlarmStore만 노출한다(:data가 Room을 implementation으로 보유). */
object StorageFactory {
    fun createAlarmStore(context: Context): AlarmStore =
        RoomAlarmStore(SyncAlarmDatabase.create(context).alarmDao())
}
