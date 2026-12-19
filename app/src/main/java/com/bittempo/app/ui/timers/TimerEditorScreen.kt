package com.bittempo.app.ui.timers

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bittempo.app.data.prefs.AppSettings
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.timer.TimerEngineMath
import com.bittempo.app.ui.components.HmsInputDialog
import com.bittempo.app.ui.components.IntervalRhythmBar
import com.bittempo.app.ui.components.RepeatingIconButton
import com.bittempo.app.ui.components.SoftPill
import com.bittempo.app.ui.components.TickCard
import com.bittempo.app.ui.components.TickSwitch
import com.bittempo.app.ui.theme.BrandColors
import com.bittempo.app.ui.theme.PhaseColors

private enum class TimerParamSheet {
    PREPARE,
    WORK,
    REST,
    SETS,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerEditorScreen(
    existingPreset: TimerPreset?,
    settings: AppSettings,
    pickerCreateMode: Boolean,
    onCancel: () -> Unit,
    onSave: (TimerPreset, Boolean) -> Unit,
) {
    var name by remember(existingPreset?.id) { mutableStateOf(existingPreset?.name ?: "") }
    var prepareSec by remember(existingPreset?.id) {
        mutableIntStateOf(existingPreset?.prepareSec ?: settings.defaultPrepareSec)
    }
    var workSec by remember(existingPreset?.id) { mutableIntStateOf(existingPreset?.workSec ?: 30) }
    var restSec by remember(existingPreset?.id) { mutableIntStateOf(existingPreset?.restSec ?: 60) }
    var sets by remember(existingPreset?.id) { mutableIntStateOf(existingPreset?.sets ?: 5) }
    var soundEnabled by remember(existingPreset?.id) {
        mutableStateOf(existingPreset?.soundEnabled ?: settings.defaultTimerSound)
    }
    var vibrationEnabled by remember(existingPreset?.id) {
        mutableStateOf(existingPreset?.vibrationEnabled ?: settings.defaultTimerVibration)
    }
    var countdownEnabled by remember(existingPreset?.id) {
        mutableStateOf(existingPreset?.countdownEnabled ?: settings.defaultTimerCountdown)
    }
    var keepScreenOn by remember(existingPreset?.id) {
        mutableStateOf(existingPreset?.keepScreenOn ?: settings.defaultKeepScreenOn)
    }

    var activeSheet by remember { mutableStateOf<TimerParamSheet?>(null) }
    var showAdvancedOptions by remember { mutableStateOf(false) }

    fun buildPreset(): TimerPreset {
        val trimmedName = name.trim().ifEmpty { "未命名计时器" }.take(30)
        return TimerPreset(
            id = existingPreset?.id ?: 0L,
            name = trimmedName,
            prepareSec = prepareSec.coerceIn(0, 3600),
            workSec = workSec.coerceIn(1, 86400),
            restSec = restSec.coerceIn(0, 86400),
            sets = sets.coerceIn(1, 999),
            soundEnabled = soundEnabled,
            vibrationEnabled = vibrationEnabled,
            countdownEnabled = countdownEnabled,
            keepScreenOn = keepScreenOn,
            createdAt = existingPreset?.createdAt ?: System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            lastUsedAt = existingPreset?.lastUsedAt,
        )
    }

    val previewPreset = remember(prepareSec, workSec, restSec, sets) {
        TimerPreset(prepareSec = prepareSec, workSec = workSec, restSec = restSec, sets = sets)
    }
    val totalWork = TimerEngineMath.totalWorkSec(workSec, sets)
    val totalRest = TimerEngineMath.totalRestSec(restSec, sets)
    val totalDuration = TimerEngineMath.totalDurationSec(prepareSec, workSec, restSec, sets)

    val cueSummary = buildList {
        if (soundEnabled) add("声音")
        if (vibrationEnabled) add("震动")
        if (countdownEnabled) add("3秒倒数")
        if (keepScreenOn) add("常亮")
    }.ifEmpty { listOf("纯视觉模式") }.joinToString(" · ")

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
                        text = if (existingPreset != null) "编辑计时器" else "新建计时器",
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                actions = {
                    TextButton(onClick = { onSave(buildPreset(), false) }) {
                        Text("保存", fontWeight = FontWeight.Bold)
                    }
                },
            )
        },
        bottomBar = {
            if (!pickerCreateMode) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    Button(
                        onClick = { onSave(buildPreset(), true) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = RoundedCornerShape(27.dp),
                    ) {
                        Text("保存并开始计时", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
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
            // Minimal borderless name card
            TickCard {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    placeholder = { Text("名称（如：吊单杠、平板支撑）") },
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
            }

            // 2x2 Floating core parameter grid
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ParamMetricTile(
                        title = "准备",
                        value = if (prepareSec == 0) "不准备" else TimerEngineMath.formatClock(prepareSec.toLong()),
                        caption = "开始前一次",
                        dotColor = PhaseColors.PrepareBg,
                        onClick = { activeSheet = TimerParamSheet.PREPARE },
                        modifier = Modifier.weight(1f),
                    )
                    ParamMetricTile(
                        title = "动作",
                        value = TimerEngineMath.formatClock(workSec.toLong()),
                        caption = "每组持续",
                        dotColor = PhaseColors.WorkBg,
                        onClick = { activeSheet = TimerParamSheet.WORK },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ParamMetricTile(
                        title = "休息",
                        value = if (restSec == 0) "不休息" else TimerEngineMath.formatClock(restSec.toLong()),
                        caption = "组间执行",
                        dotColor = PhaseColors.RestBg,
                        onClick = { activeSheet = TimerParamSheet.REST },
                        modifier = Modifier.weight(1f),
                    )
                    ParamMetricTile(
                        title = "循环组数",
                        value = "$sets 组",
                        caption = if (sets == 1) "单次倒计时" else "末组不休息",
                        dotColor = BrandColors.Orange,
                        onClick = { activeSheet = TimerParamSheet.SETS },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Live rhythm + total duration summary card
            TickCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "预计总时长",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "动作 ${TimerEngineMath.formatClock(totalWork)} · 休息 ${TimerEngineMath.formatClock(totalRest)}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                        )
                    }
                    Text(
                        text = TimerEngineMath.formatClock(totalDuration),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.height(12.dp))
                IntervalRhythmBar(preset = previewPreset)
            }

            // Collapsible cue & screen-on card
            TickCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { showAdvancedOptions = !showAdvancedOptions }
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("提醒方式", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = cueSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = if (showAdvancedOptions) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (showAdvancedOptions) "收起" else "展开",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                AnimatedVisibility(visible = showAdvancedOptions) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, bottom = 14.dp),
                    ) {
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        CompactTickSwitchRow("声音提示", soundEnabled) { soundEnabled = it }
                        CompactTickSwitchRow("震动提示", vibrationEnabled) { vibrationEnabled = it }
                        CompactTickSwitchRow("最后 3 秒倒数", countdownEnabled) { countdownEnabled = it }
                        CompactTickSwitchRow("计时时屏幕常亮", keepScreenOn) { keepScreenOn = it }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    // BottomSheet parameter adjuster
    activeSheet?.let { sheet ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeSheet = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            when (sheet) {
                TimerParamSheet.PREPARE -> DurationSheetContent(
                    title = "准备时间",
                    subtitle = "整套开始前执行一次，设为 0 则立即动作",
                    seconds = prepareSec,
                    minSec = 0,
                    maxSec = 3600,
                    quickPresets = listOf(0, 3, 5, 10, 15, 30),
                    onChange = { prepareSec = it },
                    onDone = { activeSheet = null },
                )
                TimerParamSheet.WORK -> DurationSheetContent(
                    title = "动作时间",
                    subtitle = "每组持续时长，点击数字可直接输入时分秒",
                    seconds = workSec,
                    minSec = 1,
                    maxSec = 86400,
                    quickPresets = listOf(15, 30, 45, 60, 120, 300, 600, 1500),
                    onChange = { workSec = it },
                    onDone = { activeSheet = null },
                )
                TimerParamSheet.REST -> DurationSheetContent(
                    title = "休息时间",
                    subtitle = "仅在组间执行，最后一组完成后直接结束",
                    seconds = restSec,
                    minSec = 0,
                    maxSec = 86400,
                    quickPresets = listOf(0, 15, 30, 45, 60, 120, 300),
                    onChange = { restSec = it },
                    onDone = { activeSheet = null },
                )
                TimerParamSheet.SETS -> SetsSheetContent(
                    sets = sets,
                    onChange = { sets = it },
                    onDone = { activeSheet = null },
                )
            }
        }
    }
}

@Composable
private fun ParamMetricTile(
    title: String,
    value: String,
    caption: String,
    dotColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TickCard(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineLarge.copy(
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = caption,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DurationSheetContent(
    title: String,
    subtitle: String,
    seconds: Int,
    minSec: Int,
    maxSec: Int,
    quickPresets: List<Int>,
    onChange: (Int) -> Unit,
    onDone: () -> Unit,
) {
    var showHmsDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val stepSize = if (seconds >= 300) 10 else if (seconds >= 60) 5 else 1
            RepeatingIconButton(
                onStep = { onChange((seconds - stepSize).coerceAtLeast(minSec)) },
                enabled = seconds > minSec,
                contentDescription = "减少$title",
                isAdd = false,
            )
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { showHmsDialog = true },
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = TimerEngineMath.formatClock(seconds.toLong()),
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 36.sp,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }
            RepeatingIconButton(
                onStep = { onChange((seconds + stepSize).coerceAtMost(maxSec)) },
                enabled = seconds < maxSec,
                contentDescription = "增加$title",
                isAdd = true,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            quickPresets.forEach { preset ->
                val chipText = when {
                    preset == 0 -> "0 秒"
                    preset < 60 -> "$preset 秒"
                    preset % 60 == 0 -> "${preset / 60} 分钟"
                    else -> TimerEngineMath.formatClock(preset.toLong())
                }
                SoftPill(
                    label = chipText,
                    selected = seconds == preset,
                    onClick = { onChange(preset.coerceIn(minSec, maxSec)) },
                )
            }
        }

        Button(
            onClick = onDone,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(26.dp),
        ) {
            Text("完成", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
    }

    if (showHmsDialog) {
        HmsInputDialog(
            title = "输入$title",
            initialSeconds = seconds,
            minSec = minSec,
            maxSec = maxSec,
            onConfirm = {
                onChange(it)
                showHmsDialog = false
            },
            onDismiss = { showHmsDialog = false },
        )
    }
}

@Composable
private fun SetsSheetContent(
    sets: Int,
    onChange: (Int) -> Unit,
    onDone: () -> Unit,
) {
    var showManualDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("循环组数", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "1～999 组，设为 1 组可当普通倒计时使用",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            RepeatingIconButton(
                onStep = { onChange((sets - 1).coerceAtLeast(1)) },
                enabled = sets > 1,
                contentDescription = "减少组数",
                isAdd = false,
            )
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { showManualDialog = true },
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "$sets 组",
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 36.sp,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }
            RepeatingIconButton(
                onStep = { onChange((sets + 1).coerceAtMost(999)) },
                enabled = sets < 999,
                contentDescription = "增加组数",
                isAdd = true,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(1, 3, 4, 5, 6, 8, 10, 12).forEach { count ->
                SoftPill(
                    label = "$count 组",
                    selected = sets == count,
                    onClick = { onChange(count) },
                )
            }
        }

        Button(
            onClick = onDone,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(26.dp),
        ) {
            Text("完成", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
    }

    if (showManualDialog) {
        var input by remember { mutableStateOf(sets.toString()) }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showManualDialog = false },
            title = { Text("输入循环组数") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it.filter(Char::isDigit).take(3); err = null },
                        label = { Text("组数（1～999）") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = input.toIntOrNull()
                        if (parsed == null || parsed !in 1..999) {
                            err = "请输入 1 到 999 之间的整数"
                        } else {
                            onChange(parsed)
                            showManualDialog = false
                        }
                    }
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showManualDialog = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun CompactTickSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        TickSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
