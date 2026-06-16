package com.syncalarm.app

import android.app.Application
import com.syncalarm.app.alarm.AlarmNotifications
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class SyncAlarmApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AlarmNotifications.ensureChannel(this)
    }
}
