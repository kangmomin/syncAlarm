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
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.syncalarm.app.alarm.AlarmForegroundService
import com.syncalarm.app.alarm.AlarmIntents
import com.syncalarm.app.alarm.AlarmScheduler
import com.syncalarm.core.storage.AlarmStore
import com.syncalarm.data.auth.SessionProvider
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * 발령 시 잠금화면 위에 표시되는 풀스크린 화면. 6단계는 Stop 버튼으로 해제(미션 UI는 7단계에서 대체).
 * 뒤로가기는 막아 미션 우회를 방지한다(Windows RingingWindow OnClosing 차단 대응).
 */
@AndroidEntryPoint
class RingingActivity : ComponentActivity() {

    @Inject lateinit var store: AlarmStore
    @Inject lateinit var scheduler: AlarmScheduler
    @Inject lateinit var session: SessionProvider

    private lateinit var alarmId: String
    private lateinit var firedAt: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()

        alarmId = intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) ?: run { finish(); return }
        firedAt = intent.getStringExtra(AlarmIntents.EXTRA_FIRED_AT) ?: run { finish(); return }
        val label = intent.getStringExtra(AlarmIntents.EXTRA_LABEL).orEmpty()

        setContent {
            MaterialTheme {
                BackHandler(enabled = true) { /* 미션 완료 전 뒤로가기 차단 */ }
                RingingContent(label = label, onStop = ::dismiss)
            }
        }
    }

    private fun dismiss() {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                store.markDismissed(alarmId, firedAt, session.session?.deviceId)
                store.get(alarmId)?.let { scheduler.scheduleNext(it) }
                // (WS/REST 해제 전파는 7~8단계)
            }
            AlarmForegroundService.stop(this@RingingActivity)
            finish()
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
private fun RingingContent(label: String, onStop: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = label.ifEmpty { "알람" }, style = MaterialTheme.typography.headlineMedium)
        Button(onClick = onStop, modifier = Modifier.padding(top = 32.dp)) {
            Text("끄기")
        }
    }
}
