package com.bittempo.app.ui.calendar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bittempo.app.domain.alarm.AlarmScheduleCalculator
import com.bittempo.app.domain.model.ExerciseMode
import com.bittempo.app.domain.model.PeriodicAlarm
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.model.TimerRuntimeState
import com.bittempo.app.domain.model.WorkoutFeedback
import com.bittempo.app.domain.model.WorkoutLog
import com.bittempo.app.domain.timer.TimerEngineMath
import com.bittempo.app.domain.workout.TrendPoint
import com.bittempo.app.domain.workout.WorkoutCalendarCalculator
import com.bittempo.app.ui.components.ActiveTimerBanner
import com.bittempo.app.ui.components.RepeatingIconButton
import com.bittempo.app.ui.components.SoftPill
import com.bittempo.app.ui.components.TickCard
import com.bittempo.app.ui.theme.BrandColors
import com.bittempo.app.ui.theme.ModeColors
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

private val FeedbackEasyColor = Color(0xFF16A34A)
private val FeedbackRightColor = ModeColors.TempoElectricBlue
private val FeedbackHardColor = BrandColors.Orange

private fun feedbackColor(feedback: WorkoutFeedback?): Color = when (feedback) {
    WorkoutFeedback.EASY -> FeedbackEasyColor
    WorkoutFeedback.JUST_RIGHT -> FeedbackRightColor
    WorkoutFeedback.HARD -> FeedbackHardColor
    null -> BrandColors.Orange
}

