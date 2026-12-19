package com.bittempo.app.ui.timers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bittempo.app.R
import com.bittempo.app.domain.alarm.AlarmScheduleCalculator
import com.bittempo.app.domain.model.PeriodicAlarm
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.model.TimerRuntimeState
import com.bittempo.app.domain.timer.TimerEngineMath
import com.bittempo.app.ui.components.ActiveTimerBanner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerListScreen(
    presets: List<TimerPreset>,
    alarms: List<PeriodicAlarm>,
    use24Hour: Boolean,
    runtimeTimerState: TimerRuntimeState,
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

    var presetPendingDelete by remember { mutableStateOf<TimerPreset?>(null) }
    var presetShowingLinks by remember { mutableStateOf<TimerPreset?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.primary,
                ),
                title = { Text("间歇计时", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onCreatePreset) {
                        Icon(Icons.Default.Add, contentDescription = "新建计时器预设")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (runtimeTimerState.isActive) {
                ActiveTimerBanner(
                    runtimeState = runtimeTimerState,
                    onReturnToTimer = onReturnToActiveTimer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            if (presets.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Surface(
                            modifier = Modifier.size(88.dp),
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_bittempo_logo),
                                    contentDescription = "BitTempo",
                                    modifier = Modifier.size(64.dp),
                                )
                            }
                        }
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
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("新建预设", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(presets, key = { it.id }) { preset ->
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
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    presetShowingLinks = null
                                    onOpenLinkedAlarm(alarm.id)
                                },
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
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

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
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

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .combinedClickable(
                onClick = onEdit,
                onLongClick = { menuExpanded = true },
            ),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = preset.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "更多操作")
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

            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ParamChip("准备 ${TimerEngineMath.formatDurationChinese(preset.prepareSec.toLong())}")
                ParamChip("动作 ${TimerEngineMath.formatDurationChinese(preset.workSec.toLong())}")
                ParamChip("休息 ${TimerEngineMath.formatDurationChinese(preset.restSec.toLong())}")
                ParamChip("${preset.sets} 组")
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "总时长 ${TimerEngineMath.formatClock(preset.totalDurationSec)}",
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (linkedCount > 0) {
                        Spacer(Modifier.height(4.dp))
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
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                            Text(
                                text = "已关联 $linkedCount 个闹钟",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }

                Button(
                    onClick = onStart,
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("开始", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ParamChip(label: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}
