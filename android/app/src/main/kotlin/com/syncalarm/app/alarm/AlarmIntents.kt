package com.syncalarm.app.alarm

/** 발령 파이프라인(스케줄러→리시버→서비스→액티비티)에서 공유하는 인텐트 키/액션. */
object AlarmIntents {
    const val ACTION_FIRE = "com.syncalarm.action.FIRE"
    const val ACTION_STOP = "com.syncalarm.action.STOP"

    const val EXTRA_ALARM_ID = "alarmId"
    const val EXTRA_FIRED_AT = "firedAt"   // 결정론적 회차 키(20자 Z)
    const val EXTRA_LABEL = "label"

    /** 알람별 고정 requestCode(PendingIntent 충돌 방지). */
    fun requestCode(alarmId: String): Int = alarmId.hashCode()
}
