package com.bittempo.app.ui.timers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bittempo.app.data.prefs.AppSettings
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.timer.TimerEngineMath
import com.bittempo.app.ui.components.DurationPickerCard
import com.bittempo.app.ui.components.RepeatingIconButton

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

    var nameError by remember { mutableStateOf<String?>(null) }
    var workError by remember { mutableStateOf<String?>(null) }
    var setsError by remember { mutableStateOf<String?>(null) }
    var showSetsInputDialog by remember { mutableStateOf(false) }

    fun validateAndBuild(): TimerPreset? {
        val trimmedName = name.trim().ifEmpty { "未命名计时器" }
        var valid = true
        if (trimmedName.length > 30) {
            nameError = "名称最多 30 个字符"
            valid = false
        }
        if (workSec < 1 || workSec > 86400) {
            workError = "动作时间需在 1 秒到 24 小时之间"
            valid = false
        }
        if (sets < 1 || sets > 999) {
            setsError = "循环组数需为 1～999 的整数"
            valid = false
        }
        if (!valid) return null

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

    val totalWork = TimerEngineMath.totalWorkSec(workSec, sets)
    val totalRest = TimerEngineMath.totalRestSec(restSec, sets)
    val totalDuration = TimerEngineMath.totalDurationSec(prepareSec, workSec, restSec, sets)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                navigationIcon = {
                    TextButton(onClick = onCancel) { Text("取消") }
                },
                title = {
                    Text(
                        text = if (existingPreset != null) "编辑计时器" else "新建计时器",
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                actions = {
                    TextButton(
                        onClick = { validateAndBuild()?.let { onSave(it, false) } }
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it.take(30)
                    nameError = null
                },
                label = { Text("预设名称（默认「未命名计时器」）") },
                placeholder = { Text("例如：吊单杠·基础训练、平板支撑") },
                singleLine = true,
                isError = nameError != null,
                supportingText = nameError?.let { err -> { Text(err) } },
                modifier = Modifier.fillMaxWidth(),
            )

            DurationPickerCard(
                title = "准备时间",
                subtitle = "整套开始前执行一次，设为 0 则直接开始动作",
                seconds = prepareSec,
                minSec = 0,
                maxSec = 3600,
                quickPresets = listOf(0, 3, 5, 10, 15, 30),
                onSecondsChange = { prepareSec = it },
            )

            DurationPickerCard(
                title = "动作时间",
                subtitle = "每组持续时长（点击数字可手动输入时分秒）",
                seconds = workSec,
                minSec = 1,
                maxSec = 86400,
                quickPresets = listOf(15, 30, 45, 60, 120, 300, 600, 1500),
                errorMessage = workError,
                onSecondsChange = {
                    workSec = it
                    workError = null
                },
            )

            DurationPickerCard(
                title = "休息时间",
                subtitle = "仅在组间执行，最后一组完成后不休息",
                seconds = restSec,
                minSec = 0,
                maxSec = 86400,
                quickPresets = listOf(0, 15, 30, 45, 60, 120, 300),
                onSecondsChange = { restSec = it },
            )

            // Sets card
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
                ) {
                    Text("循环组数", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "1～999 组，设为 1 组可当普通倒计时使用",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        RepeatingIconButton(
                            onStep = { sets = (sets - 1).coerceAtLeast(1); setsError = null },
                            enabled = sets > 1,
                            contentDescription = "减少组数",
                            isAdd = false,
                        )
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showSetsInputDialog = true },
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "$sets 组",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                )
                            }
                        }
                        RepeatingIconButton(
                            onStep = { sets = (sets + 1).coerceAtMost(999); setsError = null },
                            enabled = sets < 999,
                            contentDescription = "增加组数",
                            isAdd = true,
                        )
                    }

                    if (setsError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(setsError!!, color = MaterialTheme.colorScheme.error)
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(1, 3, 4, 5, 8, 10, 12).forEach { count ->
                            FilterChip(
                                selected = sets == count,
                                onClick = { sets = count; setsError = null },
                                label = { Text("$count 组") },
                            )
                        }
                    }
                }
            }

            // Live total duration summary card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("预计总时长", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = TimerEngineMath.formatClock(totalDuration),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "动作总计 ${TimerEngineMath.formatClock(totalWork)}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "休息总计 ${TimerEngineMath.formatClock(totalRest)}（${(sets - 1).coerceAtLeast(0)} 次）",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Cues & keep screen on card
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
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("提示与显示", style = MaterialTheme.typography.titleMedium)
                    ToggleRow("声音提示", "阶段切换时播放高区分度提示音", soundEnabled) { soundEnabled = it }
                    HorizontalDivider()
                    ToggleRow("震动提示", "双手占用或静音时用不同震动区分阶段", vibrationEnabled) { vibrationEnabled = it }
                    HorizontalDivider()
                    ToggleRow("最后 3 秒倒数提示", "每个阶段剩余 3、2、1 秒发出短提示", countdownEnabled) { countdownEnabled = it }
                    HorizontalDivider()
                    ToggleRow("屏幕常亮", "前台运行计时时保持屏幕常亮，暂停/完成自动释放", keepScreenOn) { keepScreenOn = it }
                }
            }

            if (!pickerCreateMode) {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { validateAndBuild()?.let { onSave(it, true) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(24.dp),
                ) {
                    Text("保存并开始计时", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }

    if (showSetsInputDialog) {
        var input by remember { mutableStateOf(sets.toString()) }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showSetsInputDialog = false },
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
                            sets = parsed
                            setsError = null
                            showSetsInputDialog = false
                        }
                    }
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showSetsInputDialog = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
