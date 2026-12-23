package com.bittempo.app.ui.alarms

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bittempo.app.data.prefs.AppSettings
import com.bittempo.app.domain.alarm.AlarmScheduleCalculator
import com.bittempo.app.domain.model.PeriodicAlarm
import com.bittempo.app.domain.model.TaskType
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.ui.components.EditorRow
import com.bittempo.app.ui.components.InlineTimeWheelPicker
import com.bittempo.app.ui.components.SoftPill
import com.bittempo.app.ui.components.TickSwitch
import com.bittempo.app.ui.timers.listSummary
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

data class AlarmDraft(
    val id: Long = 0L,
    val name: String = "",
    val remark: String = "",
    val alarmTime: LocalTime = LocalTime.now().plusMinutes(5).withSecond(0).withNano(0),
    val startDate: LocalDate = LocalDate.now(),
    val intervalDaysText: String = "1",
    val enabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val ringtoneUri: String? = null,
    val snoozeMinutes: Int = 10,
    val timerPresetId: Long? = null,
    val skippedDate: LocalDate? = null,
    val snoozeUntil: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val taskType: TaskType = TaskType.LIFE,
) {
    val intervalDaysInt: Int?
        get() = intervalDaysText.toIntOrNull()?.takeIf { it >= 1 }

    fun toDomain(): PeriodicAlarm = PeriodicAlarm(
        id = id,
        name = name.trim().ifEmpty { "闹钟" }.take(30),
        remark = remark.trim(),
        alarmTime = alarmTime,
        startDate = startDate,
        intervalDays = intervalDaysInt ?: 1,
        enabled = enabled,
        soundEnabled = soundEnabled,
        vibrationEnabled = vibrationEnabled,
        ringtoneUri = ringtoneUri,
        snoozeMinutes = snoozeMinutes,
        snoozeUntil = snoozeUntil,
        skippedDate = skippedDate,
        timerPresetId = timerPresetId,
        createdAt = createdAt,
        updatedAt = System.currentTimeMillis(),
        taskType = taskType,
    )

    companion object {
        fun newFromSettings(settings: AppSettings): AlarmDraft = AlarmDraft(
            alarmTime = LocalTime.now().plusMinutes(5).withSecond(0).withNano(0),
            startDate = LocalDate.now(),
            intervalDaysText = "1",
            enabled = true,
            soundEnabled = true,
            vibrationEnabled = settings.defaultAlarmVibration,
            ringtoneUri = settings.defaultRingtoneUri,
            snoozeMinutes = settings.defaultSnoozeMinutes,
            timerPresetId = null,
            taskType = TaskType.LIFE,
        )

        fun fromDomain(alarm: PeriodicAlarm): AlarmDraft = AlarmDraft(
            id = alarm.id,
            name = alarm.name,
            remark = alarm.remark,
            alarmTime = alarm.alarmTime,
            startDate = alarm.startDate,
            intervalDaysText = alarm.intervalDays.toString(),
            enabled = alarm.enabled,
            soundEnabled = alarm.soundEnabled,
            vibrationEnabled = alarm.vibrationEnabled,
            ringtoneUri = alarm.ringtoneUri,
            snoozeMinutes = alarm.snoozeMinutes,
            timerPresetId = alarm.timerPresetId,
            skippedDate = alarm.skippedDate,
            snoozeUntil = alarm.snoozeUntil,
            createdAt = alarm.createdAt,
            taskType = alarm.taskType,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditorScreen(
    draft: AlarmDraft,
    original: PeriodicAlarm?,
    presets: List<TimerPreset>,
    linkedPreset: TimerPreset?,
    use24Hour: Boolean,
    defaultSnoozeMinutes: Int,
    onDraftChange: (AlarmDraft) -> Unit,
    onCreateNewPresetFromSheet: () -> Unit,
    onCancel: () -> Unit,
    onSave: (PeriodicAlarm) -> Unit,
) {
    val context = LocalContext.current
    var showDatePicker by remember { mutableStateOf(false) }
    var showCustomIntervalDialog by remember { mutableStateOf(false) }
    var showTimerSheet by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    var showRepeat by remember { mutableStateOf(false) }
    var showMoreOptions by remember { mutableStateOf(false) }

    val ringtoneLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            onDraftChange(draft.copy(ringtoneUri = uri?.toString()))
        }
    }

    val ringtoneTitle = remember(draft.ringtoneUri) {
        resolveRingtoneTitle(context, draft.ringtoneUri)
    }

    val zone = remember { ZoneId.systemDefault() }
    val validInterval = draft.intervalDaysInt ?: 1
    val unchangedSchedule = original != null && original.startDate == draft.startDate &&
        original.alarmTime == draft.alarmTime && original.intervalDays == validInterval
    val skip = draft.skippedDate.takeIf { unchangedSchedule }
    val previewOccurrences = remember(draft.startDate, draft.alarmTime, validInterval, skip) {
        AlarmScheduleCalculator.computeUpcomingOccurrences(
            draft.startDate, draft.alarmTime, validInterval, Instant.now(), zone = zone, skipDate = skip,
        )
    }

    val moreSummary = buildList {
        if (draft.soundEnabled) add("铃声")
        if (draft.vibrationEnabled) add("震动")
        if (draft.snoozeMinutes > 0) add("稍后 ${draft.snoozeMinutes} 分")
        if (draft.remark.isNotBlank()) add("有备注")
    }.ifEmpty { listOf("静音") }.joinToString(" · ")

    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (draft.id == 0L) "新建提醒" else "编辑提醒", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onCancel) { Text("取消", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                TextButton(onClick = {
                    onSave(draft.copy(taskType = linkedPreset?.taskType ?: draft.taskType).toDomain())
                }) { Text("保存", fontWeight = FontWeight.SemiBold) }
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 18.dp)) {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { onDraftChange(draft.copy(name = it.take(30))) },
                    placeholder = { Text("提醒我做什么？") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                )
                EditorRow("提醒时间", AlarmScheduleCalculator.formatTime(draft.alarmTime, use24Hour), Icons.Default.Schedule) {
                    showTime = !showTime
                    showRepeat = false
                }
                if (showTime) {
                    InlineTimeWheelPicker(draft.alarmTime, onTimeChange = { onDraftChange(draft.copy(alarmTime = it)) })
                }
                EditorRow("重复", AlarmScheduleCalculator.formatIntervalLabel(validInterval), Icons.Default.Repeat) {
                    showRepeat = !showRepeat
                    showTime = false
                }
                if (showRepeat) {
                    val quickIntervals = listOf(1, 2, 3, 7, 14)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        quickIntervals.forEach { days ->
                            SoftPill(if (days == 1) "每天" else "每 $days 天", validInterval == days) {
                                onDraftChange(draft.copy(intervalDaysText = days.toString()))
                            }
                        }
                        SoftPill("自定义", validInterval !in quickIntervals) { showCustomIntervalDialog = true }
                    }
                    EditorRow("从哪天开始", draft.startDate.toString(), Icons.Default.CalendarMonth) { showDatePicker = true }
                    Text(
                        "接下来：" + previewOccurrences.joinToString("  ·  ") { "${it.monthValue}/${it.dayOfMonth}" },
                        Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                EditorRow("添加计时", linkedPreset?.name ?: "无", Icons.Default.Timer) { showTimerSheet = true }
                EditorRow("提醒方式", moreSummary, Icons.Default.MusicNote) {
                    showMoreOptions = !showMoreOptions
                    showTime = false
                    showRepeat = false
                }
                AnimatedVisibility(visible = showMoreOptions) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (linkedPreset == null) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("在训练日历显示计划", Modifier.weight(1f))
                                TickSwitch(draft.taskType == TaskType.WORKOUT) { enabled ->
                                    onDraftChange(draft.copy(taskType = if (enabled) TaskType.WORKOUT else TaskType.LIFE))
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        ) {
                            OutlinedTextField(
                                value = draft.remark,
                                onValueChange = { onDraftChange(draft.copy(remark = it.take(100))) },
                                placeholder = { Text("添加备注（可选）") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color.Transparent,
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("闹钟铃声", style = MaterialTheme.typography.bodyLarge)
                            TickSwitch(
                                checked = draft.soundEnabled,
                                onCheckedChange = { onDraftChange(draft.copy(soundEnabled = it)) },
                            )
                        }

                        if (draft.soundEnabled) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        val existingUri = draft.ringtoneUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                                            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                                        val pickerIntent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "选择闹钟铃声")
                                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
                                        }
                                        runCatching { ringtoneLauncher.launch(pickerIntent) }
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(ringtoneTitle, style = MaterialTheme.typography.bodyMedium)
                                }
                                Icon(
                                    Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("震动提醒", style = MaterialTheme.typography.bodyLarge)
                            TickSwitch(
                                checked = draft.vibrationEnabled,
                                onCheckedChange = { onDraftChange(draft.copy(vibrationEnabled = it)) },
                            )
                        }

                        val effectiveSnoozeMin = if (defaultSnoozeMinutes > 0) defaultSnoozeMinutes else 10
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("稍后提醒（$effectiveSnoozeMin 分钟）", style = MaterialTheme.typography.bodyLarge)
                            TickSwitch(
                                checked = draft.snoozeMinutes > 0,
                                onCheckedChange = { enabled ->
                                    onDraftChange(draft.copy(snoozeMinutes = if (enabled) effectiveSnoozeMin else 0))
                                },
                            )
                        }
                    }
                }
                val next = previewOccurrences.first()
                val preview = when {
                    !draft.enabled -> "提醒目前已关闭，可在列表中开启"
                    unchangedSchedule && draft.snoozeUntil != null && draft.snoozeUntil > System.currentTimeMillis() &&
                        draft.snoozeUntil < next.toInstant().toEpochMilli() ->
                        "稍后提醒 · " + AlarmScheduleCalculator.formatDateWithTime(Instant.ofEpochMilli(draft.snoozeUntil).atZone(zone), use24Hour)
                    else -> "下次提醒 · " + AlarmScheduleCalculator.formatDateWithTime(next, use24Hour)
                }
                Text(preview, Modifier.padding(top = 14.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    // Inline BottomSheet for linking a timer preset
    if (showTimerSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showTimerSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("添加计时", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "响铃时可以一键开始计时",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    item {
                        SheetPresetRow(
                            title = "无",
                            subtitle = "只响铃，不启动计时",
                            selected = draft.timerPresetId == null,
                            onClick = {
                                onDraftChange(draft.copy(timerPresetId = null))
                                showTimerSheet = false
                            },
                        )
                    }
                    items(presets, key = { it.id }) { preset ->
                        SheetPresetRow(
                            title = preset.name,
                            subtitle = preset.listSummary(),
                            selected = draft.timerPresetId == preset.id,
                            onClick = {
                                onDraftChange(
                                    draft.copy(
                                        timerPresetId = preset.id,
                                        taskType = preset.taskType,
                                    )
                                )
                                showTimerSheet = false
                            },
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .clickable {
                            showTimerSheet = false
                            onCreateNewPresetFromSheet()
                        },
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "新建计时",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (showCustomIntervalDialog) {
        var input by remember { mutableStateOf(draft.intervalDaysText) }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showCustomIntervalDialog = false },
            title = { Text("自定义重复间隔") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it.filter(Char::isDigit).take(4); err = null },
                        label = { Text("每 N 天（整数 ≥ 1）") },
                        suffix = { Text("天") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    input.toIntOrNull()?.takeIf { it >= 1 }?.let { valid ->
                        Text(
                            text = AlarmScheduleCalculator.formatIntervalLabel(valid),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = input.toIntOrNull()
                        if (parsed == null || parsed < 1) {
                            err = "请输入大于等于 1 的整数"
                        } else {
                            onDraftChange(draft.copy(intervalDaysText = parsed.toString()))
                            showCustomIntervalDialog = false
                        }
                    }
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomIntervalDialog = false }) { Text("取消") }
            },
        )
    }

    if (showDatePicker) {
        val initialUtcMillis = draft.startDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                Button(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMillis ->
                            val picked = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
                            onDraftChange(draft.copy(startDate = picked))
                        }
                        showDatePicker = false
                    }
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun SheetPresetRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = onClick)
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

fun resolveRingtoneTitle(context: android.content.Context, uriStr: String?): String {
    val uri = uriStr?.let { runCatching { Uri.parse(it) }.getOrNull() }
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        ?: return "系统默认闹钟铃声"
    return runCatching {
        RingtoneManager.getRingtone(context, uri)?.getTitle(context)
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "系统默认闹钟铃声"
}
