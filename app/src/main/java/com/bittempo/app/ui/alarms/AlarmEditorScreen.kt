package com.bittempo.app.ui.alarms

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bittempo.app.data.prefs.AppSettings
import com.bittempo.app.domain.alarm.AlarmScheduleCalculator
import com.bittempo.app.domain.model.PeriodicAlarm
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.timer.TimerEngineMath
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
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditorScreen(
    draft: AlarmDraft,
    linkedPreset: TimerPreset?,
    use24Hour: Boolean,
    defaultSnoozeMinutes: Int,
    onDraftChange: (AlarmDraft) -> Unit,
    onOpenTimerPicker: () -> Unit,
    onCancel: () -> Unit,
    onSave: (PeriodicAlarm) -> Unit,
) {
    val context = LocalContext.current
    var showTimePicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var intervalError by remember { mutableStateOf<String?>(null) }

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
    val validInterval = draft.intervalDaysInt
    val previewOccurrences = remember(draft.startDate, draft.alarmTime, validInterval) {
        if (validInterval != null) {
            AlarmScheduleCalculator.computeUpcomingOccurrences(
                startDate = draft.startDate,
                alarmTime = draft.alarmTime,
                intervalDays = validInterval,
                now = Instant.now(),
                count = 3,
                zone = zone,
            )
        } else {
            emptyList()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                navigationIcon = {
                    TextButton(onClick = onCancel) {
                        Text("取消")
                    }
                },
                title = {
                    Text(
                        text = if (draft.id > 0L) "编辑闹钟" else "新建闹钟",
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                actions = {
                    TextButton(
                        onClick = {
                            if (draft.intervalDaysInt == null) {
                                intervalError = "请输入大于等于 1 的整数天数"
                            } else {
                                onSave(draft.toDomain())
                            }
                        }
                    ) {
                        Text("保存", fontWeight = FontWeight.Bold)
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Big clickable time selector
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { showTimePicker = true },
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "响铃时间（点击修改）",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = AlarmScheduleCalculator.formatTime(draft.alarmTime, use24Hour),
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 54.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // Cycle configuration card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("周期配置", style = MaterialTheme.typography.titleMedium)

                    // Start date row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showDatePicker = true }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("起始日期", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = "周期计算基准（可选过去或未来）",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        val today = LocalDate.now()
                        val dateBadge = when (draft.startDate) {
                            today -> "${draft.startDate}（今天）"
                            today.plusDays(1) -> "${draft.startDate}（明天）"
                            else -> draft.startDate.toString()
                        }
                        Text(
                            text = dateBadge,
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }

                    HorizontalDivider()

                    // Interval quick chips + custom input
                    Text("重复间隔（每 N 天）", style = MaterialTheme.typography.bodyLarge)
                    val quickIntervals = listOf(1, 2, 3, 7, 14)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        quickIntervals.forEach { days ->
                            FilterChip(
                                selected = validInterval == days,
                                onClick = {
                                    intervalError = null
                                    onDraftChange(draft.copy(intervalDaysText = days.toString()))
                                },
                                label = {
                                    Text(if (days == 1) "每天" else "每 $days 天")
                                },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            value = draft.intervalDaysText,
                            onValueChange = { raw ->
                                val filtered = raw.filter(Char::isDigit).take(4)
                                intervalError = null
                                onDraftChange(draft.copy(intervalDaysText = filtered))
                            },
                            label = { Text("间隔天数") },
                            suffix = { Text("天") },
                            isError = intervalError != null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(140.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            if (validInterval != null) {
                                Text(
                                    text = AlarmScheduleCalculator.formatIntervalLabel(validInterval),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "按自然日固定递增，临时跳过不改变基准日",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Text(
                                    text = intervalError ?: "请输入大于等于 1 的整数",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }

                    // Live upcoming preview
                    if (previewOccurrences.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                val next = previewOccurrences.first()
                                val refYear = LocalDate.now().year
                                Text(
                                    text = "下次响铃：${AlarmScheduleCalculator.formatDateWithTime(next, use24Hour, refYear)}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                val threeDates = previewOccurrences.joinToString("、") {
                                    "${it.monthValue}/${it.dayOfMonth}"
                                }
                                Text(
                                    text = "接下来三次计划日期：$threeDates",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Name & Remark card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = draft.name,
                        onValueChange = { onDraftChange(draft.copy(name = it.take(30))) },
                        label = { Text("名称（可选，默认「闹钟」）") },
                        placeholder = { Text("例如：吊单杠训练、给植物浇水") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = draft.remark,
                        onValueChange = { onDraftChange(draft.copy(remark = it.take(100))) },
                        label = { Text("备注（可选）") },
                        placeholder = { Text("补充说明") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Sound, vibration, snooze card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("声音、震动与稍后提醒", style = MaterialTheme.typography.titleMedium)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("闹钟铃声", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = draft.soundEnabled,
                            onCheckedChange = { onDraftChange(draft.copy(soundEnabled = it)) },
                        )
                    }

                    if (draft.soundEnabled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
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
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text("选择与试听铃声", style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        text = ringtoneTitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Icon(Icons.Default.ChevronRight, contentDescription = null)
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("震动提醒", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = draft.vibrationEnabled,
                            onCheckedChange = { onDraftChange(draft.copy(vibrationEnabled = it)) },
                        )
                    }

                    HorizontalDivider()

                    val effectiveSnoozeMin = if (defaultSnoozeMinutes > 0) defaultSnoozeMinutes else 10
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("稍后提醒", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = if (draft.snoozeMinutes > 0) "响铃时可延后 ${draft.snoozeMinutes} 分钟再提醒" else "已关闭稍后提醒",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = draft.snoozeMinutes > 0,
                            onCheckedChange = { enabled ->
                                onDraftChange(draft.copy(snoozeMinutes = if (enabled) effectiveSnoozeMin else 0))
                            },
                        )
                    }
                }
            }

            // Linked Timer selector card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClick = onOpenTimerPicker),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("关联计时器", style = MaterialTheme.typography.titleMedium)
                            if (linkedPreset != null) {
                                Text(
                                    text = linkedPreset.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = "准备 ${TimerEngineMath.formatDurationChinese(linkedPreset.prepareSec.toLong())} · 动作 ${TimerEngineMath.formatDurationChinese(linkedPreset.workSec.toLong())} · 休息 ${TimerEngineMath.formatDurationChinese(linkedPreset.restSec.toLong())} · ${linkedPreset.sets} 组 · 总时长 ${TimerEngineMath.formatClock(linkedPreset.totalDurationSec)}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Text(
                                    text = "不关联（响铃后仅普通提醒）",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = draft.alarmTime.hour,
            initialMinute = draft.alarmTime.minute,
            is24Hour = use24Hour,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("选择响铃时间") },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                Button(
                    onClick = {
                        onDraftChange(
                            draft.copy(
                                alarmTime = LocalTime.of(timePickerState.hour, timePickerState.minute)
                            )
                        )
                        showTimePicker = false
                    }
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("取消")
                }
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
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("取消")
                }
            },
        ) {
            DatePicker(state = datePickerState)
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
