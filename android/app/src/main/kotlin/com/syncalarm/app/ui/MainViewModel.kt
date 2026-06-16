package com.syncalarm.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncalarm.app.alarm.AlarmScheduler
import com.syncalarm.app.fcm.FcmTokens
import com.syncalarm.app.location.LocationGate
import com.syncalarm.app.mission.PhotoBaselineStore
import com.syncalarm.app.sync.AppSyncManager
import com.syncalarm.core.model.Alarm
import com.syncalarm.core.storage.AlarmStore
import com.syncalarm.data.auth.LoginManager
import com.syncalarm.data.auth.SessionProvider
import com.syncalarm.data.contract.DeviceDto
import com.syncalarm.data.rest.SyncApiClient
import com.syncalarm.data.rest.UpdateOutcome
import com.syncalarm.data.sync.SyncEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** 로그인/알람 목록/CRUD(409 처리)/기기 목록을 다루는 메인 화면 VM. Windows MainViewModel 대응. */
@HiltViewModel
class MainViewModel @Inject constructor(
    private val session: SessionProvider,
    private val store: AlarmStore,
    private val syncEngine: SyncEngine,
    private val scheduler: AlarmScheduler,
    private val loginManager: LoginManager,
    private val appSync: AppSyncManager,
    private val api: SyncApiClient,
    private val baselineStore: PhotoBaselineStore,
    private val locationGate: LocationGate,
) : ViewModel() {

    var authenticated by mutableStateOf(session.isAuthenticated)
        private set
    var alarms by mutableStateOf<List<Alarm>>(emptyList())
        private set
    var devices by mutableStateOf<List<DeviceDto>>(emptyList())
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)

    fun refresh() {
        viewModelScope.launch {
            alarms = withContext(Dispatchers.IO) { store.getActive() }.sortedBy { it.timeOfDay }
        }
    }

    fun login(activityContext: Context) {
        viewModelScope.launch {
            busy = true
            try {
                val fcm = FcmTokens.current()
                loginManager.login(activityContext, deviceName = Build.MODEL, fcmToken = fcm)
                authenticated = true
                appSync.start()
                syncNow()
            } catch (e: Exception) {
                message = "로그인 실패: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    fun logout() {
        loginManager.logout()
        authenticated = false
        alarms = emptyList()
        devices = emptyList()
    }

    /** 서버에서 당겨와 로컬 동기화 후 목록 갱신. */
    fun syncNow() {
        viewModelScope.launch {
            busy = true
            try {
                withContext(Dispatchers.IO) {
                    runCatching { syncEngine.sync() }
                    scheduler.rescheduleAll()
                }
            } finally {
                busy = false
                refresh()
            }
        }
    }

    fun toggleEnabled(alarm: Alarm) = save(alarm.copy(enabled = !alarm.enabled))

    /** 생성(updatedAt 빈 값) 또는 LWW 수정. 409면 서버본 채택을 사용자에게 알린다. */
    fun save(alarm: Alarm) {
        viewModelScope.launch {
            busy = true
            try {
                withContext(Dispatchers.IO) {
                    if (alarm.updatedAt.isEmpty()) {
                        syncEngine.create(alarm)
                    } else {
                        val result = syncEngine.update(alarm)
                        if (result.outcome == UpdateOutcome.CONFLICT) {
                            message = "다른 기기의 변경이 우선 적용되었습니다."
                        }
                    }
                    scheduler.rescheduleAll()
                }
            } catch (e: Exception) {
                message = "저장 실패: ${e.message}"
            } finally {
                busy = false
                refresh()
            }
        }
    }

    fun delete(alarm: Alarm) {
        viewModelScope.launch {
            busy = true
            try {
                withContext(Dispatchers.IO) {
                    runCatching { syncEngine.delete(alarm.id) }
                    scheduler.cancel(alarm.id)
                }
            } finally {
                busy = false
                refresh()
            }
        }
    }

    fun loadDevices() {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { api.getDevices() } }
                .onSuccess { devices = it }
                .onFailure { message = "기기 목록 조회 실패" }
        }
    }

    /** 사진 미션 기준 이미지 저장(편집 화면 촬영). @return baselineRef */
    suspend fun saveBaseline(bitmap: Bitmap): String {
        val ref = "baseline_" + System.nanoTime().toString()
        withContext(Dispatchers.IO) { baselineStore.saveBaseline(ref, bitmap) }
        return ref
    }

    suspend fun currentLatLng(): Pair<Double, Double>? = locationGate.currentLatLng()
}
