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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import com.bittempo.app.domain.timer.TimerEngineMath
import com.bittempo.app.domain.workout.WorkoutProgressionEngine
import com.bittempo.app.ui.components.InlineTimeWheelPicker
import com.bittempo.app.ui.components.SoftPill
import com.bittempo.app.ui.components.TaskModeBadge
import com.bittempo.app.ui.components.TickCard
import com.bittempo.app.ui.components.TickSwitch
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
    val previewOccurrences = remember(draft.startDate, draft.alarmTime, validInterval) {
        AlarmScheduleCalculator.computeUpcomingOccurrences(
            startDate = draft.startDate,
            alarmTime = draft.alarmTime,
            intervalDays = validInterval,
            now = Instant.now(),
            count = 3,
            zone = zone,
        )
    }

    val moreSummary = buildList {
        if (draft.soundEnabled) add("铃声")
        if (draft.vibrationEnabled) add("震动")
        if (draft.snoozeMinutes > 0) add("稍后 ${draft.snoozeMinutes} 分")
        if (draft.remark.isNotBlank()) add("有备注")
    }.ifEmpty { listOf("静音") }.joinToString(" · ")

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
                        Text("取消", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                title = {
                    Text(
                        text = if (draft.id > 0L) "编辑闹钟" else "新建闹钟",
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                actions = {
                    TextButton(onClick = { onSave(draft.toDomain()) }) {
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
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Embedded smooth time wheel picker (no clunky system popup!)
            TickCard(
                cornerRadius = 24.dp,
                contentPadding = PaddingValues(vertical = 10.dp),
            ) {
                InlineTimeWheelPicker(
                    time = draft.alarmTime,
                    onTimeChange = { onDraftChange(draft.copy(alarmTime = it)) },
                )
            }

            // 2. Clean cycle card with borderless soft pills
            TickCard(contentPadding = PaddingValues(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("重复周期", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = AlarmScheduleCalculator.formatIntervalLabel(validInterval),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Spacer(Modifier.height(12.dp))
                val quickIntervals = listOf(1, 2, 3, 7, 14)
                val isCustomInterval = validInterval !in quickIntervals
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    quickIntervals.forEach { days ->
                        SoftPill(
                            label = if (days == 1) "每天" else "每 $days 天",
                            selected = validInterval == days,
                            onClick = { onDraftChange(draft.copy(intervalDaysText = days.toString())) },
                        )
                    }
                    SoftPill(
                        label = if (isCustomInterval) "每 $validInterval 天" else "自定义",
                        selected = isCustomInterval,
                        onClick = { showCustomIntervalDialog = true },
                    )
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))

                val today = LocalDate.now()
                val startShort = when (draft.startDate) {
                    today -> "今天 (${draft.startDate.monthValue}/${draft.startDate.dayOfMonth})"
                    today.plusDays(1) -> "明天 (${draft.startDate.monthValue}/${draft.startDate.dayOfMonth})"
                    else -> draft.startDate.toString()
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { showDatePicker = true },
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(50),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "起于 $startShort",
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                    }

                    if (previewOccurrences.isNotEmpty()) {
                        val next = previewOccurrences.first()
                        Text(
                            text = "下次 ${AlarmScheduleCalculator.formatDateWithTime(next, use24Hour, today.year)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                if (previewOccurrences.size >= 3) {
                    Spacer(Modifier.height(8.dp))
                    val upcoming = previewOccurrences.joinToString(" · ") { "${it.monthValue}/${it.dayOfMonth}" }
                    Text(
                        text = "计划日期：$upcoming",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 3. Name + Task Type + Linked Timer in one serene borderless card
            TickCard {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { onDraftChange(draft.copy(name = it.take(30))) },
                    placeholder = { Text("闹钟名称（如：吊单杠、浇花）") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("任务类型", style = MaterialTheme.typography.bodyLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SoftPill(
                            label = "生活",
                            selected = draft.taskType == TaskType.LIFE,
                            onClick = { onDraftChange(draft.copy(taskType = TaskType.LIFE)) },
                        )
                        SoftPill(
                            label = "运动",
                            selected = draft.taskType == TaskType.WORKOUT,
                            onClick = { onDraftChange(draft.copy(taskType = TaskType.WORKOUT)) },
                        )
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
                        .clickable { showTimerSheet = true }
                        .padding(horizontal = 18.dp, vertical = 16.dp),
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
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(21.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("关联计时器", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = if (linkedPreset != null) {
                                    "${linkedPreset.name} · ${TimerEngineMath.formatClock(linkedPreset.totalDurationSec)}"
                                } else {
                                    "不关联（可选）"
                                },
                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                color = if (linkedPreset != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 4. Collapsible "More options"
            TickCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { showMoreOptions = !showMoreOptions }
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("更多选项", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = moreSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = if (showMoreOptions) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (showMoreOptions) "收起" else "展开",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                AnimatedVisibility(visible = showMoreOptions) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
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
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    // Inline BottomSheet for linking a timer preset
    if (showTimerSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showTimerSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("关联计时器", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "响铃时可直接一键启动所选预设，不改变闹钟周期",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        SheetPresetRow(
                            title = "不关联",
                            subtitle = "仅作为普通周期提醒",
                            duration = null,
                            selected = draft.timerPresetId == null,
                            onClick = {
                                onDraftChange(draft.copy(timerPresetId = null))
                                showTimerSheet = false
                            },
                        )
                    }
                    items(presets, key = { it.id }) { preset ->
                        val rowSubtitle = if (preset.isWorkout) {
                            buildList {
                                if (preset.isRepsMode) {
                                    add(WorkoutProgressionEngine.formatTargetSummary(preset))
                                    if (preset.isFreeRepsMode) add("自由按次")
                                    else if (preset.isTempoRepsMode) add("节拍 ${preset.tempoConfig.formatCompact()}")
                                } else {
                                    add("${preset.sets}组 × ${preset.effectiveWorkLabel} ${TimerEngineMath.formatCompactDuration(preset.workSec)}")
                                }
                                if (preset.restSec > 0) add("${preset.effectiveRestLabel} ${TimerEngineMath.formatCompactDuration(preset.restSec)}")
                                if (preset.cooldownSec > 0) add("冷身 ${TimerEngineMath.formatCompactDuration(preset.cooldownSec)}")
                            }.joinToString(" · ")
                        } else {
                            "动作 ${TimerEngineMath.formatDurationChinese(preset.workSec.toLong())} · 休息 ${TimerEngineMath.formatDurationChinese(preset.restSec.toLong())} · ${preset.sets} 组"
                        }
                        SheetPresetRow(
                            title = preset.name,
                            subtitle = rowSubtitle,
                            taskType = preset.taskType,
                            duration = TimerEngineMath.formatClock(preset.totalDurationSec),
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
                            text = "新建计时器预设",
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
    duration: String?,
    selected: Boolean,
    onClick: () -> Unit,
    taskType: TaskType? = null,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (taskType != null) {
                        TaskModeBadge(taskType = taskType)
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (duration != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = duration,
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.primary,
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