private data class FilterOption(
    val presetId: Long?,
    val presetName: String?,
    val label: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutCalendarScreen(
    workoutLogs: List<WorkoutLog>,
    presets: List<TimerPreset>,
    alarms: List<PeriodicAlarm>,
    use24Hour: Boolean,
    runtimeTimerState: TimerRuntimeState,
    snackbarHostState: SnackbarHostState,
    onAddManualLog: (WorkoutLog) -> Unit,
    onDeleteLog: (Long) -> Unit,
    onCreateWorkoutPreset: () -> Unit,
    onReturnToActiveTimer: () -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    var displayedMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var selectedDate by remember { mutableStateOf(today) }
    var selectedFilter by remember { mutableStateOf<FilterOption>(FilterOption(null, null, "全部训练")) }
    var showManualSheet by remember { mutableStateOf(false) }
    var logPendingDelete by remember { mutableStateOf<WorkoutLog?>(null) }

    val workoutPresets = remember(presets) { presets.filter { it.isWorkout } }
    val workoutPresetIds = remember(workoutPresets) { workoutPresets.map { it.id }.toSet() }

    // Build filter chips from active workout presets + any archived names still in logs
    val filterOptions = remember(workoutPresets, workoutLogs) {
        val list = mutableListOf(FilterOption(null, null, "全部训练"))
        workoutPresets.forEach { preset ->
            list.add(FilterOption(preset.id, preset.name, preset.name))
        }
        val activeIds = workoutPresets.map { it.id }.toSet()
        val archivedNames = workoutLogs
            .filter { it.presetId == null || it.presetId !in activeIds }
            .map { it.presetName }
            .distinct()
        archivedNames.forEach { name ->
            if (list.none { it.label == name }) {
                list.add(FilterOption(null, name, name))
            }
        }
        list
    }

    val filteredLogs = remember(workoutLogs, selectedFilter) {
        when {
            selectedFilter.presetId != null -> workoutLogs.filter { it.presetId == selectedFilter.presetId }
            selectedFilter.presetName != null -> workoutLogs.filter { it.presetName == selectedFilter.presetName }
            else -> workoutLogs
        }
    }

    val filteredAlarms = remember(alarms, workoutPresetIds, selectedFilter) {
        when {
            selectedFilter.presetId != null -> alarms.filter {
                it.enabled && it.timerPresetId == selectedFilter.presetId
            }
            selectedFilter.presetName != null -> emptyList()
            else -> alarms.filter {
                it.enabled && (it.taskType == com.bittempo.app.domain.model.TaskType.WORKOUT ||
                    (it.timerPresetId != null && it.timerPresetId in workoutPresetIds))
            }
        }
    }

    val streakIntervalDays = remember(filteredAlarms) {
        filteredAlarms.minOfOrNull { it.intervalDays } ?: 2
    }

    val summary = remember(filteredLogs, displayedMonth, streakIntervalDays, today) {
        WorkoutCalendarCalculator.computeMonthSummary(
            allLogs = filteredLogs,
            month = displayedMonth,
            intervalDays = streakIntervalDays,
            today = today,
        )
    }

    val logsByDate = remember(filteredLogs) {
        filteredLogs.groupBy { it.date }
    }

    val plannedDates = remember(displayedMonth, filteredAlarms, today) {
        WorkoutCalendarCalculator.computePlannedDatesInMonth(
            month = displayedMonth,
            alarms = filteredAlarms,
            today = today,
        )
    }

    val selectedDayLogs = remember(logsByDate, selectedDate) {
        logsByDate[selectedDate].orEmpty().sortedByDescending { it.completedAtWallMs }
    }

    val isSingleExerciseSelected = selectedFilter.presetId != null || selectedFilter.presetName != null
    val selectedPreset = remember(workoutPresets, selectedFilter) {
        selectedFilter.presetId?.let { id -> workoutPresets.firstOrNull { it.id == id } }
    }
    val trendPoints = remember(filteredLogs, isSingleExerciseSelected) {
        if (isSingleExerciseSelected) WorkoutCalendarCalculator.computeTrendPoints(filteredLogs, maxPoints = 12)
        else emptyList()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 14.dp,
                bottom = innerPadding.calculateBottomPadding() + 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Airy TickTick Header + compact manual backfill button
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "训练日历",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "专注运动打卡与 RM 进阶轨迹",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { showManualSheet = true },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "补卡",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "补卡",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            if (runtimeTimerState.isActive) {
                item {
                    ActiveTimerBanner(
                        runtimeState = runtimeTimerState,
                        onReturnToTimer = onReturnToActiveTimer,
                    )
                }
            }

            // 2. Preset filter pills
            if (filterOptions.size > 1) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        filterOptions.forEach { option ->
                            SoftPill(
                                label = option.label,
                                selected = selectedFilter == option,
                                onClick = { selectedFilter = option },
                            )
                        }
                    }
                }
            }

            // 3. TickTick 3-column summary stats card
            item {
                TickCard(
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(vertical = 16.dp, horizontal = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatMetricColumn(
                            label = "本月训练",
                            value = "${summary.monthActiveDays}",
                            unit = "天",
                            caption = "${displayedMonth.monthValue} 月共 ${summary.monthSessionCount} 次",
                            accent = BrandColors.Orange,
                            modifier = Modifier.weight(1f),
                        )
                        VerticalHairline()
                        StatMetricColumn(
                            label = "周期连签",
                            value = "${summary.cycleStreak}",
                            unit = "次",
                            caption = if (filteredAlarms.isNotEmpty()) "每${summary.streakIntervalDays}天内不断签" else "按${summary.streakIntervalDays}天窗口",
                            accent = FeedbackEasyColor,
                            modifier = Modifier.weight(1f),
                        )
                        VerticalHairline()
                        StatMetricColumn(
                            label = "累计训练",
                            value = "${summary.totalSessionCount}",
                            unit = "次",
                            caption = "全部历史记录",
                            accent = FeedbackRightColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // 4. TickTick Borderless Monthly Calendar Card
            item {
                MonthlyCalendarCard(
                    month = displayedMonth,
                    today = today,
                    selectedDate = selectedDate,
                    logsByDate = logsByDate,
                    plannedDates = plannedDates,
                    onPrevMonth = { displayedMonth = displayedMonth.minusMonths(1) },
                    onNextMonth = { displayedMonth = displayedMonth.plusMonths(1) },
                    onJumpToday = {
                        displayedMonth = YearMonth.from(today)
                        selectedDate = today
                    },
                    onSelectDate = { date -> selectedDate = date },
                )
            }

            // 5. Single-exercise RM progression trend chart
            if (isSingleExerciseSelected && trendPoints.size >= 2) {
                item {
                    val isReps = selectedPreset?.exerciseMode == ExerciseMode.REPS ||
                        filteredLogs.firstOrNull()?.exerciseMode == ExerciseMode.REPS
                    val unit = if (isReps) "次" else "秒"
                    ProgressionTrendCard(
                        title = "${selectedFilter.label} · RM 进阶趋势",
                        points = trendPoints,
                        unit = unit,
                    )
                }
            }

            // 6. Selected date agenda header
            item {
                val weekday = selectedDate.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.SIMPLIFIED_CHINESE)
                val dateLabel = AlarmScheduleCalculator.formatShortDate(selectedDate, today.year)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "$dateLabel · ${if (selectedDate == today) "今天" else weekday}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "+ 补录当天",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showManualSheet = true }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            }

            // 7. Day workout log cards (or serene empty card)
            if (selectedDayLogs.isEmpty()) {
                item {
                    TickCard(
                        cornerRadius = 20.dp,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 22.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.FitnessCenter,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                text = when {
                                    selectedDate in plannedDates -> "这一天有计划中的运动训练"
                                    else -> "当天暂无训练记录"
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { showManualSheet = true }) {
                                    Text("为这天补卡")
                                }
                                if (workoutPresets.isEmpty()) {
                                    TextButton(onClick = onCreateWorkoutPreset) {
                                        Text("新建运动预设")
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                items(selectedDayLogs, key = { it.id }) { log ->
                    WorkoutLogCard(
                        log = log,
                        use24Hour = use24Hour,
                        zone = zone,
                        onDeleteRequest = { logPendingDelete = log },
                    )
                }
            }
        }
    }

    if (showManualSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showManualSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            ManualCheckInSheetContent(
                targetDate = selectedDate,
                todayYear = today.year,
                workoutPresets = workoutPresets,
                preselectedPreset = selectedPreset,
                onSave = { log ->
                    onAddManualLog(log)
                    showManualSheet = false
                },
            )
        }
    }

    logPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { logPendingDelete = null },
            title = { Text("删除训练记录") },
            text = {
                Text("确定删除「${target.presetName}」在 ${AlarmScheduleCalculator.formatShortDate(target.date, today.year)} 的记录吗？")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteLog(target.id)
                        logPendingDelete = null
                    }
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { logPendingDelete = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun StatMetricColumn(
    label: String,
    value: String,
    unit: String,
    caption: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum",
                ),
                color = accent,
            )
            Spacer(Modifier.width(2.dp))
            Text(
                text = unit,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 5.dp),
            )
        }
        Text(
            text = caption,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun VerticalHairline() {
    Box(
        modifier = Modifier
            .width(0.5.dp)
            .height(48.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

@Composable
private fun MonthlyCalendarCard(
    month: YearMonth,
    today: LocalDate,
    selectedDate: LocalDate,
    logsByDate: Map<LocalDate, List<WorkoutLog>>,
    plannedDates: Set<LocalDate>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToday: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
) {
    val firstOfMonth = month.atDay(1)
    val leadingBlanks = firstOfMonth.dayOfWeek.value - 1 // Monday = 1 -> 0 blanks
    val daysInMonth = month.lengthOfMonth()
    val totalCells = leadingBlanks + daysInMonth
    val rows = (totalCells + 6) / 7
    val showJumpToday = month != YearMonth.from(today) || selectedDate != today

    TickCard(
        cornerRadius = 24.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
    ) {
        // Month switcher header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrevMonth, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "上个月")
                }
                Text(
                    text = "${month.year} 年 ${month.monthValue} 月",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                )
                IconButton(onClick = onNextMonth, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "下个月")
                }
            }
            if (showJumpToday) {
                Surface(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onJumpToday),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = "今天",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        // Monday-first weekday labels
        val weekdays = listOf("一", "二", "三", "四", "五", "六", "日")
        Row(modifier = Modifier.fillMaxWidth()) {
            weekdays.forEach { day ->
                Text(
                    text = day,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        for (rowIdx in 0 until rows) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (colIdx in 0 until 7) {
                    val cellIdx = rowIdx * 7 + colIdx
                    val dayNum = cellIdx - leadingBlanks + 1
                    if (dayNum in 1..daysInMonth) {
                        val date = month.atDay(dayNum)
                        val dayLogs = logsByDate[date].orEmpty()
                        val hasCompleted = dayLogs.isNotEmpty()
                        val isPlanned = date in plannedDates && !hasCompleted
                        val dotColor = if (hasCompleted) {
                            feedbackColor(WorkoutCalendarCalculator.dominantFeedbackForDay(dayLogs))
                        } else {
                            null
                        }
                        CalendarDayCell(
                            dayNumber = dayNum,
                            isSelected = date == selectedDate,
                            isToday = date == today,
                            completedColor = dotColor,
                            isPlanned = isPlanned,
                            onClick = { onSelectDate(date) },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f).height(44.dp))
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(10.dp))
        // Subtle TickTick legend row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendDotItem("轻松", FeedbackEasyColor)
            Spacer(Modifier.width(14.dp))
            LegendDotItem("刚好", FeedbackRightColor)
            Spacer(Modifier.width(14.dp))
            LegendDotItem("吃力", FeedbackHardColor)
            Spacer(Modifier.width(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .border(1.2.dp, BrandColors.Orange.copy(alpha = 0.7f), CircleShape),
                )
                Text(
                    text = "计划",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    dayNumber: Int,
    isSelected: Boolean,
    isToday: Boolean,
    completedColor: Color?,
    isPlanned: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val circleModifier = Modifier
            .size(36.dp)
            .then(
                when {
                    isSelected -> Modifier
                        .shadow(4.dp, CircleShape, ambientColor = BrandColors.Orange.copy(alpha = 0.3f), spotColor = BrandColors.Orange.copy(alpha = 0.4f))
                        .clip(CircleShape)
                        .background(BrandColors.Orange)
                    completedColor != null -> Modifier
                        .clip(CircleShape)
                        .background(completedColor.copy(alpha = 0.14f))
                    isToday -> Modifier
                        .border(1.5.dp, BrandColors.Orange, CircleShape)
                    isPlanned -> Modifier
                        .border(1.dp, BrandColors.Orange.copy(alpha = 0.45f), CircleShape)
                    else -> Modifier
                }
            )

        Box(modifier = circleModifier, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = dayNumber.toString(),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = when {
                            isSelected || isToday || completedColor != null -> FontWeight.Bold
                            else -> FontWeight.Normal
                        },
                        fontFeatureSettings = "tnum",
                    ),
                    color = when {
                        isSelected -> Color.White
                        isToday -> BrandColors.Orange
                        completedColor != null -> completedColor
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                )
                if (completedColor != null && !isSelected) {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(completedColor),
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDotItem(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ProgressionTrendCard(
    title: String,
    points: List<TrendPoint>,
    unit: String,
) {
    val firstVal = points.first().value
    val latestVal = points.last().value
    val delta = latestVal - firstVal
    val deltaText = when {
        delta > 0 -> "+$delta$unit"
        delta < 0 -> "$delta$unit"
        else -> "稳定"
    }
    val deltaColor = when {
        delta > 0 -> FeedbackEasyColor
        delta < 0 -> FeedbackHardColor
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val minVal = points.minOf { it.value }
    val maxVal = points.maxOf { it.value }
    val span = (maxVal - minVal).coerceAtLeast(1)

    TickCard(
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = CircleShape,
                color = deltaColor.copy(alpha = 0.14f),
            ) {
                Text(
                    text = deltaText,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = deltaColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        val lineColor = BrandColors.Orange
        val gridColor = MaterialTheme.colorScheme.outlineVariant

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp),
        ) {
            val padX = 12.dp.toPx()
            val padY = 12.dp.toPx()
            val chartW = (size.width - padX * 2).coerceAtLeast(1f)
            val chartH = (size.height - padY * 2).coerceAtLeast(1f)

            // Subtle dashed horizontal guide lines
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            drawLine(gridColor, Offset(padX, padY), Offset(size.width - padX, padY), strokeWidth = 1f, pathEffect = dash)
            drawLine(gridColor, Offset(padX, size.height - padY), Offset(size.width - padX, size.height - padY), strokeWidth = 1f, pathEffect = dash)

            val coords = points.mapIndexed { idx, pt ->
                val x = padX + if (points.size == 1) chartW / 2f else (idx.toFloat() / (points.size - 1)) * chartW
                val normY = if (maxVal == minVal) 0.5f else (pt.value - minVal).toFloat() / span.toFloat()
                val y = padY + (1f - normY) * chartH
                Offset(x, y)
            }

            // Soft area fill under the curve
            val fillPath = Path().apply {
                moveTo(coords.first().x, size.height - padY)
                coords.forEach { lineTo(it.x, it.y) }
                lineTo(coords.last().x, size.height - padY)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.22f), lineColor.copy(alpha = 0.01f)),
                    startY = padY,
                    endY = size.height - padY,
                ),
            )

            // Line stroke
            val strokePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) lineTo(coords[i].x, coords[i].y)
            }
            drawPath(
                path = strokePath,
                color = lineColor,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )

            // Colored dots matching feedback tier
            coords.forEachIndexed { idx, pos ->
                val dotColor = feedbackColor(points[idx].feedback)
                drawCircle(color = Color.White, radius = 5.5.dp.toPx(), center = pos)
                drawCircle(color = dotColor, radius = 4.dp.toPx(), center = pos)
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val firstDate = points.first().date
            val lastDate = points.last().date
            Text(
                text = "${firstDate.monthValue}/${firstDate.dayOfMonth} · ${firstVal}$unit",
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "峰值 ${maxVal}$unit",
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "${lastDate.monthValue}/${lastDate.dayOfMonth} · ${latestVal}$unit",
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun WorkoutLogCard(
    log: WorkoutLog,
    use24Hour: Boolean,
    zone: ZoneId,
    onDeleteRequest: () -> Unit,
) {
    val accent = feedbackColor(log.feedback)
    val timeText = remember(log.completedAtWallMs, use24Hour) {
        val lt = Instant.ofEpochMilli(log.completedAtWallMs).atZone(zone).toLocalTime()
        AlarmScheduleCalculator.formatTime(lt, use24Hour)
    }
    val metricLine = buildString {
        if (log.exerciseMode == ExerciseMode.REPS) {
            append("${log.completedSets}组 × ${log.targetValue}次")
            log.actualTotalReps?.let { append("（实完 ${it}次）") }
        } else {
            append("${log.completedSets}组 × ${TimerEngineMath.formatCompactDuration(log.targetValue)}")
        }
        if (log.totalDurationSec > 0L) {
            append(" · 用时 ${TimerEngineMath.formatClock(log.totalDurationSec)}")
        }
    }

    TickCard(cornerRadius = 18.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 0.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // TickTick-style left color accent bar
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(42.dp)
                    .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                    .background(accent),
            )
            Spacer(Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = log.presetName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    log.feedback?.let { fb ->
                        Surface(
                            shape = CircleShape,
                            color = accent.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = fb.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                color = accent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (log.isManual) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = "补卡",
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = "$metricLine · $timeText",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onDeleteRequest,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "删除记录",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Composable
private fun ManualCheckInSheetContent(
    targetDate: LocalDate,
    todayYear: Int,
    workoutPresets: List<TimerPreset>,
    preselectedPreset: TimerPreset?,
    onSave: (WorkoutLog) -> Unit,
) {
    val initialPreset = preselectedPreset ?: workoutPresets.firstOrNull()
    var pickedPreset by remember { mutableStateOf(initialPreset) }
    var customName by remember { mutableStateOf(initialPreset?.name ?: "") }
    var exerciseMode by remember { mutableStateOf(initialPreset?.exerciseMode ?: ExerciseMode.TIME) }
    var completedSets by remember { mutableIntStateOf(initialPreset?.sets ?: 3) }
    var targetValue by remember {
        mutableIntStateOf(
            if (initialPreset?.exerciseMode == ExerciseMode.REPS) initialPreset.targetReps
            else initialPreset?.workSec ?: 30
        )
    }
    var feedback by remember { mutableStateOf(WorkoutFeedback.JUST_RIGHT) }

    val valueUnit = if (exerciseMode == ExerciseMode.REPS) "次" else "秒"
    val valueStep = if (exerciseMode == ExerciseMode.REPS) 1 else 5

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("手动补卡训练", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "记录日期：${AlarmScheduleCalculator.formatShortDate(targetDate, todayYear)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (workoutPresets.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                workoutPresets.forEach { preset ->
                    SoftPill(
                        label = preset.name,
                        selected = pickedPreset?.id == preset.id,
                        onClick = {
                            pickedPreset = preset
                            customName = preset.name
                            exerciseMode = preset.exerciseMode
                            completedSets = preset.sets
                            targetValue = if (preset.exerciseMode == ExerciseMode.REPS) preset.targetReps else preset.workSec
                        },
                    )
                }
            }
        } else {
            OutlinedTextField(
                value = customName,
                onValueChange = { customName = it.take(30) },
                label = { Text("动作名称（如：吊单杠、俯卧撑）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftPill(
                    label = "按时长（秒）",
                    selected = exerciseMode == ExerciseMode.TIME,
                    onClick = {
                        exerciseMode = ExerciseMode.TIME
                        targetValue = 30
                    },
                )
                SoftPill(
                    label = "按次数",
                    selected = exerciseMode == ExerciseMode.REPS,
                    onClick = {
                        exerciseMode = ExerciseMode.REPS
                        targetValue = 5
                    },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("完成组数", style = MaterialTheme.typography.bodyLarge)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RepeatingIconButton(
                    onStep = { completedSets = (completedSets - 1).coerceAtLeast(1) },
                    enabled = completedSets > 1,
                    contentDescription = "减少组数",
                    isAdd = false,
                )
                Text(
                    text = "$completedSets 组",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontFeatureSettings = "tnum"),
                )
                RepeatingIconButton(
                    onStep = { completedSets = (completedSets + 1).coerceAtMost(99) },
                    enabled = completedSets < 99,
                    contentDescription = "增加组数",
                    isAdd = true,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (exerciseMode == ExerciseMode.REPS) "每组次数" else "每组时长",
                style = MaterialTheme.typography.bodyLarge,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RepeatingIconButton(
                    onStep = { targetValue = (targetValue - valueStep).coerceAtLeast(1) },
                    enabled = targetValue > 1,
                    contentDescription = "减少目标值",
                    isAdd = false,
                )
                Text(
                    text = "$targetValue $valueUnit",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontFeatureSettings = "tnum"),
                )
                RepeatingIconButton(
                    onStep = { targetValue = (targetValue + valueStep).coerceAtMost(3600) },
                    enabled = targetValue < 3600,
                    contentDescription = "增加目标值",
                    isAdd = true,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("体感反馈", style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WorkoutFeedback.entries.forEach { tier ->
                    SoftPill(
                        label = tier.label,
                        selected = feedback == tier,
                        onClick = { feedback = tier },
                    )
                }
            }
        }

        Button(
            onClick = {
                val resolvedName = (pickedPreset?.name ?: customName.trim()).ifEmpty { "手动训练" }
                val actualReps = if (exerciseMode == ExerciseMode.REPS) completedSets * targetValue else null
                val estDuration = pickedPreset?.totalDurationSec ?: if (exerciseMode == ExerciseMode.TIME) {
                    (completedSets * targetValue).toLong()
                } else {
                    0L
                }
                onSave(
                    WorkoutLog(
                        presetId = pickedPreset?.id,
                        presetName = resolvedName,
                        date = targetDate,
                        completedAtWallMs = System.currentTimeMillis(),
                        exerciseMode = exerciseMode,
                        completedSets = completedSets,
                        targetValue = targetValue,
                        actualTotalReps = actualReps,
                        totalDurationSec = estDuration,
                        feedback = feedback,
                        isManual = true,
                    )
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(26.dp),
        ) {
            Text("保存补卡记录", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
    }
}
