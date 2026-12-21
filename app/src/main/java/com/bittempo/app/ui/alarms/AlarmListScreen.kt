package com.bittempo.app.ui.alarms

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bittempo.app.R
import com.bittempo.app.domain.alarm.AlarmScheduleCalculator
import com.bittempo.app.domain.alarm.EffectiveSchedule
import com.bittempo.app.domain.model.PeriodicAlarm
import com.bittempo.app.domain.model.TaskType
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.model.TimerRuntimeState
import com.bittempo.app.domain.timer.TimerEngineMath
import com.bittempo.app.domain.workout.WorkoutProgressionEngine
import com.bittempo.app.system.PermissionHealth
import com.bittempo.app.ui.components.ActiveTimerBanner
import com.bittempo.app.ui.components.ModeFilterRow
import com.bittempo.app.ui.components.OrangeFab
import com.bittempo.app.ui.components.TaskModeBadge
import com.bittempo.app.ui.components.TickCard
import com.bittempo.app.ui.components.TickSwitch
import com.bittempo.app.ui.theme.ModeColors
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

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
    permissionHealth: PermissionHealth,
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
    val showFilterRow = alarms.size >= 2 || displayItems.any { it.alarm.effectiveTaskType(it.linkedPreset) == TaskType.WORKOUT }
    val filteredItems = remember(displayItems, selectedFilter) {
        if (selectedFilter == null) displayItems
        else displayItems.filter { it.alarm.effectiveTaskType(it.linkedPreset) == selectedFilter }
    }

    val nearestTrigger = remember(displayItems) {
        displayItems.firstOrNull { it.alarm.enabled }?.effective?.triggerAtMillis
    }

    var alarmPendingDelete by remember { mutableStateOf<PeriodicAlarm?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (alarms.isNotEmpty()) {
                OrangeFab(
                    onClick = onCreateAlarm,
                    contentDescription = "新建闹钟",
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottom = innerPadding.calculateBottomPadding()),
        ) {
            // TickTick-style airy minimal header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 10.dp),
            ) {
                Text(
                    text = "周期闹钟",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (alarms.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    val headerText = if (nearestTrigger != null) {
                        "距下次响铃 ${AlarmScheduleCalculator.formatRelativeRemaining(nearestTrigger, nowMillis)}"
                    } else {
                        "暂无已开启的闹钟"
                    }
                    Text(
                        text = headerText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (nearestTrigger != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (runtimeTimerState.isActive) {
                ActiveTimerBanner(
                    runtimeState = runtimeTimerState,
                    onReturnToTimer = onReturnToActiveTimer,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
            }

            if (permissionHealth.hasAlarmSchedulingIssue) {
                PermissionWarningBanner(
                    permissionHealth = permissionHealth,
                    onFix = onOpenPermissions,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
            }

            if (alarms.isNotEmpty() && showFilterRow) {
                ModeFilterRow(
                    selected = selectedFilter,
                    onSelect = { selectedFilter = it },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
            }

            if (alarms.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(86.dp)
                                .shadow(
                                    elevation = 8.dp,
                                    shape = RoundedCornerShape(26.dp),
                                    ambientColor = Color(0x18B88D5E),
                                    spotColor = Color(0x20B88D5E),
                                ),
                            shape = RoundedCornerShape(26.dp),
                            color = MaterialTheme.colorScheme.surface,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_bittempo_logo),
                                    contentDescription = "BitTempo",
                                    modifier = Modifier.size(60.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "还没有周期闹钟",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = "按固定天数循环提醒，如每 2 天吊单杠、每 3 天浇花，支持临时跳过而不打乱节奏",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = onCreateAlarm,
                            shape = RoundedCornerShape(26.dp),
                            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("新建闹钟", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else if (filteredItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "暂无${selectedFilter?.label ?: ""}闹钟",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { selectedFilter = null }) {
                            Text("查看全部")
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(filteredItems, key = { it.alarm.id }) { item ->
                        AlarmCard(
                            item = item,
                            use24Hour = use24Hour,
                            refYear = refYear,
                            hasSchedulingIssue = permissionHealth.hasAlarmSchedulingIssue && item.alarm.enabled,
                            onEdit = { onEditAlarm(item.alarm.id) },
                            onToggle = { enabled -> onToggleAlarm(item.alarm.id, enabled) },
                            onSkipNext = { onSkipNext(item.alarm.id) },
                            onUndoSkip = { onUndoSkip(item.alarm.id) },
                            onDeleteRequest = { alarmPendingDelete = item.alarm },
                            onOpenLinkedPreset = { presetId -> onOpenLinkedPreset(presetId) },
                            onFixPermission = onOpenPermissions,
                        )
                    }
                }
            }
        }
    }

    alarmPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { alarmPendingDelete = null },
            title = { Text("删除闹钟") },
            text = {
                val extra = if (target.timerPresetId != null) "\n已关联的计时器预设会被保留。" else ""
                Text("确定删除「${target.name}」吗？删除后将取消该闹钟的全部提醒调度。$extra")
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
private fun PermissionWarningBanner(
    permissionHealth: PermissionHealth,
    onFix: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reason = when {
        !permissionHealth.canScheduleExactAlarms -> "精确闹钟权限未开启，闹钟可能无法按时响铃"
        !permissionHealth.notificationsEnabled -> "通知权限未开启，响铃与后台提醒可能受限"
        else -> "部分提醒权限受限"
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onFix),
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "调度权限受限",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    text = "$reason，点此前往开启",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlarmCard(
    item: AlarmDisplayItem,
    use24Hour: Boolean,
    refYear: Int,
    hasSchedulingIssue: Boolean,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onSkipNext: () -> Unit,
    onUndoSkip: () -> Unit,
    onDeleteRequest: () -> Unit,
    onOpenLinkedPreset: (Long) -> Unit,
    onFixPermission: () -> Unit,
) {
    val alarm = item.alarm
    val effectiveMode = alarm.effectiveTaskType(item.linkedPreset)
    val isWorkout = effectiveMode == TaskType.WORKOUT
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var menuExpanded by remember { mutableStateOf(false) }

    TickCard(
        modifier = Modifier
            .alpha(if (alarm.enabled) 1f else 0.56f)
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = onEdit,
                onLongClick = { menuExpanded = true },
            ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = AlarmScheduleCalculator.formatTime(alarm.alarmTime, use24Hour),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                TaskModeBadge(taskType = effectiveMode)
            }
            TickSwitch(
                checked = alarm.enabled,
                onCheckedChange = onToggle,
            )
        }

        Spacer(Modifier.height(4.dp))
        val intervalText = AlarmScheduleCalculator.formatIntervalLabel(alarm.intervalDays)
        val subtitleLine = if (isWorkout && item.linkedPreset != null) {
            "${alarm.name} · ${WorkoutProgressionEngine.formatTargetSummary(item.linkedPreset)} · $intervalText"
        } else {
            "${alarm.name} · $intervalText"
        }
        Text(
            text = subtitleLine,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 15.sp,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (alarm.remark.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = alarm.remark,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (alarm.enabled && item.effective != null) {
            Spacer(Modifier.height(3.dp))
            val nextText = if (item.effective.isSnooze) {
                "稍后 ${AlarmScheduleCalculator.formatDateWithTime(item.effective.triggerDateTime, use24Hour, refYear)}"
            } else {
                "下次 ${AlarmScheduleCalculator.formatDateWithTime(item.effective.triggerDateTime, use24Hour, refYear)}"
            }
            Text(
                text = nextText,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (hasSchedulingIssue) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "调度异常：点击修复权限",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.clickable(onClick = onFixPermission),
            )
        }

        item.linkedPreset?.let { preset ->
            val pillBg = if (preset.isWorkout) {
                if (isDark) ModeColors.WorkoutBadgeBgDark else ModeColors.WorkoutBadgeBgLight
            } else {
                if (isDark) ModeColors.LifeBadgeBgDark else ModeColors.LifeBadgeBgLight
            }
            val pillFg = if (preset.isWorkout) {
                if (isDark) ModeColors.WorkoutBadgeFgDark else ModeColors.WorkoutBadgeFgLight
            } else {
                if (isDark) ModeColors.LifeBadgeFgDark else ModeColors.LifeBadgeFgLight
            }
            val pillIconTint = if (preset.isWorkout) {
                if (isDark) ModeColors.WorkoutAccentDark else ModeColors.WorkoutAccentLight
            } else {
                if (isDark) ModeColors.LifeAccentDark else ModeColors.LifeAccentLight
            }
            Spacer(Modifier.height(10.dp))
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onOpenLinkedPreset(preset.id) },
                shape = RoundedCornerShape(50),
                color = pillBg,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = pillIconTint,
                    )
                    Text(
                        text = if (preset.isWorkout) {
                            "${preset.name} · ${WorkoutProgressionEngine.formatTargetSummary(preset)}"
                        } else {
                            preset.name
                        },
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = pillFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val activeSkipped = item.effective?.activeSkippedDate
            if (alarm.enabled) {
                if (activeSkipped != null) {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onUndoSkip),
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Text(
                            text = "已跳过 ${AlarmScheduleCalculator.formatShortDate(activeSkipped, refYear)} · 撤销",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                } else {
                    Text(
                        text = "跳过下一次",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onSkipNext)
                            .padding(vertical = 6.dp, horizontal = 2.dp),
                    )
                }
            } else {
                Text(
                    text = "已关闭",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        Icons.Default.MoreHoriz,
                        contentDescription = "更多操作",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("编辑") },
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuExpanded = false
                            onDeleteRequest()
                        },
                    )
                }
            }
        }
    }
}
