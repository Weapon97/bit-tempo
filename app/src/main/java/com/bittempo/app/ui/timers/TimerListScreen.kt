package com.bittempo.app.ui.timers

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bittempo.app.domain.alarm.AlarmScheduleCalculator
import com.bittempo.app.domain.model.PeriodicAlarm
import com.bittempo.app.domain.model.TaskType
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.model.TimerRuntimeState
import com.bittempo.app.domain.timer.TimerEngineMath
import com.bittempo.app.ui.components.ActiveTimerBanner
import com.bittempo.app.ui.components.AddButton
import com.bittempo.app.ui.components.CircularPlayButton
import com.bittempo.app.ui.components.EmptyListHint
import com.bittempo.app.ui.components.ListHeader
import com.bittempo.app.ui.components.SectionLabel
import com.bittempo.app.ui.components.SwipeActions

@Composable
fun TimerListScreen(
    presets: List<TimerPreset>,
    alarms: List<PeriodicAlarm>,
    use24Hour: Boolean,
    runtimeTimerState: TimerRuntimeState,
    snackbarHostState: SnackbarHostState,
    onCreatePreset: () -> Unit,
    onEditPreset: (Long) -> Unit,
    onStartPreset: (TimerPreset) -> Unit,
    onDeletePreset: (Long) -> Unit,
    onOpenLinkedAlarm: (Long) -> Unit,
    onReturnToActiveTimer: () -> Unit,
) {
    val alarmsByPreset = remember(alarms) {
        alarms.filter { it.timerPresetId != null }.groupBy { it.timerPresetId!! }
    }

    var selectedFilter by remember { mutableStateOf<TaskType?>(null) }
    val filteredPresets = remember(presets, selectedFilter) {
        if (selectedFilter == null) presets else presets.filter { it.taskType == selectedFilter }
    }

    var presetPendingDelete by remember { mutableStateOf<TimerPreset?>(null) }
    var presetShowingLinks by remember { mutableStateOf<TimerPreset?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (presets.isNotEmpty()) AddButton(onCreatePreset, "新建计时")
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(bottom = innerPadding.calculateBottomPadding())) {
            ListHeader(
                title = "计时", subtitle = null,
                showFilter = presets.size > 1 || presets.any { it.isWorkout },
                selected = selectedFilter, onSelect = { selectedFilter = it },
            )
            if (runtimeTimerState.hasTimerEntry) {
                ActiveTimerBanner(runtimeTimerState, onReturnToActiveTimer, Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            }
            if (presets.isEmpty()) {
                EmptyListHint(Icons.Default.Timer, "为专注、休息或训练设一个计时", "＋ 新建计时", onCreatePreset)
            } else if (filteredPresets.isEmpty()) {
                EmptyListHint(Icons.Default.Timer, "暂无${selectedFilter?.label}计时", "查看全部") { selectedFilter = null }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
                    filteredPresets.groupBy { it.lastUsedAt != null }.forEach { (used, group) ->
                        item { SectionLabel(if (used) "最近使用" else "未使用") }
                        items(group, key = { it.id }) { preset ->
                            TimerRow(
                                preset = preset,
                                linkedCount = alarmsByPreset[preset.id]?.size ?: 0,
                                onEdit = { onEditPreset(preset.id) },
                                onStart = { onStartPreset(preset) },
                                onShowLinks = { presetShowingLinks = preset },
                                onDelete = { presetPendingDelete = preset },
                            )
                        }
                    }
                }
            }
        }
    }

    presetPendingDelete?.let { target ->
        val linkedCount = alarmsByPreset[target.id]?.size ?: 0
        val message = if (linkedCount > 0) {
            "此计时已关联 $linkedCount 个提醒。删除后将自动解除关联，相关闹钟仍会正常响铃。"
        } else {
            "确定删除「${target.name}」吗？"
        }
        AlertDialog(
            onDismissRequest = { presetPendingDelete = null },
            title = { Text("删除计时") },
            text = { Text(message) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePreset(target.id)
                        presetPendingDelete = null
                    }
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { presetPendingDelete = null }) {
                    Text("取消")
                }
            },
        )
    }

    presetShowingLinks?.let { target ->
        val linkedAlarms = alarmsByPreset[target.id].orEmpty()
        AlertDialog(
            onDismissRequest = { presetShowingLinks = null },
            title = { Text("已关联的提醒（${linkedAlarms.size}）") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    linkedAlarms.forEach { alarm ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    presetShowingLinks = null
                                    onOpenLinkedAlarm(alarm.id)
                                },
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(alarm.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${AlarmScheduleCalculator.formatTime(alarm.alarmTime, use24Hour)} · ${AlarmScheduleCalculator.formatIntervalLabel(alarm.intervalDays)}",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = if (alarm.enabled) "已开启" else "已关闭",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (alarm.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { presetShowingLinks = null }) {
                    Text("关闭")
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TimerRow(
    preset: TimerPreset,
    linkedCount: Int,
    onEdit: () -> Unit,
    onStart: () -> Unit,
    onShowLinks: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    SwipeActions(onDelete = onDelete) {
        Row(
            Modifier.fillMaxWidth().combinedClickable(onClick = onEdit, onLongClick = { expanded = true })
                .padding(start = 20.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(preset.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (linkedCount > 0) {
                        Row(Modifier.clickable(onClick = onShowLinks).padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Alarm, "已关联 $linkedCount 个提醒", Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary)
                            if (linkedCount > 1) Text(" $linkedCount", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                        }
                    }
                }
                Text(
                    preset.listSummary(), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            CircularPlayButton(onStart)
            Box {
                IconButton(onClick = { expanded = true }) {
                    Icon(Icons.Default.MoreHoriz, "更多操作", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(text = { Text("编辑") }, onClick = { expanded = false; onEdit() })
                    if (linkedCount > 0) {
                        DropdownMenuItem(text = { Text("关联的提醒（$linkedCount）") }, onClick = { expanded = false; onShowLinks() })
                    }
                    DropdownMenuItem(text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                        onClick = { expanded = false; onDelete() })
                }
            }
        }
    }
    HorizontalDivider(Modifier.padding(start = 20.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
}

internal fun TimerPreset.listSummary(): String = buildList {
    val work = if (isRepsMode) "$targetReps 次" else TimerEngineMath.formatCompactDuration(workSec)
    val label = if (effectiveWorkLabel == "动作") "" else "$effectiveWorkLabel "
    add(if (sets > 1) "$sets 组 × $label$work" else "$label$work")
    if (isFreeRepsMode) add("自由节奏")
    if (isTempoRepsMode) add("节拍 ${tempoConfig.repCycleSec} 秒/次")
    if (sets > 1 && restSec > 0) add("$effectiveRestLabel ${TimerEngineMath.formatCompactDuration(restSec)}")
    if (cooldownSec > 0) add("运动后放松 ${TimerEngineMath.formatCompactDuration(cooldownSec)}")
    if (!isFreeRepsMode && (sets > 1 || prepareSec > 0 || cooldownSec > 0)) add("共 ${TimerEngineMath.formatClock(totalDurationSec)}")
}.joinToString(" · ")
