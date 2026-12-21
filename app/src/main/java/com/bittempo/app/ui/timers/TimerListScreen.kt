package com.bittempo.app.ui.timers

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
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.MoreHoriz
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bittempo.app.R
import com.bittempo.app.domain.alarm.AlarmScheduleCalculator
import com.bittempo.app.domain.model.PeriodicAlarm
import com.bittempo.app.domain.model.TaskType
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.model.TimerRuntimeState
import com.bittempo.app.domain.timer.TimerEngineMath
import com.bittempo.app.domain.workout.WorkoutProgressionEngine
import com.bittempo.app.ui.components.ActiveTimerBanner
import com.bittempo.app.ui.components.CircularPlayButton
import com.bittempo.app.ui.components.IntervalRhythmBar
import com.bittempo.app.ui.components.ModeFilterRow
import com.bittempo.app.ui.components.OrangeFab
import com.bittempo.app.ui.components.TaskModeBadge
import com.bittempo.app.ui.components.TickCard
import com.bittempo.app.ui.theme.ModeColors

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
    val showFilterRow = presets.size >= 2 || presets.any { it.isWorkout }
    val filteredPresets = remember(presets, selectedFilter) {
        if (selectedFilter == null) presets else presets.filter { it.taskType == selectedFilter }
    }

    var presetPendingDelete by remember { mutableStateOf<TimerPreset?>(null) }
    var presetShowingLinks by remember { mutableStateOf<TimerPreset?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (presets.isNotEmpty()) {
                OrangeFab(
                    onClick = onCreatePreset,
                    contentDescription = "新建计时器预设",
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 10.dp),
            ) {
                Text(
                    text = "间歇计时",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (presets.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "共 ${presets.size} 个训练预设，点右侧 ▶ 一键开练",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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

            if (presets.isNotEmpty() && showFilterRow) {
                ModeFilterRow(
                    selected = selectedFilter,
                    onSelect = { selectedFilter = it },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
            }

            if (presets.isEmpty()) {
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
                        Text("还没有间歇计时预设", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "配置准备、动作、休息和循环组数，点击一次开始即可解放双手自动完成训练",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = onCreatePreset,
                            shape = RoundedCornerShape(26.dp),
                            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("新建预设", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else if (filteredPresets.isEmpty()) {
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
                            text = "暂无${selectedFilter?.label ?: ""}预设",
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
                    items(filteredPresets, key = { it.id }) { preset ->
                        val linked = alarmsByPreset[preset.id].orEmpty()
                        TimerPresetCard(
                            preset = preset,
                            linkedCount = linked.size,
                            onEdit = { onEditPreset(preset.id) },
                            onStart = { onStartPreset(preset) },
                            onShowLinks = { presetShowingLinks = preset },
                            onDeleteRequest = { presetPendingDelete = preset },
                        )
                    }
                }
            }
        }
    }

    presetPendingDelete?.let { target ->
        val linkedCount = alarmsByPreset[target.id]?.size ?: 0
        val message = if (linkedCount > 0) {
            "此预设已关联 $linkedCount 个周期闹钟。删除后将自动解除关联，相关闹钟仍会正常响铃。"
        } else {
            "确定删除预设「${target.name}」吗？"
        }
        AlertDialog(
            onDismissRequest = { presetPendingDelete = null },
            title = { Text("删除计时器预设") },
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
            title = { Text("已关联的周期闹钟（${linkedAlarms.size}）") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
private fun TimerPresetCard(
    preset: TimerPreset,
    linkedCount: Int,
    onEdit: () -> Unit,
    onStart: () -> Unit,
    onShowLinks: () -> Unit,
    onDeleteRequest: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val linkColor = if (preset.isWorkout) {
        if (isDark) ModeColors.WorkoutAccentDark else ModeColors.WorkoutAccentLight
    } else {
        if (isDark) ModeColors.LifeAccentDark else ModeColors.LifeAccentLight
    }

    val specSummary = if (preset.isWorkout) {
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
            if (preset.voiceAnnounceEnabled) add("语音")
            val stepUnit = if (preset.isRepsMode) "次" else "秒"
            add("±${preset.progressionStep}$stepUnit")
        }.joinToString(" · ")
    } else {
        buildList {
            if (preset.prepareSec > 0) add("准备 ${TimerEngineMath.formatDurationChinese(preset.prepareSec.toLong())}")
            add("动作 ${TimerEngineMath.formatDurationChinese(preset.workSec.toLong())}")
            if (preset.restSec > 0) add("休息 ${TimerEngineMath.formatDurationChinese(preset.restSec.toLong())}")
            add("${preset.sets} 组")
        }.joinToString(" · ")
    }

    TickCard(
        modifier = Modifier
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
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = preset.name,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                TaskModeBadge(
                    taskType = preset.taskType,
                    extraLabel = if (preset.isWorkout) preset.exerciseMode.label else null,
                )
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(34.dp),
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

        Spacer(Modifier.height(10.dp))
        IntervalRhythmBar(preset = preset)

        Spacer(Modifier.height(10.dp))
        Text(
            text = specSummary,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (preset.isFreeRepsMode) {
                        if (preset.totalDurationSec > 0) "休 ${TimerEngineMath.formatClock(preset.totalDurationSec)}" else "自由按次"
                    } else {
                        TimerEngineMath.formatClock(preset.totalDurationSec)
                    },
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (linkedCount > 0) {
                    Spacer(Modifier.height(3.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onShowLinks)
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Alarm,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = linkColor,
                        )
                        Text(
                            text = "已关联 $linkedCount 个闹钟",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                            color = linkColor,
                        )
                    }
                }
            }

            CircularPlayButton(onClick = onStart)
        }
    }
}
