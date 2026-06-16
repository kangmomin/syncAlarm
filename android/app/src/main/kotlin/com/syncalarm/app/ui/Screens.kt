package com.syncalarm.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.syncalarm.core.model.Alarm

private sealed interface Screen {
    data object List : Screen
    data class Edit(val alarm: Alarm?) : Screen
    data object Devices : Screen
}

@Composable
fun AppRoot() {
    val vm: MainViewModel = hiltViewModel()

    vm.message?.let { msg ->
        AlertDialog(
            onDismissRequest = { vm.message = null },
            confirmButton = { TextButton(onClick = { vm.message = null }) { Text("확인") } },
            text = { Text(msg) },
        )
    }

    if (!vm.authenticated) {
        LoginScreen(vm)
        return
    }

    LaunchedEffect(Unit) { vm.refresh() }
    var screen by remember { mutableStateOf<Screen>(Screen.List) }
    when (val s = screen) {
        Screen.List -> AlarmListScreen(
            vm = vm,
            onAdd = { screen = Screen.Edit(null) },
            onEdit = { screen = Screen.Edit(it) },
            onDevices = { vm.loadDevices(); screen = Screen.Devices },
        )
        is Screen.Edit -> AlarmEditScreen(vm = vm, existing = s.alarm, onDone = { screen = Screen.List })
        Screen.Devices -> DevicesScreen(vm = vm, onBack = { screen = Screen.List })
    }
}

@Composable
private fun LoginScreen(vm: MainViewModel) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("SyncAlarm", style = MaterialTheme.typography.headlineLarge)
        Text("PC와 폰이 함께 울리는 알람", style = MaterialTheme.typography.bodyMedium)
        Button(onClick = { vm.login(context) }, enabled = !vm.busy) {
            Text(if (vm.busy) "로그인 중…" else "Google로 로그인")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlarmListScreen(
    vm: MainViewModel,
    onAdd: () -> Unit,
    onEdit: (Alarm) -> Unit,
    onDevices: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("알람") },
                actions = {
                    TextButton(onClick = { vm.syncNow() }) { Text("동기화") }
                    TextButton(onClick = onDevices) { Text("기기") }
                    TextButton(onClick = { vm.logout() }) { Text("로그아웃") }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) { Icon(Icons.Default.Add, contentDescription = "추가") }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(vm.alarms, key = { it.id }) { alarm ->
                AlarmRow(alarm, onClick = { onEdit(alarm) }, onToggle = { vm.toggleEnabled(alarm) }, onDelete = { vm.delete(alarm) })
            }
        }
    }
}

@Composable
private fun AlarmRow(alarm: Alarm, onClick: () -> Unit, onToggle: () -> Unit, onDelete: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(alarm.timeOfDay, style = MaterialTheme.typography.headlineSmall)
                val days = if (alarm.repeatDays.isEmpty()) "한 번" else alarm.repeatDays.sorted().joinToString(",") { DAY_LABELS[it] }
                Text("${alarm.label.ifEmpty { "알람" }} · $days · 미션 ${alarm.missions.size}", style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = alarm.enabled, onCheckedChange = { onToggle() })
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "삭제") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DevicesScreen(vm: MainViewModel, onBack: () -> Unit) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("기기") }, actions = { TextButton(onClick = onBack) { Text("닫기") } }) },
    ) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(vm.devices, key = { it.id }) { d ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("${d.name} (${d.type})", style = MaterialTheme.typography.titleMedium)
                        Text(if (d.online) "온라인" else "오프라인", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

internal val DAY_LABELS = listOf("일", "월", "화", "수", "목", "금", "토")
