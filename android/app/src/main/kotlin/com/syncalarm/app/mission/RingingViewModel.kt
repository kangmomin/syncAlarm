package com.syncalarm.app.mission

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncalarm.core.missions.MathMissionGenerator
import com.syncalarm.core.missions.MathProblem
import com.syncalarm.core.missions.MissionResolver
import com.syncalarm.core.missions.MissionSession
import com.syncalarm.core.missions.PerceptualHash
import com.syncalarm.core.model.MathConfig
import com.syncalarm.core.model.Mission
import com.syncalarm.core.model.MissionType
import com.syncalarm.core.model.PhotoConfig
import com.syncalarm.core.storage.AlarmStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.random.Random

/**
 * 발령 화면 미션 오케스트레이션. 미션을 순차 진행하고, 모두 완료하면 해제 전파한다(PRD F4.1/F5.1).
 * 사진 미션은 기준 해시와 유사도 비교, maxFailToFallback 초과 시 폴백(수학)으로 전환(영구 잠김 방지).
 */
@HiltViewModel
class RingingViewModel @Inject constructor(
    private val store: AlarmStore,
    private val dismisser: AlarmDismisser,
    private val baselineStore: PhotoBaselineStore,
) : ViewModel() {

    private var alarmId: String = ""
    private var firedAt: String = ""
    private var started = false

    var ui by mutableStateOf<RingingUiState>(RingingUiState.Loading)
        private set

    private var session = MissionSession(emptyList())
    private var active: Mission? = null

    // 수학 상태
    private var problems: List<MathProblem> = emptyList()
    private var solved = 0

    // 사진 상태
    private var baselineHash: Long? = null
    private var failCount = 0

    /**
     * RingingActivity가 인텐트 extras로 초기화한다. Activity는 SavedStateHandle에 인텐트 extras를
     * 자동 주입하지 않으므로(내비게이션/프래그먼트와 달리) 반드시 명시 전달해야 한다.
     */
    fun start(alarmId: String, firedAt: String) {
        if (started) return
        started = true
        this.alarmId = alarmId
        this.firedAt = firedAt
        viewModelScope.launch {
            val alarm = withContext(Dispatchers.IO) { store.get(alarmId) }
            session = MissionSession(alarm?.missions ?: emptyList())
            advance()
        }
    }

    private fun advance() {
        if (session.isComplete) {
            complete()
            return
        }
        active = session.current
        initMission(active!!)
    }

    private fun initMission(mission: Mission) {
        when (mission.type) {
            MissionType.MATH -> {
                val cfg = mission.math ?: MathConfig()
                problems = MathMissionGenerator(Random.Default).generate(cfg.count, cfg.difficulty)
                solved = 0
                emitMath(lastWrong = false)
            }

            MissionType.PHOTO -> {
                val cfg = mission.photo ?: PhotoConfig()
                failCount = 0
                viewModelScope.launch {
                    val hash = withContext(Dispatchers.IO) { baselineStore.hashFor(cfg.baselineRef) }
                    if (hash == null) {
                        // 기준 사진 없음 → 검증 불가 → 폴백(수학)
                        active = MissionResolver.fallbackFor(mission)
                        initMission(active!!)
                    } else {
                        baselineHash = hash
                        emitPhoto(cfg)
                    }
                }
            }
        }
    }

    fun submitMath(answer: Long) {
        val problem = problems.getOrNull(solved) ?: return
        if (answer == problem.answer) {
            solved++
            if (solved >= problems.size) {
                session.completeCurrent()
                advance()
            } else {
                emitMath(lastWrong = false)
            }
        } else {
            emitMath(lastWrong = true)
        }
    }

    /** 카메라 캡처의 지각적 해시를 받아 판정. */
    fun submitPhoto(capturedHash: Long) {
        val base = baselineHash ?: return
        val cfg = active?.photo ?: return
        if (PerceptualHash.similarity(capturedHash, base) >= cfg.threshold) {
            session.completeCurrent()
            advance()
        } else {
            failCount++
            if (failCount >= cfg.maxFailToFallback) {
                active = MissionResolver.fallbackFor(active!!)
                initMission(active!!)
            } else {
                emitPhoto(cfg)
            }
        }
    }

    /** 카메라 권한 거부 등으로 사진 미션을 진행할 수 없을 때 사용자 요청 폴백. */
    fun forceFallback() {
        val m = active ?: return
        active = MissionResolver.fallbackFor(m)
        initMission(active!!)
    }

    private fun complete() {
        viewModelScope.launch {
            dismisser.dismiss(alarmId, firedAt)
            ui = RingingUiState.Dismissed
        }
    }

    private fun emitMath(lastWrong: Boolean) {
        ui = RingingUiState.Math(
            missionIndex = session.currentIndex,
            missionTotal = session.total,
            problem = problems.getOrNull(solved)?.question.orEmpty(),
            solvedInMission = solved,
            countInMission = problems.size,
            lastWrong = lastWrong,
        )
    }

    private fun emitPhoto(cfg: PhotoConfig) {
        ui = RingingUiState.Photo(
            missionIndex = session.currentIndex,
            missionTotal = session.total,
            attemptsUsed = failCount,
            maxFail = cfg.maxFailToFallback,
        )
    }
}
