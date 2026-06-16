package com.syncalarm.app.sync

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 현재 울리는 회차를 추적하고, 타 기기/FCM 해제 시 발령 화면에 외부 해제를 통지한다(PRD F5.1 양 기기 정지).
 */
@Singleton
class RingingController @Inject constructor() {

    data class Occurrence(val alarmId: String, val firedAt: String)

    private val activeState = MutableStateFlow<Occurrence?>(null)

    private val _externalDismiss = MutableSharedFlow<Occurrence>(extraBufferCapacity = 8)
    val externalDismiss: SharedFlow<Occurrence> = _externalDismiss.asSharedFlow()

    fun setActive(alarmId: String, firedAt: String) {
        activeState.value = Occurrence(alarmId, firedAt)
    }

    fun clear() {
        activeState.value = null
    }

    fun isActive(alarmId: String, firedAt: String): Boolean =
        activeState.value == Occurrence(alarmId, firedAt)

    /** 타 기기/FCM 해제 수신 시 호출 → 발령 화면이 종료된다. */
    fun notifyDismissed(alarmId: String, firedAt: String) {
        _externalDismiss.tryEmit(Occurrence(alarmId, firedAt))
    }
}
