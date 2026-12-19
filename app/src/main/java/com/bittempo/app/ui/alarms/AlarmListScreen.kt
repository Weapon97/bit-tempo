package com.bittempo.app.ui.alarms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.model.TimerRuntimeState
import com.bittempo.app.system.PermissionHealth
import com.bittempo.app.ui.components.ActiveTimerBanner
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private data class AlarmDisplayItem(
    val alarm: PeriodicAlarm,
    val effective: EffectiveSchedule?,
    val linkedPreset: TimerPreset?,
)

@OptIn(ExperimentalMaterial3Api::class)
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

    val nearestTrigger = remember(displayItems) {
        displayItems.firstOrNull { it.alarm.enabled }?.effective?.triggerAtMillis
    }

    var alarmPendingDelete by remember { mutableStateOf<PeriodicAlarm?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.primary,
                ),
                title = { Text("周期闹钟", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onCreateAlarm) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "新建闹钟",
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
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

            if (permissionHealth.hasAlarmSchedulingIssue) {
                PermissionWarningBanner(
                    permissionHealth = permissionHealth,
                    onFix = onOpenPermissions,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            if (alarms.isEmpty()) {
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
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("新建闹钟", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                // Header countdown line
                val headerText = if (nearestTrigger != null) {
                    "距离下一次响铃还有 ${AlarmScheduleCalculator.formatRelativeRemaining(nearestTrigger, nowMillis)}"
                } else {
                    "暂无已开启的闹钟"
                }
                Text(
                    text = headerText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (nearestTrigger != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(displayItems, key = { it.alarm.id }) { item ->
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
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "调度权限受限",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    text = "$reason，点击前往授权",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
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
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (alarm.enabled) 1f else 0.62f)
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
                    text = AlarmScheduleCalculator.formatTime(alarm.alarmTime, use24Hour),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                )
                Switch(
                    checked = alarm.enabled,
                    onCheckedChange = onToggle,
                )
            }

            Spacer(Modifier.height(2.dp))
            Text(
                text = "${alarm.name} · ${AlarmScheduleCalculator.formatIntervalLabel(alarm.intervalDays)}",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (alarm.remark.isNotBlank()) {
                Text(
                    text = alarm.remark,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (alarm.enabled && item.effective != null) {
                Spacer(Modifier.height(4.dp))
                val nextText = if (item.effective.isSnooze) {
                    "稍后提醒 ${AlarmScheduleCalculator.formatDateWithTime(item.effective.triggerDateTime, use24Hour, refYear)}（正常下次 ${AlarmScheduleCalculator.formatShortDate(item.effective.nextNormalDateTime.toLocalDate(), refYear)}）"
                } else {
                    "下次 ${AlarmScheduleCalculator.formatDateWithTime(item.effective.triggerDateTime, use24Hour, refYear)}"
                }
                Text(
                    text = nextText,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.primary,
                )

                item.effective.activeSkippedDate?.let { skipped ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "已跳过 ${AlarmScheduleCalculator.formatShortDate(skipped, refYear)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            if (hasSchedulingIssue) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "调度异常：权限不足，点击修复",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.clickable(onClick = onFixPermission),
                )
            }

            item.linkedPreset?.let { preset ->
                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenLinkedPreset(preset.id) },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            text = "关联计时器  ${preset.name}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (alarm.enabled) {
                    if (item.effective?.activeSkippedDate != null) {
                        OutlinedButton(onClick = onUndoSkip) {
                            Text("撤销跳过")
                        }
                    } else {
                        OutlinedButton(onClick = onSkipNext) {
                            Text("跳过下一次")
                        }
                    }
                } else {
                    Text(
                        text = "已关闭",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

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
        }
    }
}
