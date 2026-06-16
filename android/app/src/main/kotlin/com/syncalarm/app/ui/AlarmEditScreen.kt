package com.syncalarm.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.syncalarm.app.mission.CameraCapture
import com.syncalarm.core.model.Alarm
import com.syncalarm.core.model.Difficulty
import com.syncalarm.core.model.LocationConfig
import com.syncalarm.core.model.MathConfig
import com.syncalarm.core.model.Mission
import com.syncalarm.core.model.MissionType
import com.syncalarm.core.model.PhotoConfig
import com.syncalarm.core.model.SnoozeConfig
import com.syncalarm.core.scheduling.OccurrenceCalculator
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditScreen(vm: MainViewModel, existing: Alarm?, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()

    var timeText by remember { mutableStateOf(existing?.timeOfDay ?: "07:00") }
    val repeatDays = remember { mutableStateOf(existing?.repeatDays?.toSet() ?: emptySet()) }
    var label by remember { mutableStateOf(existing?.label ?: "") }
    var maxDuration by remember { mutableStateOf(existing?.maxDurationMin ?: 15) }

    val existingMath = existing?.missions?.firstOrNull { it.type == MissionType.MATH }?.math
    var mathCount by remember { mutableStateOf(existingMath?.count ?: 3) }
    var difficulty by remember { mutableStateOf(existingMath?.difficulty ?: Difficulty.NORMAL) }

    val existingPhoto = existing?.missions?.firstOrNull { it.type == MissionType.PHOTO }?.photo
    var photoEnabled by remember { mutableStateOf(existingPhoto != null) }
    var baselineRef by remember { mutableStateOf(existingPhoto?.baselineRef) }
    var capturing by remember { mutableStateOf(false) }

    var snoozeEnabled by remember { mutableStateOf(existing?.snooze?.enabled ?: false) }
    var snoozeInterval by remember { mutableStateOf(existing?.snooze?.intervalMin ?: 5) }
    var snoozeMaxCount by remember { mutableStateOf(existing?.snooze?.maxCount ?: 3) }

    var locationEnabled by remember { mutableStateOf(existing?.location?.enabled ?: false) }
    var lat by remember { mutableStateOf(existing?.location?.lat ?: 0.0) }
    var lng by remember { mutableStateOf(existing?.location?.lng ?: 0.0) }
    var radiusM by remember { mutableStateOf(existing?.location?.radiusM ?: 200.0) }

    var timeError by remember { mutableStateOf(false) }

    if (capturing) {
        Box(Modifier.fillMaxSize()) {
            CameraCapture(
                onCaptured = { bmp ->
                    scope.launch {
                        baselineRef = vm.saveBaseline(bmp)
                        bmp.recycle()
                        capturing = false
                    }
                },
                onFallback = { capturing = false },
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "알람 추가" else "알람 편집") },
                actions = { TextButton(onClick = onDone) { Text("취소") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = timeText,
                onValueChange = { timeText = it; timeError = false },
                label = { Text("시각 (HH:MM)") },
                isError = timeError,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("반복 요일 (없으면 한 번)")
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (d in 0..6) {
                    FilterChip(
                        selected = d in repeatDays.value,
                        onClick = {
                            repeatDays.value = repeatDays.value.toMutableSet().apply { if (!add(d)) remove(d) }
                        },
                        label = { Text(DAY_LABELS[d]) },
                    )
                }
            }

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("라벨") },
                modifier = Modifier.fillMaxWidth(),
            )

            Stepper("최대 지속(분)", maxDuration, { if (maxDuration > 1) maxDuration-- }, { maxDuration++ })

            HorizontalDivider()
            Text("미션 — 수학", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            Stepper("문제 수", mathCount, { if (mathCount > 1) mathCount-- }, { if (mathCount < 10) mathCount++ })
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (d in Difficulty.entries) {
                    FilterChip(selected = difficulty == d, onClick = { difficulty = d }, label = { Text(difficultyLabel(d)) })
                }
            }

            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("사진 미션", modifier = Modifier.weight(1f))
                Switch(checked = photoEnabled, onCheckedChange = { photoEnabled = it })
            }
            if (photoEnabled) {
                Text(if (baselineRef != null) "기준 사진: 설정됨" else "기준 사진 없음(미설정 시 수학으로 대체)")
                OutlinedButton(onClick = { capturing = true }) { Text("기준 사진 촬영") }
            }

            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("스누즈", modifier = Modifier.weight(1f))
                Switch(checked = snoozeEnabled, onCheckedChange = { snoozeEnabled = it })
            }
            if (snoozeEnabled) {
                Stepper("간격(분)", snoozeInterval, { if (snoozeInterval > 1) snoozeInterval-- }, { snoozeInterval++ })
                Stepper("최대 횟수", snoozeMaxCount, { if (snoozeMaxCount > 1) snoozeMaxCount-- }, { snoozeMaxCount++ })
            }

            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("위치 조건(이 위치에서만 울림)", modifier = Modifier.weight(1f))
                Switch(checked = locationEnabled, onCheckedChange = { locationEnabled = it })
            }
            if (locationEnabled) {
                Text("좌표: ${"%.5f".format(lat)}, ${"%.5f".format(lng)}")
                OutlinedButton(onClick = { scope.launch { vm.currentLatLng()?.let { lat = it.first; lng = it.second } } }) {
                    Text("현재 위치로 지정")
                }
                Stepper("반경(m)", radiusM.toInt(), { if (radiusM > 50) radiusM -= 50 }, { radiusM += 50 })
            }

            HorizontalDivider()
            Button(
                onClick = {
                    val hm = OccurrenceCalculator.parseHourMin(timeText)
                    if (hm == null) {
                        timeError = true
                        return@Button
                    }
                    val missions = buildList {
                        add(Mission(type = MissionType.MATH, math = MathConfig(mathCount, difficulty)))
                        if (photoEnabled) add(Mission(type = MissionType.PHOTO, photo = PhotoConfig(baselineRef = baselineRef)))
                    }
                    val alarm = Alarm(
                        id = existing?.id ?: UUID.randomUUID().toString(),
                        timeOfDay = "%02d:%02d".format(hm.first, hm.second),
                        repeatDays = repeatDays.value.sorted(),
                        label = label,
                        enabled = existing?.enabled ?: true,
                        missions = missions,
                        location = if (locationEnabled) LocationConfig(lat, lng, radiusM, true) else null,
                        snooze = SnoozeConfig(snoozeEnabled, snoozeInterval, snoozeMaxCount),
                        maxDurationMin = maxDuration,
                        updatedAt = existing?.updatedAt ?: "",
                    )
                    vm.save(alarm)
                    onDone()
                },
                enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("저장")
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, onDec: () -> Unit, onInc: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = onDec) { Text("−") }
        Text("$value")
        OutlinedButton(onClick = onInc) { Text("+") }
    }
}

private fun difficultyLabel(d: Difficulty): String = when (d) {
    Difficulty.EASY -> "쉬움"
    Difficulty.NORMAL -> "보통"
    Difficulty.HARD -> "어려움"
}
