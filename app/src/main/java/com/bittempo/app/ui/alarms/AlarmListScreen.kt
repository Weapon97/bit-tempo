package com.bittempo.app.ui.alarms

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bittempo.app.domain.alarm.AlarmScheduleCalculator
import com.bittempo.app.domain.alarm.EffectiveSchedule
import com.bittempo.app.domain.model.PeriodicAlarm
import com.bittempo.app.domain.model.TaskType
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.model.TimerRuntimeState
import com.bittempo.app.domain.workout.WorkoutProgressionEngine
import com.bittempo.app.ui.components.ActiveTimerBanner
import com.bittempo.app.ui.components.AddButton
import com.bittempo.app.ui.components.EmptyListHint
import com.bittempo.app.ui.components.ListHeader
import com.bittempo.app.ui.components.SectionLabel
import com.bittempo.app.ui.components.SwipeActions
import com.bittempo.app.ui.components.TickSwitch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.delay

private data class AlarmDisplayItem(
    val alarm: PeriodicAlarm,
    val effective: EffectiveSchedule?,
    val linkedPreset: TimerPreset?,
)

@Composable
fun AlarmListScreen(
    alarms: List<PeriodicAlarm>,
    presetsById: Map<Long, TimerPreset>,
    use24Hour: Boolean,
    permissionWarning: String?,
    showPermissionTip: Boolean,
    onDismissPermissionTip: () -> Unit,
    runtimeTimerState: TimerRuntimeState,
    snackbarHostState: SnackbarHostState,
    onCreateAlarm: () -> Unit,
    onEditAlarm: (Long) -> Unit,
    onToggleAlarm: (Long, Boolean) -> Unit,
    onSkipNext: (Long) -> Unit,
    onUndoSkip: (Long) -> Unit,
    onDeleteAlarm: (Long) -> Unit,
    onOpenLinkedPreset: (Long) -> Unit,
    onOpenPermissions: () -> Unit,
    onReturnToActiveTimer: () -> Unit,
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val nowInstant = remember(nowMillis) { Instant.ofEpochMilli(nowMillis) }
    val zone = remember { ZoneId.systemDefault() }
    val refYear = remember(nowMillis) { LocalDate.now(zone).year }

    val displayItems = remember(alarms, presetsById, nowInstant) {
        val mapped = alarms.map { alarm ->
            val effective = if (alarm.enabled) {
                AlarmScheduleCalculator.computeEffectiveSchedule(alarm, nowInstant, zone)
            } else {
                null
            }
            AlarmDisplayItem(
                alarm = alarm,
                effective = effective,
                linkedPreset = alarm.timerPresetId?.let { presetsById[it] },
            )
        }
        val enabledSorted = mapped
            .filter { it.alarm.enabled }
            .sortedWith(
                compareBy<AlarmDisplayItem> { it.effective?.triggerAtMillis ?: Long.MAX_VALUE }
                    .thenBy { it.alarm.createdAt }
            )
        val disabledSorted = mapped
            .filter { !it.alarm.enabled }
            .sortedBy { it.alarm.createdAt }
        enabledSorted + disabledSorted
    }

    var selectedFilter by remember { mutableStateOf<TaskType?>(null) }
    val filteredItems = remember(displayItems, selectedFilter) {
        if (selectedFilter == null) displayItems
        else displayItems.filter { it.alarm.effectiveTaskType(it.linkedPreset) == selectedFilter }
    }

    val today = nowInstant.atZone(zone).toLocalDate()
    val groups = filteredItems.groupBy { it.effective?.triggerDateTime?.toLocalDate() }
    val nearest = filteredItems.firstOrNull()?.effective?.triggerAtMillis
    var alarmPendingDelete by remember { mutableStateOf<PeriodicAlarm?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (alarms.isNotEmpty()) AddButton(onCreateAlarm, "新建提醒")
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(bottom = innerPadding.calculateBottomPadding())) {
            ListHeader(
                title = "提醒",
                subtitle = when {
                    nearest != null -> "下次提醒 · ${AlarmScheduleCalculator.formatRelativeRemaining(nearest, nowMillis)}后"
                    filteredItems.isNotEmpty() -> "暂无已开启的提醒"
                    else -> null
                },
                showFilter = alarms.size > 1 || alarms.any { it.effectiveTaskType(presetsById[it.timerPresetId]) == TaskType.WORKOUT },
                selected = selectedFilter,
                onSelect = { selectedFilter = it },
            )
            if (runtimeTimerState.hasTimerEntry) {
                ActiveTimerBanner(runtimeTimerState, onReturnToActiveTimer, Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            }
            if ((permissionWarning != null || showPermissionTip) && alarms.any { it.enabled }) {
                PermissionBanner(
                    warning = permissionWarning,
                    onFix = onOpenPermissions,
                    onDismissTip = onDismissPermissionTip,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
            }
            if (alarms.isEmpty()) {
                EmptyListHint(Icons.Default.Alarm, "添加第一条提醒，比如每 3 天浇花", "＋ 新建提醒", onCreateAlarm)
            } else if (filteredItems.isEmpty()) {
                EmptyListHint(Icons.Default.Alarm, "暂无${selectedFilter?.label}提醒", "查看全部") { selectedFilter = null }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
                    groups.forEach { (date, entries) ->
                        item(key = "day-$date") {
                            SectionLabel(when (date) {
                                null -> "已关闭"
                                today -> "今天"
                                today.plusDays(1) -> "明天"
                                else -> AlarmScheduleCalculator.formatShortDate(date, refYear)
                            })
                        }
                        items(entries, key = { it.alarm.id }) { entry ->
                            val id = entry.alarm.id
                            AlarmRow(
                                item = entry, use24Hour = use24Hour, refYear = refYear,
                                onEdit = { onEditAlarm(id) },
                                onToggle = { onToggleAlarm(id, it) },
                                onSkip = { if (entry.effective?.activeSkippedDate == null) onSkipNext(id) else onUndoSkip(id) },
                                onDelete = { alarmPendingDelete = entry.alarm },
                                onOpenLinkedPreset = onOpenLinkedPreset,
                            )
                        }
                    }
                }
            }
        }
    }

    alarmPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { alarmPendingDelete = null },
            title = { Text("删除提醒") },
            text = {
                val extra = if (target.timerPresetId != null) "\n已关联的计时器预设会被保留。" else ""
                Text("确定删除「${target.name}」吗？删除后将取消该闹钟的全部提醒。$extra")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteAlarm(target.id)
                        alarmPendingDelete = null
                    },
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { alarmPendingDelete = null }) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun PermissionBanner(
    warning: String?,
    onFix: () -> Unit,
    onDismissTip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onFix),
        color = if (warning == null) colors.primaryContainer else colors.errorContainer,
    ) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (warning == null) Icons.Default.Alarm else Icons.Default.Warning, null, Modifier.size(18.dp))
            Text(
                warning ?: "闹钟只响铃、不弹窗？",
                Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (warning == null) {
                Text("去检查", style = MaterialTheme.typography.labelLarge)
                IconButton(onClick = onDismissTip) {
                    Icon(Icons.Default.Close, "不再提示", Modifier.size(18.dp))
                }
            } else {
                Text("去设置", Modifier.padding(end = 12.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlarmRow(
    item: AlarmDisplayItem,
    use24Hour: Boolean,
    refYear: Int,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onSkip: () -> Unit,
    onDelete: () -> Unit,
    onOpenLinkedPreset: (Long) -> Unit,
) {
    val alarm = item.alarm
    val skipped = item.effective?.activeSkippedDate
    val snoozing = item.effective?.isSnooze == true
    val skipLabel = when {
        !alarm.enabled || snoozing -> null
        skipped != null -> "撤销跳过"
        else -> "跳过下次"
    }
    var expanded by remember { mutableStateOf(false) }
    SwipeActions(onDelete, skipLabel, onSkip) {
        Row(
            Modifier.fillMaxWidth().combinedClickable(onClick = onEdit, onLongClick = { expanded = true })
                .padding(start = 20.dp, end = 2.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val time = item.effective?.triggerDateTime?.toLocalTime() ?: alarm.alarmTime
            val dim = if (alarm.enabled) 1f else 0.55f
            Text(
                AlarmScheduleCalculator.formatTime(time, use24Hour),
                modifier = Modifier.width(if (use24Hour) 76.dp else 94.dp).alpha(dim),
                fontSize = if (use24Hour) 21.sp else 16.sp,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            )
            Column(Modifier.weight(1f).alpha(dim), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(alarm.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val details = buildList {
                    if (snoozing) add("稍后提醒")
                    add(if (alarm.intervalDays == 1) "每天" else "每 ${alarm.intervalDays} 天")
                    item.linkedPreset?.let {
                        add(if (it.isWorkout) WorkoutProgressionEngine.formatTargetSummary(it) else it.name)
                    }
                }.joinToString(" · ")
                Text(
                    details, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (skipped != null) {
                    Text(
                        "已跳过 ${AlarmScheduleCalculator.formatShortDate(skipped, refYear)} · 撤销",
                        modifier = Modifier.clickable(onClick = onSkip).padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.primary, fontSize = 12.sp,
                    )
                }
            }
            TickSwitch(alarm.enabled, onToggle)
            Box {
                IconButton(onClick = { expanded = true }) {
                    Icon(Icons.Default.MoreHoriz, "更多操作", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(text = { Text("编辑") }, onClick = { expanded = false; onEdit() })
                    if (skipLabel != null) {
                        DropdownMenuItem(text = { Text(skipLabel) }, onClick = { expanded = false; onSkip() })
                    }
                    item.linkedPreset?.let { preset ->
                        DropdownMenuItem(text = { Text("查看计时 · ${preset.name}") }, onClick = {
                            expanded = false
                            onOpenLinkedPreset(preset.id)
                        })
                    }
                    DropdownMenuItem(text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                        onClick = { expanded = false; onDelete() })
                }
            }
        }
    }
    HorizontalDivider(Modifier.padding(start = 20.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
}
