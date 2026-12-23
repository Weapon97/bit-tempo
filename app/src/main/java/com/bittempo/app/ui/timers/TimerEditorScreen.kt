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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import com.bittempo.app.domain.model.ExerciseMode
import com.bittempo.app.domain.model.TaskType
import com.bittempo.app.domain.model.TempoConfig
import com.bittempo.app.domain.model.TempoCueMode
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.timer.TimerEngineMath
import com.bittempo.app.ui.components.EditorRow
import com.bittempo.app.ui.components.HmsInputDialog
import com.bittempo.app.ui.components.RepeatingIconButton
import com.bittempo.app.ui.components.SoftPill
import com.bittempo.app.ui.components.TickCard
import com.bittempo.app.ui.components.TickSwitch
import com.bittempo.app.ui.theme.PhaseColors

private enum class TimerStyle(val label: String) {
    SINGLE("普通计时"), INTERVAL("间歇计时"), REPS("按次训练"),
}

private enum class TimerParamSheet {
    PREPARE,
    WORK,
    REPS,
    REST,
    COOLDOWN,
    SETS,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerEditorScreen(
    existingPreset: TimerPreset?,
    settings: AppSettings,
    pickerCreateMode: Boolean,
    initialTaskType: TaskType = TaskType.LIFE,
    onCancel: () -> Unit,
    onSave: (TimerPreset, Boolean) -> Unit,
) {
    var name by remember(existingPreset?.id) { mutableStateOf(existingPreset?.name ?: "") }
    var style by remember(existingPreset?.id) {
        mutableStateOf(when {
            existingPreset?.isRepsMode == true -> TimerStyle.REPS
            existingPreset != null -> if (existingPreset.sets > 1) TimerStyle.INTERVAL else TimerStyle.SINGLE
            initialTaskType == TaskType.WORKOUT -> TimerStyle.INTERVAL
            else -> TimerStyle.SINGLE
        })
    }
    var trackTimedWorkout by remember(existingPreset?.id) {
        mutableStateOf(existingPreset?.isWorkout ?: (initialTaskType == TaskType.WORKOUT))
    }
    val isRepsMode = style == TimerStyle.REPS
    val isWorkout = isRepsMode || trackTimedWorkout
    val taskType = if (isWorkout) TaskType.WORKOUT else TaskType.LIFE
    val exerciseMode = if (isRepsMode) ExerciseMode.REPS else ExerciseMode.TIME
    var prepareSec by remember(existingPreset?.id) {
        mutableIntStateOf(existingPreset?.prepareSec ?: settings.defaultPrepareSec)
    }
    var workSec by remember(existingPreset?.id) { mutableIntStateOf(existingPreset?.workSec ?: 30) }
    var targetReps by remember(existingPreset?.id) { mutableIntStateOf(existingPreset?.targetReps ?: 5) }
    var repPrepSec by remember(existingPreset?.id) {
        mutableIntStateOf(existingPreset?.tempoConfig?.repPrepSec ?: 2)
    }
    var repActionSec by remember(existingPreset?.id) {
        mutableIntStateOf(existingPreset?.tempoConfig?.repActionSec ?: 4)
    }
    var tempoEnabled by remember(existingPreset?.id) {
        mutableStateOf(existingPreset?.tempoEnabled ?: false)
    }
    var tempoCueMode by remember(existingPreset?.id) {
        mutableStateOf(existingPreset?.tempoCueMode ?: TempoCueMode.BEEP)
    }
    var progressionStep by remember(existingPreset?.id) {
        mutableIntStateOf(
            existingPreset?.progressionStep
                ?: if (exerciseMode == ExerciseMode.REPS) 1 else 5
        )
    }
    var maxTargetValue by remember(existingPreset?.id) {
        mutableStateOf(existingPreset?.maxTargetValue)
    }

    var restSec by remember(existingPreset?.id) { mutableIntStateOf(existingPreset?.restSec ?: 60) }
    var cooldownSec by remember(existingPreset?.id) { mutableIntStateOf(existingPreset?.cooldownSec ?: 0) }
    var workLabel by remember(existingPreset?.id) { mutableStateOf(existingPreset?.workLabel ?: "动作") }
    var restLabel by remember(existingPreset?.id) { mutableStateOf(existingPreset?.restLabel ?: "休息") }
    var voiceAnnounceEnabled by remember(existingPreset?.id) {
        mutableStateOf(existingPreset?.voiceAnnounceEnabled ?: false)
    }
    var repeatSets by remember(existingPreset?.id) { mutableIntStateOf(existingPreset?.sets ?: 5) }
    val sets = if (style == TimerStyle.SINGLE) 1 else repeatSets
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
    var showCues by remember { mutableStateOf(false) }
    var showAdvancedOptions by remember { mutableStateOf(false) }

    val tempoConfig = TempoConfig(repPrepSec = repPrepSec, repActionSec = repActionSec)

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
            taskType = taskType,
            exerciseMode = exerciseMode,
            targetReps = targetReps.coerceIn(1, 200),
            tempoConfig = tempoConfig,
            tempoCueMode = tempoCueMode,
            progressionStep = progressionStep.coerceIn(1, 300),
            maxTargetValue = maxTargetValue?.takeIf { it >= (if (isRepsMode) targetReps else workSec) },
            tempoEnabled = tempoEnabled,
            workLabel = if (isWorkout) workLabel.trim().ifEmpty { "动作" }.take(10) else "动作",
            restLabel = if (isWorkout) restLabel.trim().ifEmpty { "休息" }.take(10) else "休息",
            cooldownSec = if (isWorkout) cooldownSec.coerceIn(0, 3600) else 0,
            voiceAnnounceEnabled = isWorkout && voiceAnnounceEnabled,
        )
    }

    val previewPreset = buildPreset()
    val cueSummary = buildList {
        if (soundEnabled) add("声音")
        if (vibrationEnabled) add("震动")
        if (countdownEnabled) add("倒数")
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
                        text = if (existingPreset != null) "编辑计时" else "新建计时",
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
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("保存并开始", fontSize = 16.sp, fontWeight = FontWeight.Bold)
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
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(30) },
                placeholder = { Text("计时名称，例如番茄专注、吊单杠") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimerStyle.entries.forEach { option ->
                    SoftPill(option.label, style == option) {
                        if ((option == TimerStyle.REPS) != isRepsMode) {
                            val reps = option == TimerStyle.REPS
                            val original = existingPreset?.takeIf { it.isRepsMode == reps }
                            maxTargetValue = original?.maxTargetValue
                            progressionStep = original?.progressionStep ?: if (reps) 1 else 5
                        }
                        if (option == TimerStyle.INTERVAL && style == TimerStyle.SINGLE && repeatSets == 1) repeatSets = 5
                        style = option
                    }
                }
            }
            Column {
                if (isRepsMode) {
                    EditorRow("每组目标", "$targetReps 次") { activeSheet = TimerParamSheet.REPS }
                } else {
                    val label = if (style == TimerStyle.SINGLE) "计时时长" else "每组${previewPreset.effectiveWorkLabel}"
                    EditorRow(label, TimerEngineMath.formatClock(workSec.toLong())) { activeSheet = TimerParamSheet.WORK }
                }
                if (style != TimerStyle.SINGLE) {
                    EditorRow("循环组数", "$sets 组") { activeSheet = TimerParamSheet.SETS }
                    if (sets > 1) {
                        EditorRow("组间${previewPreset.effectiveRestLabel}", if (restSec == 0) "无" else TimerEngineMath.formatClock(restSec.toLong())) {
                            activeSheet = TimerParamSheet.REST
                        }
                    }
                }
                EditorRow("开始前准备", if (prepareSec == 0) "无" else TimerEngineMath.formatClock(prepareSec.toLong())) {
                    activeSheet = TimerParamSheet.PREPARE
                }
                if (!isRepsMode) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("记入训练日历", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        TickSwitch(trackTimedWorkout) { trackTimedWorkout = it }
                    }
                }
            }
            if (isRepsMode) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SoftPill("自由按次", !tempoEnabled) { tempoEnabled = false }
                        SoftPill("节拍按次", tempoEnabled) { tempoEnabled = true }
                    }
                    Text(
                        if (tempoEnabled) "跟随节拍，自动进入下一组" else "动作不限时，做完手动结束本组",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                    )
                    AnimatedVisibility(visible = tempoEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            TempoStepperRow(
                                label = "准备间隔",
                                subtitle = "每次动作前缓冲（可设为 0 秒）",
                                value = repPrepSec,
                                unit = "秒",
                                minVal = 0,
                                maxVal = 30,
                                onChange = { repPrepSec = it },
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            TempoStepperRow(
                                label = "动作 / 离心",
                                subtitle = "每次动作受控时长",
                                value = repActionSec,
                                unit = "秒",
                                minVal = 1,
                                maxVal = 60,
                                onChange = { repActionSec = it },
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            Text("节拍提示方式", style = MaterialTheme.typography.bodyLarge)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TempoCueMode.entries.forEach { mode ->
                                    SoftPill(
                                        label = mode.label,
                                        selected = tempoCueMode == mode,
                                        onClick = { tempoCueMode = mode },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text(
                if (previewPreset.isFreeRepsMode) "动作不限时 · 组间休息共 ${TimerEngineMath.formatClock(previewPreset.totalRestSec)}"
                else "预计总时长  ${TimerEngineMath.formatClock(previewPreset.totalDurationSec)}",
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium,
            )
            EditorRow("提醒方式", cueSummary) { showCues = !showCues }
            if (showCues) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CompactTickSwitchRow("声音提示", soundEnabled) { soundEnabled = it }
                    CompactTickSwitchRow("震动提示", vibrationEnabled) { vibrationEnabled = it }
                    CompactTickSwitchRow("最后 3 秒倒数", countdownEnabled) { countdownEnabled = it }
                    CompactTickSwitchRow("计时时保持亮屏", keepScreenOn) { keepScreenOn = it }
                }
            }
            if (isWorkout) {
                EditorRow("训练设置", if (showAdvancedOptions) "收起" else "目标调整、冷身、语音") {
                    showAdvancedOptions = !showAdvancedOptions
                }
            }
            if (isWorkout && showAdvancedOptions) {
                val unit = if (isRepsMode) "次" else "秒"
                val stepOptions = if (isRepsMode) listOf(1, 2, 3) else listOf(5, 10, 15, 30)
                val capOptions = if (isRepsMode) listOf(8, 10, 12, 15, 20) else listOf(30, 60, 90, 120)

                TickCard(contentPadding = PaddingValues(vertical = 8.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("下次目标", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "训练后可根据体感选择是否调整目标",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text("每次调整", style = MaterialTheme.typography.bodyLarge)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            stepOptions.forEach { option ->
                                SoftPill(
                                    label = "±$option$unit",
                                    selected = progressionStep == option,
                                    onClick = {
                                        progressionStep = option
                                    },
                                )
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("目标上限", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "达到上限后提示切换更难的动作变式",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SoftPill(
                                label = "不设上限",
                                selected = maxTargetValue == null,
                                onClick = { maxTargetValue = null },
                            )
                            capOptions.filter { it >= (if (isRepsMode) targetReps else workSec) }.forEach { cap ->
                                val capLabel = if (isRepsMode) "${cap}次" else TimerEngineMath.formatCompactDuration(cap)
                                SoftPill(
                                    label = capLabel,
                                    selected = maxTargetValue == cap,
                                    onClick = { maxTargetValue = cap },
                                )
                            }
                        }
                    }
                }
            }

            if (isWorkout && showAdvancedOptions) {
                TickCard(contentPadding = PaddingValues(vertical = 8.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("阶段名称、冷身与语音", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "选择跑步组合时自动开启阶段播报",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val labelPresets = listOf(
                            "动作" to "休息",
                            "快跑" to "慢跑",
                            "冲刺" to "慢走",
                            "发力" to "放松",
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            labelPresets.forEach { (w, r) ->
                                SoftPill(
                                    label = "$w / $r",
                                    selected = workLabel == w && restLabel == r,
                                    onClick = {
                                        workLabel = w
                                        restLabel = r
                                        if (w == "快跑" || w == "冲刺") {
                                            voiceAnnounceEnabled = true
                                        }
                                    },
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = workLabel,
                                onValueChange = { workLabel = it.take(10) },
                                label = { Text("主阶段名") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = restLabel,
                                onValueChange = { restLabel = it.take(10) },
                                label = { Text("休息阶段名") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { activeSheet = TimerParamSheet.COOLDOWN }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("冷身 / 收尾", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = "末组结束后追加缓冲倒计时（如慢走拉伸）",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = if (cooldownSec == 0) "不冷身" else TimerEngineMath.formatClock(cooldownSec.toLong()),
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                color = if (cooldownSec > 0) PhaseColors.CooldownBg else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("阶段切换语音播报", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = "播报组数、阶段名与时长（听歌时自动压低音量）",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TickSwitch(
                                checked = voiceAnnounceEnabled,
                                onCheckedChange = { voiceAnnounceEnabled = it },
                            )
                        }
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
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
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
                TimerParamSheet.REPS -> RepsSheetContent(
                    reps = targetReps,
                    onChange = { targetReps = it },
                    onDone = { activeSheet = null },
                )
                TimerParamSheet.REST -> DurationSheetContent(
                    title = "${restLabel.trim().ifEmpty { "休息" }}时间",
                    subtitle = "仅在组间执行，最后一组完成后直接结束或进入冷身",
                    seconds = restSec,
                    minSec = 0,
                    maxSec = 86400,
                    quickPresets = listOf(0, 15, 30, 45, 60, 120, 180, 300),
                    onChange = { restSec = it },
                    onDone = { activeSheet = null },
                )
                TimerParamSheet.COOLDOWN -> DurationSheetContent(
                    title = "冷身 / 收尾时间",
                    subtitle = "末组完成后执行一次，设为 0 则直接结算",
                    seconds = cooldownSec,
                    minSec = 0,
                    maxSec = 3600,
                    quickPresets = listOf(0, 60, 120, 180, 300, 600),
                    onChange = { cooldownSec = it },
                    onDone = { activeSheet = null },
                )
                TimerParamSheet.SETS -> SetsSheetContent(
                    sets = sets,
                    onChange = { repeatSets = it },
                    onDone = { activeSheet = null },
                )
            }
        }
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
private fun TempoStepperRow(
    label: String,
    subtitle: String,
    value: Int,
    unit: String,
    minVal: Int,
    maxVal: Int,
    onChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RepeatingIconButton(
                onStep = { onChange((value - 1).coerceAtLeast(minVal)) },
                enabled = value > minVal,
                contentDescription = "减少$label",
                isAdd = false,
            )
            Text(
                text = "$value $unit",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
            )
            RepeatingIconButton(
                onStep = { onChange((value + 1).coerceAtMost(maxVal)) },
                enabled = value < maxVal,
                contentDescription = "增加$label",
                isAdd = true,
            )
        }
    }
}

@Composable
private fun RepsSheetContent(
    reps: Int,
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
            Text("每组目标次数", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "设置每组目标，训练时可以微调实际次数",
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
                onStep = { onChange((reps - 1).coerceAtLeast(1)) },
                enabled = reps > 1,
                contentDescription = "减少次数",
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
                        text = "$reps 次",
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 36.sp,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }
            RepeatingIconButton(
                onStep = { onChange((reps + 1).coerceAtMost(200)) },
                enabled = reps < 200,
                contentDescription = "增加次数",
                isAdd = true,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(3, 5, 6, 8, 10, 12, 15).forEach { count ->
                SoftPill(
                    label = "$count 次",
                    selected = reps == count,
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
        var input by remember { mutableStateOf(reps.toString()) }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showManualDialog = false },
            title = { Text("输入目标次数") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it.filter(Char::isDigit).take(3); err = null },
                        label = { Text("次数（1～200）") },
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
                        if (parsed == null || parsed !in 1..200) {
                            err = "请输入 1 到 200 之间的整数"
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
