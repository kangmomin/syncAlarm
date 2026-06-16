package com.syncalarm.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.syncalarm.app.permissions.AlarmPermissions
import com.syncalarm.app.sync.AppSyncManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var appSyncManager: AppSyncManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appSyncManager.start() // 인증돼 있으면 초기 동기화 + WS 시작(멱등)
        setContent {
            MaterialTheme {
                // 6a: 알림 권한 요청(13+). 거부해도 알람은 full-screen intent로 울린다.
                val launcher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { /* 결과 무시: 거부 시에도 발령 경로 유지 */ }
                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        AlarmPermissions.needsNotificationPermission(this@MainActivity)
                    ) {
                        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
                    Text(text = "SyncAlarm", modifier = Modifier.padding(padding))
                }
            }
        }
    }
}
