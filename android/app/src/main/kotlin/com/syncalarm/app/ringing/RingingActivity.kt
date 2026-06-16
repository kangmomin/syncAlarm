package com.syncalarm.app.ringing

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.syncalarm.app.alarm.AlarmForegroundService
import com.syncalarm.app.alarm.AlarmIntents
import com.syncalarm.app.mission.CameraCapture
import com.syncalarm.app.mission.ImageHashing
import com.syncalarm.app.mission.RingingUiState
import com.syncalarm.app.mission.RingingViewModel
import com.syncalarm.app.sync.RingingController
import dagger.hilt.android.AndroidEntryPoint
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.navigation.compose.hiltViewModel
import javax.inject.Inject

/**
 * 발령 시 잠금화면 위에 표시되는 풀스크린 미션 화면. 모든 미션을 완료해야 해제된다.
 * 뒤로가기는 막아 미션 우회를 방지한다(Windows RingingWindow OnClosing 차단 대응).
 */
@AndroidEntryPoint
class RingingActivity : ComponentActivity() {

    @Inject lateinit var ringingController: RingingController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()

        val alarmId = intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID).orEmpty()
        val firedAt = intent.getStringExtra(AlarmIntents.EXTRA_FIRED_AT).orEmpty()
        val label = intent.getStringExtra(AlarmIntents.EXTRA_LABEL).orEmpty()

        setContent {
            MaterialTheme {
                BackHandler(enabled = true) { /* 미션 완료 전 뒤로가기 차단 */ }
                val vm: RingingViewModel = hiltViewModel()
                LaunchedEffect(Unit) { vm.start(alarmId, firedAt) } // 인텐트 extras를 VM에 명시 전달
                val state = vm.ui

                // 로컬 미션 완료 시 서비스 정지 + 화면 종료
                LaunchedEffect(state) {
                    if (state is RingingUiState.Dismissed) {
                        AlarmForegroundService.stop(this@RingingActivity)
                        finish()
                    }
                }

                // 타 기기/FCM 해제(F5.1): 이 회차가 외부에서 해제되면 화면 종료(서비스는 AppSyncManager가 정지)
                LaunchedEffect(Unit) {
                    ringingController.externalDismiss.collect { occ ->
                        if (occ.alarmId == alarmId && occ.firedAt == firedAt) finish()
                    }
                }

                RingingScreen(label = label, state = state, vm = vm)
            }
        }
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

@Composable
private fun RingingScreen(label: String, state: RingingUiState, vm: RingingViewModel) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = label.ifEmpty { "알람" }, style = MaterialTheme.typography.headlineMedium)

        when (state) {
            is RingingUiState.Loading, is RingingUiState.Dismissed -> CircularProgressIndicator()

            is RingingUiState.Math -> MathMission(state, onSubmit = vm::submitMath)

            is RingingUiState.Photo -> CameraCapture(
                onCaptured = { bitmap ->
                    val h = ImageHashing.hash(bitmap)
                    bitmap.recycle()
                    vm.submitPhoto(h)
                },
                onFallback = vm::forceFallback,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun MathMission(state: RingingUiState.Math, onSubmit: (Long) -> Unit) {
    var input by remember(state.problem, state.solvedInMission) { mutableStateOf("") }
    Text("미션 ${state.missionIndex + 1}/${state.missionTotal} · 문제 ${state.solvedInMission + 1}/${state.countInMission}")
    Text(text = state.problem, style = MaterialTheme.typography.displaySmall)
    if (state.lastWrong) {
        Text("틀렸습니다. 다시 시도하세요.", color = MaterialTheme.colorScheme.error)
    }
    OutlinedTextField(
        value = input,
        onValueChange = { input = it.filter { ch -> ch.isDigit() || ch == '-' } },
        label = { Text("답") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        onClick = { input.toLongOrNull()?.let(onSubmit) },
        enabled = input.toLongOrNull() != null,
    ) {
        Text("제출")
    }
}
