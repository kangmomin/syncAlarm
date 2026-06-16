package com.syncalarm.core.missions

import com.syncalarm.core.model.Mission

/** 여러 미션을 순차로 진행한다. 모두 완료해야 알람이 해제된다(PRD F4.1). Windows MissionSession.cs 미러. */
class MissionSession(private val missions: List<Mission>) {
    private var index = 0

    val total: Int get() = missions.size
    val currentIndex: Int get() = index
    val isComplete: Boolean get() = index >= missions.size
    val current: Mission? get() = if (isComplete) null else missions[index]

    fun completeCurrent() {
        if (!isComplete) index++
    }
}
