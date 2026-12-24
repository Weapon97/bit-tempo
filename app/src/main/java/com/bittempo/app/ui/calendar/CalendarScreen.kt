package com.bittempo.app.ui.calendar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bittempo.app.domain.alarm.AlarmScheduleCalculator
import com.bittempo.app.domain.calendar.CalendarDayMarker
import com.bittempo.app.domain.calendar.CalendarDotKind
import com.bittempo.app.domain.calendar.CalendarTimelineItem
import com.bittempo.app.domain.calendar.UnifiedCalendarCalculator
import com.bittempo.app.domain.calendar.WorkoutFilter
import com.bittempo.app.domain.model.AlarmEventStatus
import com.bittempo.app.domain.model.AlarmEvent
import com.bittempo.app.domain.model.CalendarScene
import com.bittempo.app.domain.model.DurationSource
import com.bittempo.app.domain.model.ExerciseMode
import com.bittempo.app.domain.model.LifeTimerLog
import com.bittempo.app.domain.model.PeriodicAlarm
import com.bittempo.app.domain.model.TaskType
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.model.TimerRuntimeState
import com.bittempo.app.domain.model.WorkoutFeedback
import com.bittempo.app.domain.model.WorkoutLog
import com.bittempo.app.domain.timer.TimerEngineMath
import com.bittempo.app.domain.workout.TrendPoint
import com.bittempo.app.domain.workout.WorkoutCalendarCalculator
import com.bittempo.app.ui.components.ActiveTimerBanner
import com.bittempo.app.ui.components.InlineTimeWheelPicker
import com.bittempo.app.ui.components.RepeatingIconButton
import com.bittempo.app.ui.components.SoftPill
import com.bittempo.app.ui.components.TickCard
import com.bittempo.app.ui.theme.BrandColors
import com.bittempo.app.ui.theme.ModeColors
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

private val FeedbackEasyColor = Color(0xFF16A34A)
private val FeedbackRightColor = ModeColors.TempoElectricBlue
private val FeedbackHardColor = BrandColors.Orange

private fun feedbackColor(feedback: WorkoutFeedback?): Color = when (feedback) {
    WorkoutFeedback.EASY -> FeedbackEasyColor
    WorkoutFeedback.JUST_RIGHT -> FeedbackRightColor
    WorkoutFeedback.HARD -> FeedbackHardColor
    null -> Color(0xFF8791A6)
}

@Composable
private fun calendarLifeColor(): Color = MaterialTheme.colorScheme.primary

@Composable
private fun calendarWorkoutColor(): Color {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (isDark) Color(0xFFF39C5D) else BrandColors.Orange
}

@Composable
private fun calendarCompletedColor(): Color {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    scene: CalendarScene,
    selectedDate: LocalDate,
    preferredDayOfMonth: Int,
    selectedWorkoutFilter: WorkoutFilter,
    workoutLogs: List<WorkoutLog>,
    alarmEvents: List<AlarmEvent>,
    lifeTimerLogs: List<LifeTimerLog>,
    presets: List<TimerPreset>,
    alarms: List<PeriodicAlarm>,
    use24Hour: Boolean,
    runtimeTimerState: TimerRuntimeState,
    snackbarHostState: SnackbarHostState,
    onSelectScene: (CalendarScene) -> Unit,
    onSelectDate: (LocalDate, Int) -> Unit,
    onSelectWorkoutFilter: (WorkoutFilter) -> Unit,
    onOpenAlarmEditor: (Long) -> Unit,
    onAddManualLog: (WorkoutLog) -> Unit,
    onDeleteLog: (Long) -> Unit,
    onCreateWorkoutPreset: () -> Unit,
    onReturnToActiveTimer: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var zone by remember { mutableStateOf(ZoneId.systemDefault()) }

    // Refresh clock on resume and periodically so midnight rollover & pending reminders update automatically (PRD 6.3 / DC02)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                zone = ZoneId.systemDefault()
                nowMillis = System.currentTimeMillis()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            zone = ZoneId.systemDefault()
            nowMillis = System.currentTimeMillis()
        }
    }

    val nowInstant = remember(nowMillis) { Instant.ofEpochMilli(nowMillis) }
    val today = remember(nowInstant, zone) { nowInstant.atZone(zone).toLocalDate() }
    var lastKnownToday by remember { mutableStateOf(today) }
    LaunchedEffect(today) {
        if (today != lastKnownToday) {
            if (selectedDate == lastKnownToday) {
                onSelectDate(today, today.dayOfMonth)
            }
            lastKnownToday = today
        }
    }

    val displayedMonth = YearMonth.from(selectedDate)
    var showFilterMenu by remember { mutableStateOf(false) }
    var showTrend by remember { mutableStateOf(false) }
    var showManualSheet by remember { mutableStateOf(false) }
    var logPendingDelete by remember { mutableStateOf<WorkoutLog?>(null) }
    var detailWorkoutLog by remember { mutableStateOf<WorkoutLog?>(null) }

    val workoutPresets = remember(presets) { presets.filter { it.isWorkout } }
    val presetsById = remember(presets) { presets.associateBy { it.id } }

    val filterOptions = remember(workoutPresets, workoutLogs) {
        UnifiedCalendarCalculator.buildWorkoutFilterOptions(workoutPresets, workoutLogs)
    }
    val effectiveFilter = remember(selectedWorkoutFilter, filterOptions, presetsById) {
        UnifiedCalendarCalculator.resolveEffectiveWorkoutFilter(selectedWorkoutFilter, filterOptions, presetsById)
    }

    val filteredWorkoutLogs = remember(workoutLogs, effectiveFilter) {
        UnifiedCalendarCalculator.filterWorkoutLogs(workoutLogs, effectiveFilter)
    }
    val filteredWorkoutAlarms = remember(alarms, presetsById, effectiveFilter) {
        UnifiedCalendarCalculator.filterWorkoutAlarms(alarms, presetsById, effectiveFilter)
    }
    val streakIntervalDays = remember(filteredWorkoutAlarms) {
        filteredWorkoutAlarms.minOfOrNull { it.intervalDays } ?: 2
    }
    val workoutSummary = remember(filteredWorkoutLogs, displayedMonth, streakIntervalDays, today) {
        WorkoutCalendarCalculator.computeMonthSummary(
            allLogs = filteredWorkoutLogs,
            month = displayedMonth,
            intervalDays = streakIntervalDays,
            today = today,
        )
    }
    val selectedPreset = remember(workoutPresets, effectiveFilter) {
        effectiveFilter.presetId?.let { id -> workoutPresets.firstOrNull { it.id == id } }
    }
    val trendPoints = remember(filteredWorkoutLogs, effectiveFilter) {
        if (effectiveFilter.isSingleExercise) {
            WorkoutCalendarCalculator.computeTrendPoints(filteredWorkoutLogs, maxPoints = 12)
        } else {
            emptyList()
        }
    }

    val monthMarkers = remember(
        displayedMonth,
        scene,
        effectiveFilter,
        alarms,
        presetsById,
        workoutLogs,
        alarmEvents,
        lifeTimerLogs,
        nowInstant,
        zone,
    ) {
        UnifiedCalendarCalculator.computeMonthMarkers(
            month = displayedMonth,
            scene = scene,
            workoutFilter = effectiveFilter,
            alarms = alarms,
            presetsById = presetsById,
            workoutLogs = workoutLogs,
            alarmEvents = alarmEvents,
            lifeTimerLogs = lifeTimerLogs,
            now = nowInstant,
            zone = zone,
        )
    }

    val dayTimeline = remember(
        selectedDate,
        scene,
        effectiveFilter,
        alarms,
        presetsById,
        workoutLogs,
        alarmEvents,
        lifeTimerLogs,
        nowInstant,
        zone,
    ) {
        UnifiedCalendarCalculator.computeDayTimeline(
            date = selectedDate,
            scene = scene,
            workoutFilter = effectiveFilter,
            alarms = alarms,
            presetsById = presetsById,
            workoutLogs = workoutLogs,
            alarmEvents = alarmEvents,
            lifeTimerLogs = lifeTimerLogs,
            now = nowInstant,
            zone = zone,
        )
    }

    // PRD 6.5: manual CTA copy depends on whether ANY workout exists on selectedDate (unfiltered)
    val hasAnyWorkoutOnSelectedDate = remember(workoutLogs, selectedDate) {
        workoutLogs.any { it.date == selectedDate }
    }
    val manualButtonLabel = remember(scene, selectedDate, today, hasAnyWorkoutOnSelectedDate) {
        UnifiedCalendarCalculator.manualEntryButtonLabel(
            scene = scene,
            selectedDate = selectedDate,
            today = today,
            hasAnyWorkoutOnDate = hasAnyWorkoutOnSelectedDate,
        )
    }

    val showJumpToday = displayedMonth != YearMonth.from(today) || selectedDate != today
    val lifeColor = calendarLifeColor()
    val workoutColor = calendarWorkoutColor()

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
                top = 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Top bar: Title + "今天" shortcut
            item(key = "calendar-header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "日历",
                        fontSize = 23.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    if (showJumpToday) {
                        Surface(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onSelectDate(today, today.dayOfMonth) },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = "今天",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }

            // Scene segmented switcher: 全部 / 生活 / 运动
            item(key = "scene-switcher") {
                CalendarSceneSegmentedBar(
                    selected = scene,
                    onSelect = onSelectScene,
                )
            }

            if (runtimeTimerState.hasTimerEntry) {
                item(key = "active-timer-banner") {
                    ActiveTimerBanner(runtimeTimerState, onReturnToActiveTimer)
                }
            }

            // Monthly calendar card with swipe & arrows
            item(key = "monthly-calendar") {
                MonthlyCalendarCard(
                    month = displayedMonth,
                    scene = scene,
                    today = today,
                    selectedDate = selectedDate,
                    markersByDate = monthMarkers,
                    lifeColor = lifeColor,
                    workoutColor = workoutColor,
                    onPrevMonth = {
                        val next = UnifiedCalendarCalculator.shiftMonthKeepingDay(
                            currentDate = selectedDate,
                            preferredDayOfMonth = preferredDayOfMonth,
                            monthDelta = -1L,
                        )
                        onSelectDate(next, preferredDayOfMonth)
                    },
                    onNextMonth = {
                        val next = UnifiedCalendarCalculator.shiftMonthKeepingDay(
                            currentDate = selectedDate,
                            preferredDayOfMonth = preferredDayOfMonth,
                            monthDelta = 1L,
                        )
                        onSelectDate(next, preferredDayOfMonth)
                    },
                    onSelectDate = { date ->
                        onSelectDate(date, date.dayOfMonth)
                    },
                )
            }

            // Workout-only action dropdown + monthly summary + trend trigger (PRD 6.2 & 6.7)
            if (scene == CalendarScene.WORKOUT) {
                item(key = "workout-controls-stats") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (filterOptions.size > 1 || effectiveFilter.isSingleExercise) {
                                Box {
                                    Surface(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable { showFilterMenu = true },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = effectiveFilter.label,
                                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowDown,
                                                contentDescription = "筛选动作",
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = showFilterMenu,
                                        onDismissRequest = { showFilterMenu = false },
                                    ) {
                                        filterOptions.forEach { option ->
                                            val isCurrent = option.presetId == effectiveFilter.presetId &&
                                                option.presetName == effectiveFilter.presetName
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = option.label,
                                                        color = if (isCurrent) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurface
                                                        },
                                                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                                    )
                                                },
                                                onClick = {
                                                    onSelectWorkoutFilter(option)
                                                    showFilterMenu = false
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            if (trendPoints.size >= 2) {
                                TextButton(onClick = { showTrend = true }) {
                                    Text("看趋势")
                                }
                            }
                        }
                        Text(
                            text = "${displayedMonth.monthValue}月 ${workoutSummary.monthActiveDays} 天 / ${workoutSummary.monthSessionCount} 次  ·  连签 ${workoutSummary.cycleStreak} 次  ·  累计 ${workoutSummary.totalSessionCount} 次",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 12.sp,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(top = 6.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                }
            } else {
                item(key = "calendar-divider") {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            // Selected day header + daily workout summary (workout scene only)
            item(key = "selected-day-header") {
                val weekday = selectedDate.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.SIMPLIFIED_CHINESE)
                val dateLabel = AlarmScheduleCalculator.formatShortDate(selectedDate, today.year)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "$dateLabel · ${if (selectedDate == today) "今天" else weekday}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        if (manualButtonLabel != null) {
                            TextButton(onClick = { showManualSheet = true }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(2.dp))
                                Text(manualButtonLabel)
                            }
                        }
                    }
                    if (scene == CalendarScene.WORKOUT && dayTimeline.workoutSummary != null) {
                        Text(
                            text = dayTimeline.workoutSummary.formatText(),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.sp,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }
                }
            }

            // Day timeline body
            if (scene == CalendarScene.WORKOUT) {
                if (dayTimeline.isEmptyForWorkout) {
                    item(key = "workout-empty") {
                        val emptyText = when {
                            selectedDate.isAfter(today) -> "当天暂无安排"
                            effectiveFilter.isSingleExercise && hasAnyWorkoutOnSelectedDate ->
                                "当天暂无「${effectiveFilter.label}」记录"
                            else -> "当天暂无训练记录"
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = emptyText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (workoutPresets.isEmpty() && !selectedDate.isAfter(today)) {
                                TextButton(onClick = onCreateWorkoutPreset) {
                                    Text("新建训练计时")
                                }
                            }
                        }
                    }
                } else {
                    items(dayTimeline.workoutLogs, key = { it.itemKey }) { item ->
                        WorkoutLogCard(
                            log = item.log,
                            use24Hour = use24Hour,
                            zone = zone,
                            onClick = { detailWorkoutLog = item.log },
                            onDeleteRequest = { logPendingDelete = item.log },
                        )
                    }

                    if (dayTimeline.plannedReminders.isNotEmpty()) {
                        item(key = "workout-planned-section") {
                            TimelineSubSectionTitle("待提醒计划")
                        }
                        items(dayTimeline.plannedReminders, key = { it.itemKey }) { plan ->
                            UnifiedTimelineRow(
                                item = plan,
                                use24Hour = use24Hour,
                                zone = zone,
                                nowMillis = nowMillis,
                                lifeColor = lifeColor,
                                workoutColor = workoutColor,
                                onOpenAlarm = onOpenAlarmEditor,
                                onOpenWorkoutDetail = { detailWorkoutLog = it },
                            )
                        }
                    }

                    if (dayTimeline.alarmHistory.isNotEmpty()) {
                        item(key = "workout-alarm-history-section") {
                            TimelineSubSectionTitle("提醒记录")
                        }
                        items(dayTimeline.alarmHistory, key = { it.itemKey }) { hist ->
                            UnifiedTimelineRow(
                                item = hist,
                                use24Hour = use24Hour,
                                zone = zone,
                                nowMillis = nowMillis,
                                lifeColor = lifeColor,
                                workoutColor = workoutColor,
                                onOpenAlarm = onOpenAlarmEditor,
                                onOpenWorkoutDetail = { detailWorkoutLog = it },
                            )
                        }
                    }
                }
            } else {
                if (dayTimeline.chronologicalItems.isEmpty()) {
                    item(key = "unified-empty") {
                        val emptyText = when {
                            selectedDate.isBefore(today) -> "当天暂无记录"
                            selectedDate.isAfter(today) -> "当天暂无安排"
                            else -> "今天暂无记录或安排"
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 26.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = emptyText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    items(dayTimeline.chronologicalItems, key = { it.itemKey }) { item ->
                        UnifiedTimelineRow(
                            item = item,
                            use24Hour = use24Hour,
                            zone = zone,
                            nowMillis = nowMillis,
                            lifeColor = lifeColor,
                            workoutColor = workoutColor,
                            onOpenAlarm = onOpenAlarmEditor,
                            onOpenWorkoutDetail = { detailWorkoutLog = it },
                        )
                    }
                }
            }
        }
    }

    // Trend modal (Workout scene only)
    if (showTrend && scene == CalendarScene.WORKOUT && trendPoints.size >= 2) {
        ModalBottomSheet(
            onDismissRequest = { showTrend = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            val isReps = (selectedPreset?.exerciseMode ?: filteredWorkoutLogs.firstOrNull()?.exerciseMode) == ExerciseMode.REPS
            ProgressionTrendCard(
                title = "${effectiveFilter.label} · 目标变化",
                points = trendPoints,
                unit = if (isReps) "次" else "秒",
            )
            Spacer(Modifier.navigationBarsPadding().height(12.dp))
        }
    }

    // Manual workout entry modal (Workout scene, today or past only)
    if (showManualSheet && scene == CalendarScene.WORKOUT && !selectedDate.isAfter(today)) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showManualSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        ) {
            ManualWorkoutSheetContent(
                targetDate = selectedDate,
                todayYear = today.year,
                use24Hour = use24Hour,
                zone = zone,
                workoutPresets = workoutPresets,
                preselectedPreset = selectedPreset,
                onSave = { log ->
                    onAddManualLog(log)
                    showManualSheet = false
                },
            )
        }
    }

    // Workout detail sheet (accessible from both ALL and WORKOUT views)
    detailWorkoutLog?.let { log ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { detailWorkoutLog = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        ) {
            WorkoutDetailSheetContent(
                log = log,
                todayYear = today.year,
                use24Hour = use24Hour,
                zone = zone,
                allowDelete = scene == CalendarScene.WORKOUT,
                onDelete = {
                    detailWorkoutLog = null
                    logPendingDelete = log
                },
                onClose = { detailWorkoutLog = null },
            )
        }
    }

    // Delete confirmation dialog
    logPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { logPendingDelete = null },
            title = { Text("删除训练记录") },
            text = {
                Text("确定删除「${target.presetName}」在 ${AlarmScheduleCalculator.formatShortDate(target.date, today.year)} 的训练记录吗？")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteLog(target.id)
                        logPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { logPendingDelete = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun CalendarSceneSegmentedBar(
    selected: CalendarScene,
    onSelect: (CalendarScene) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            CalendarScene.entries.forEach { item ->
                val isSelected = item == selected
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .selectable(
                            selected = isSelected,
                            role = Role.Tab,
                            onClick = { onSelect(item) },
                        ),
                    shape = RoundedCornerShape(9.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    shadowElevation = if (isSelected) 1.dp else 0.dp,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineSubSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 2.dp, top = 6.dp, bottom = 2.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlyCalendarCard(
    month: YearMonth,
    scene: CalendarScene,
    today: LocalDate,
    selectedDate: LocalDate,
    markersByDate: Map<LocalDate, CalendarDayMarker>,
    lifeColor: Color,
    workoutColor: Color,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
) {
    val currentOnPrev by rememberUpdatedState(onPrevMonth)
    val currentOnNext by rememberUpdatedState(onNextMonth)
    val density = LocalDensity.current
    val swipeThresholdPx = remember(density) { with(density) { 48.dp.toPx() } }
    var dragAccumPx by remember { mutableFloatStateOf(0f) }

    TickCard(
        cornerRadius = 0.dp,
        contentPadding = PaddingValues(0.dp),
    ) {
        // Month switcher header: ‹ 2026 年 12 月 ›
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onPrevMonth,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "上个月")
            }
            Text(
                text = "${month.year} 年 ${month.monthValue} 月",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
            IconButton(
                onClick = onNextMonth,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.Default.ChevronRight, contentDescription = "下个月")
            }
        }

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

        // Horizontally swipeable month grid
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta -> dragAccumPx += delta },
                    onDragStarted = { dragAccumPx = 0f },
                    onDragStopped = {
                        when {
                            dragAccumPx < -swipeThresholdPx -> currentOnNext()
                            dragAccumPx > swipeThresholdPx -> currentOnPrev()
                        }
                        dragAccumPx = 0f
                    },
                ),
        ) {
            AnimatedContent(
                targetState = month,
                transitionSpec = {
                    val forward = targetState.isAfter(initialState)
                    val enter = slideInHorizontally { width -> if (forward) width / 4 else -width / 4 } + fadeIn()
                    val exit = slideOutHorizontally { width -> if (forward) -width / 4 else width / 4 } + fadeOut()
                    enter togetherWith exit
                },
                label = "calendarMonthGrid",
            ) { visibleMonth ->
                val firstOfMonth = visibleMonth.atDay(1)
                val leadingBlanks = firstOfMonth.dayOfWeek.value - 1 // Monday = 1 -> 0 blanks
                val daysInMonth = visibleMonth.lengthOfMonth()
                val totalCells = leadingBlanks + daysInMonth
                val rows = (totalCells + 6) / 7

                Column(modifier = Modifier.fillMaxWidth()) {
                    for (rowIdx in 0 until rows) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            for (colIdx in 0 until 7) {
                                val cellIdx = rowIdx * 7 + colIdx
                                val dayNum = cellIdx - leadingBlanks + 1
                                if (dayNum in 1..daysInMonth) {
                                    val date = visibleMonth.atDay(dayNum)
                                    val marker = markersByDate[date]
                                    CalendarDayCell(
                                        date = date,
                                        isSelected = date == selectedDate,
                                        isToday = date == today,
                                        marker = marker,
                                        lifeColor = lifeColor,
                                        workoutColor = workoutColor,
                                        onClick = { onSelectDate(date) },
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f).height(48.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(8.dp))

        // Dynamic legend per active scene (PRD 6.3)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when (scene) {
                CalendarScene.ALL -> {
                    LegendDotItem("生活", lifeColor, filled = true)
                    LegendDotItem("运动", workoutColor, filled = true)
                    LegendDotItem("实心：记录", MaterialTheme.colorScheme.onSurfaceVariant, filled = true)
                    LegendDotItem("空心：计划", MaterialTheme.colorScheme.onSurfaceVariant, filled = false)
                }
                CalendarScene.LIFE -> {
                    LegendDotItem("生活记录", lifeColor, filled = true)
                    LegendDotItem("待提醒计划", lifeColor, filled = false)
                }
                CalendarScene.WORKOUT -> {
                    LegendDotItem("训练记录（最多 3 点）", workoutColor, filled = true)
                    LegendDotItem("待提醒计划", workoutColor, filled = false)
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    isSelected: Boolean,
    isToday: Boolean,
    marker: CalendarDayMarker?,
    lifeColor: Color,
    workoutColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = remember(date, isSelected, isToday, marker) {
        buildString {
            append("${date.monthValue} 月 ${date.dayOfMonth} 日")
            if (isToday) append("，今天")
            if (isSelected) append("，已选中")
            if (marker == null) {
                append("，无记录或计划")
            } else {
                if (marker.lifeRecordCount > 0) append("，生活 ${marker.lifeRecordCount} 条记录")
                if (marker.workoutRecordCount > 0) append("，运动 ${marker.workoutRecordCount} 次训练")
                if (marker.pendingPlanCount > 0) append("，待提醒 ${marker.pendingPlanCount} 项")
            }
        }
    }
    val dots = marker?.dots.orEmpty()

    Column(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .semantics(mergeDescendants = true) { contentDescription = description }
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val numberBadgeModifier = Modifier
            .size(30.dp)
            .then(
                when {
                    isSelected -> Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                    isToday -> Modifier
                        .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    else -> Modifier
                }
            )

        Box(modifier = numberBadgeModifier, contentAlignment = Alignment.Center) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = when {
                        isSelected || isToday || dots.isNotEmpty() -> FontWeight.Bold
                        else -> FontWeight.Normal
                    },
                    fontFeatureSettings = "tnum",
                ),
                color = when {
                    isSelected -> MaterialTheme.colorScheme.onPrimary
                    isToday -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
        }

        Spacer(Modifier.height(3.dp))
        // Dots sit underneath the circle so color & solid/hollow state stay distinguishable even when selected (PRD 6.3)
        Row(
            modifier = Modifier.height(7.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            dots.forEach { kind ->
                val color = when (kind) {
                    CalendarDotKind.LIFE_RECORD, CalendarDotKind.LIFE_PLAN -> lifeColor
                    CalendarDotKind.WORKOUT_RECORD, CalendarDotKind.WORKOUT_PLAN -> workoutColor
                }
                val filled = kind == CalendarDotKind.LIFE_RECORD || kind == CalendarDotKind.WORKOUT_RECORD
                CalendarMarkerDot(color = color, filled = filled)
            }
        }
    }
}

@Composable
private fun CalendarMarkerDot(
    color: Color,
    filled: Boolean,
) {
    if (filled) {
        Box(
            modifier = Modifier
                .size(5.5.dp)
                .clip(CircleShape)
                .background(color),
        )
    } else {
        Box(
            modifier = Modifier
                .size(5.5.dp)
                .border(1.3.dp, color, CircleShape),
        )
    }
}

@Composable
private fun LegendDotItem(
    label: String,
    color: Color,
    filled: Boolean,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (filled) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .border(1.4.dp, color, CircleShape),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun UnifiedTimelineRow(
    item: CalendarTimelineItem,
    use24Hour: Boolean,
    zone: ZoneId,
    nowMillis: Long,
    lifeColor: Color,
    workoutColor: Color,
    onOpenAlarm: (Long) -> Unit,
    onOpenWorkoutDetail: (WorkoutLog) -> Unit,
) {
    val categoryColor = if (item.taskType == TaskType.WORKOUT) workoutColor else lifeColor
    val completedColor = calendarCompletedColor()

    val timeLabel = remember(item, use24Hour, zone) {
        val ms = item.sortTimeMs
        if (ms == null) {
            "未记时"
        } else {
            val lt = Instant.ofEpochMilli(ms).atZone(zone).toLocalTime()
            AlarmScheduleCalculator.formatTime(lt, use24Hour)
        }
    }

    val title: String
    val subtitle: String
    val statusLabel: String
    val statusBg: Color
    val statusFg: Color
    var secondaryTag: String? = null
    var onClickAction: (() -> Unit)? = null

    when (item) {
        is CalendarTimelineItem.PlannedReminder -> {
            title = item.alarm.name
            subtitle = buildList {
                if (item.isSnooze) add("稍后提醒")
                add(compactInterval(item.alarm.intervalDays))
                item.linkedPreset?.let { add(it.name) }
            }.joinToString(" · ")
            statusLabel = "待提醒"
            statusBg = categoryColor.copy(alpha = 0.12f)
            statusFg = categoryColor
            onClickAction = { onOpenAlarm(item.alarm.id) }
        }
        is CalendarTimelineItem.AlarmHistory -> {
            val ev = item.event
            title = ev.alarmName
            subtitle = buildList {
                if (ev.isSnooze) add("稍后提醒")
                add(compactInterval(ev.intervalDays))
            }.joinToString(" · ")
            statusLabel = ev.status.label
            if (ev.status == AlarmEventStatus.TRIGGERED) {
                statusBg = categoryColor.copy(alpha = 0.12f)
                statusFg = categoryColor
            } else {
                statusBg = MaterialTheme.colorScheme.surfaceVariant
                statusFg = MaterialTheme.colorScheme.onSurfaceVariant
                if (item.alarmExists && ev.alarmId != null && ev.scheduledAtWallMs > nowMillis) {
                    onClickAction = { onOpenAlarm(ev.alarmId) }
                }
            }
        }
        is CalendarTimelineItem.LifeTimerRecord -> {
            val log = item.log
            title = log.presetName
            subtitle = if (log.completedSets > 1) {
                "${log.completedSets} 组 · ${UnifiedCalendarCalculator.formatCalendarDuration(log.totalDurationSec)}"
            } else {
                UnifiedCalendarCalculator.formatCalendarDuration(log.totalDurationSec)
            }
            statusLabel = "已完成"
            statusBg = completedColor.copy(alpha = 0.13f)
            statusFg = completedColor
        }
        is CalendarTimelineItem.WorkoutRecord -> {
            val log = item.log
            title = log.presetName
            subtitle = formatWorkoutCompactDetails(log)
            statusLabel = "已完成"
            statusBg = completedColor.copy(alpha = 0.13f)
            statusFg = completedColor
            if (log.isManual) secondaryTag = "手动"
            onClickAction = { onOpenWorkoutDetail(log) }
        }
    }

    val clickableModifier = if (onClickAction != null) {
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClickAction!!)
    } else {
        Modifier
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(clickableModifier),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Left time + category accent dot
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(3.5.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(categoryColor),
                )
                Text(
                    text = timeLabel,
                    modifier = Modifier.width(if (use24Hour) 50.dp else 68.dp),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = if (item.sortTimeMs == null) 12.sp else if (use24Hour) 15.sp else 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (item.sortTimeMs == null) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }

            // Middle title + subtitle
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 12.5.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Right status pills + optional chevron
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (secondaryTag != null) {
                    StatusBadge(
                        text = secondaryTag!!,
                        bg = MaterialTheme.colorScheme.surfaceVariant,
                        fg = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusBadge(text = statusLabel, bg = statusBg, fg = statusFg)
                if (onClickAction != null) {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(
    text: String,
    bg: Color,
    fg: Color,
) {
    Surface(
        shape = CircleShape,
        color = bg,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            maxLines = 1,
        )
    }
}

private fun compactInterval(intervalDays: Int): String = when (intervalDays) {
    1 -> "每天"
    else -> "每 $intervalDays 天"
}

private fun formatWorkoutCompactDetails(log: WorkoutLog): String = buildString {
    if (log.exerciseMode == ExerciseMode.REPS) {
        append("${log.completedSets} 组 × ${log.targetValue} 次")
        log.actualTotalReps?.let { append("（实完 ${it} 次）") }
    } else {
        append("${log.completedSets} 组 × ${TimerEngineMath.formatCompactDuration(log.targetValue)}")
    }
    when (log.durationSource) {
        DurationSource.MEASURED -> if (log.totalDurationSec > 0L) {
            append(" · ${TimerEngineMath.formatClock(log.totalDurationSec)}")
        }
        DurationSource.ESTIMATED -> if (log.totalDurationSec > 0L) {
            append(" · 约 ${TimerEngineMath.formatClock(log.totalDurationSec)}")
        }
        DurationSource.UNKNOWN -> append(" · 用时未记录")
    }
}

@Composable
private fun WorkoutLogCard(
    log: WorkoutLog,
    use24Hour: Boolean,
    zone: ZoneId,
    onClick: () -> Unit,
    onDeleteRequest: () -> Unit,
) {
    val accent = feedbackColor(log.feedback)
    val timeText = remember(log.completedAtWallMs, log.hasRecordedTime, use24Hour, zone) {
        if (!log.hasRecordedTime) {
            "时间未记录"
        } else {
            val lt = Instant.ofEpochMilli(log.completedAtWallMs).atZone(zone).toLocalTime()
            AlarmScheduleCalculator.formatTime(lt, use24Hour)
        }
    }
    val metricLine = buildString {
        if (log.exerciseMode == ExerciseMode.REPS) {
            append("${log.completedSets}组 × ${log.targetValue}次")
            log.actualTotalReps?.let { append("（实完 ${it}次）") }
        } else {
            append("${log.completedSets}组 × ${TimerEngineMath.formatCompactDuration(log.targetValue)}")
        }
        when (log.durationSource) {
            DurationSource.MEASURED -> if (log.totalDurationSec > 0L) {
                append(" · 用时 ${TimerEngineMath.formatClock(log.totalDurationSec)}")
            }
            DurationSource.ESTIMATED -> if (log.totalDurationSec > 0L) {
                append(" · 约 ${TimerEngineMath.formatClock(log.totalDurationSec)}")
            }
            DurationSource.UNKNOWN -> append(" · 用时未记录")
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 0.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(42.dp)
                    .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                    .background(accent),
            )
            Spacer(Modifier.width(12.dp))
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
                        StatusBadge(
                            text = fb.label,
                            bg = accent.copy(alpha = 0.14f),
                            fg = accent,
                        )
                    }
                    if (log.isManual) {
                        StatusBadge(
                            text = "手动",
                            bg = MaterialTheme.colorScheme.surfaceVariant,
                            fg = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    text = "$metricLine · $timeText",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onDeleteRequest,
                modifier = Modifier.size(48.dp),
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
private fun WorkoutDetailSheetContent(
    log: WorkoutLog,
    todayYear: Int,
    use24Hour: Boolean,
    zone: ZoneId,
    allowDelete: Boolean,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    val accent = feedbackColor(log.feedback)
    val timeText = if (!log.hasRecordedTime) {
        "时间未记录"
    } else {
        val lt = Instant.ofEpochMilli(log.completedAtWallMs).atZone(zone).toLocalTime()
        AlarmScheduleCalculator.formatTime(lt, use24Hour)
    }
    val durationText = when (log.durationSource) {
        DurationSource.MEASURED -> if (log.totalDurationSec > 0L) {
            UnifiedCalendarCalculator.formatCalendarDuration(log.totalDurationSec)
        } else {
            "未记录"
        }
        DurationSource.ESTIMATED -> if (log.totalDurationSec > 0L) {
            "约 ${UnifiedCalendarCalculator.formatCalendarDuration(log.totalDurationSec)}（估算）"
        } else {
            "未记录"
        }
        DurationSource.UNKNOWN -> "未记录"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = log.presetName,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f, fill = false),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (log.isManual) {
                StatusBadge(
                    text = "手动",
                    bg = MaterialTheme.colorScheme.surfaceVariant,
                    fg = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            log.feedback?.let { fb ->
                StatusBadge(
                    text = fb.label,
                    bg = accent.copy(alpha = 0.14f),
                    fg = accent,
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        DetailInfoRow("训练日期", AlarmScheduleCalculator.formatShortDate(log.date, todayYear))
        DetailInfoRow("完成时间", timeText)
        DetailInfoRow("训练方式", if (log.exerciseMode == ExerciseMode.REPS) "按次训练" else "计时训练")
        DetailInfoRow("完成组数", "${log.completedSets} 组")
        DetailInfoRow(
            label = if (log.exerciseMode == ExerciseMode.REPS) "每组目标" else "每组时长",
            value = if (log.exerciseMode == ExerciseMode.REPS) {
                "${log.targetValue} 次"
            } else {
                TimerEngineMath.formatCompactDuration(log.targetValue)
            },
        )
        log.actualTotalReps?.let { reps ->
            DetailInfoRow("实际总次数", "$reps 次")
        }
        DetailInfoRow("训练用时", durationText)
        DetailInfoRow(
            label = "体感反馈",
            value = log.feedback?.let { "${it.label} · ${it.subtitle}" } ?: "未评价",
            valueColor = if (log.feedback != null) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (allowDelete) {
                OutlinedButton(
                    onClick = onDelete,
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("删除记录")
                }
            }
            Button(
                onClick = onClose,
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text("关闭")
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun DetailInfoRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            color = valueColor,
            textAlign = TextAlign.End,
            modifier = Modifier.padding(start = 16.dp),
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
        val lineColor = MaterialTheme.colorScheme.primary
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

            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            drawLine(gridColor, Offset(padX, padY), Offset(size.width - padX, padY), strokeWidth = 1f, pathEffect = dash)
            drawLine(gridColor, Offset(padX, size.height - padY), Offset(size.width - padX, size.height - padY), strokeWidth = 1f, pathEffect = dash)

            val coords = points.mapIndexed { idx, pt ->
                val x = padX + if (points.size == 1) chartW / 2f else (idx.toFloat() / (points.size - 1)) * chartW
                val normY = if (maxVal == minVal) 0.5f else (pt.value - minVal).toFloat() / span.toFloat()
                val y = padY + (1f - normY) * chartH
                Offset(x, y)
            }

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

            val strokePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) lineTo(coords[i].x, coords[i].y)
            }
            drawPath(
                path = strokePath,
                color = lineColor,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )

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
private fun ManualWorkoutSheetContent(
    targetDate: LocalDate,
    todayYear: Int,
    use24Hour: Boolean,
    zone: ZoneId,
    workoutPresets: List<TimerPreset>,
    preselectedPreset: TimerPreset?,
    onSave: (WorkoutLog) -> Unit,
) {
    val initialPreset = preselectedPreset ?: workoutPresets.firstOrNull()
    var pickedPreset by remember { mutableStateOf(initialPreset) }
    var useCustomAction by remember { mutableStateOf(initialPreset == null) }
    var customName by remember { mutableStateOf(initialPreset?.name ?: "") }
    var exerciseMode by remember { mutableStateOf(initialPreset?.exerciseMode ?: ExerciseMode.TIME) }
    var completedSets by remember { mutableIntStateOf(initialPreset?.sets ?: 3) }
    var targetValue by remember {
        mutableIntStateOf(
            if (initialPreset?.exerciseMode == ExerciseMode.REPS) initialPreset.targetReps
            else initialPreset?.workSec ?: 30
        )
    }
    var feedback by remember { mutableStateOf<WorkoutFeedback?>(WorkoutFeedback.JUST_RIGHT) }

    // Completion time defaults to current local HH:mm, editable via wheel, forbids future times (PRD 6.6 / DC07)
    var selectedTime by remember {
        mutableStateOf(LocalTime.now(zone).truncatedTo(ChronoUnit.MINUTES))
    }
    var showTimePicker by remember { mutableStateOf(false) }
    var liveNowZdt by remember { mutableStateOf(ZonedDateTime.now(zone)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000L)
            liveNowZdt = ZonedDateTime.now(zone)
        }
    }

    val isTimeValid = UnifiedCalendarCalculator.isManualWorkoutTimeAllowed(
        targetDate = targetDate,
        selectedTime = selectedTime,
        now = liveNowZdt,
    )

    val valueUnit = if (exerciseMode == ExerciseMode.REPS) "次" else "秒"
    val valueStep = if (exerciseMode == ExerciseMode.REPS) 1 else 5
    val (estDurationSec, estDurationSource) = remember(pickedPreset, useCustomAction, exerciseMode, completedSets, targetValue) {
        UnifiedCalendarCalculator.estimateManualWorkoutDuration(
            pickedPreset = if (useCustomAction) null else pickedPreset,
            exerciseMode = exerciseMode,
            completedSets = completedSets,
            targetValue = targetValue,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("记录训练", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "训练日期：${AlarmScheduleCalculator.formatShortDate(targetDate, todayYear)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Completion time selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showTimePicker = !showTimePicker },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text("完成时间", style = MaterialTheme.typography.bodyLarge)
                    }
                    Text(
                        text = AlarmScheduleCalculator.formatTime(selectedTime, use24Hour),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (isTimeValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
            }
            AnimatedVisibility(visible = showTimePicker) {
                InlineTimeWheelPicker(
                    time = selectedTime,
                    onTimeChange = {
                        selectedTime = it
                        liveNowZdt = ZonedDateTime.now(zone)
                    },
                )
            }
            if (!isTimeValid) {
                Text(
                    text = "不能选择未来的训练时间，请调整为当前或更早时刻",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        // Action selector (presets + custom option)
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
                        selected = !useCustomAction && pickedPreset?.id == preset.id,
                        onClick = {
                            useCustomAction = false
                            pickedPreset = preset
                            customName = preset.name
                            exerciseMode = preset.exerciseMode
                            completedSets = preset.sets
                            targetValue = if (preset.exerciseMode == ExerciseMode.REPS) preset.targetReps else preset.workSec
                        },
                    )
                }
                SoftPill(
                    label = "自定义动作",
                    selected = useCustomAction,
                    onClick = {
                        useCustomAction = true
                        pickedPreset = null
                        if (workoutPresets.any { it.name == customName }) {
                            customName = ""
                        }
                    },
                )
            }
        }

        if (useCustomAction || workoutPresets.isEmpty()) {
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
            Text("体感反馈（可选）", style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WorkoutFeedback.entries.forEach { tier ->
                    SoftPill(
                        label = tier.label,
                        selected = feedback == tier,
                        onClick = { feedback = if (feedback == tier) null else tier },
                    )
                }
            }
        }

        // Honest duration caption: never pretend estimated/unknown is measured (PRD 6.6 / DC09)
        Text(
            text = when (estDurationSource) {
                DurationSource.ESTIMATED -> "预计用时：约 ${UnifiedCalendarCalculator.formatCalendarDuration(estDurationSec)}（估算，不作为实测）"
                else -> "训练用时：未记录（手动按次不估算时长）"
            },
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Button(
            onClick = {
                val freshNow = ZonedDateTime.now(zone)
                liveNowZdt = freshNow
                if (!UnifiedCalendarCalculator.isManualWorkoutTimeAllowed(targetDate, selectedTime, freshNow)) {
                    return@Button
                }
                val activePreset = if (useCustomAction) null else pickedPreset
                val resolvedName = (activePreset?.name ?: customName.trim()).ifEmpty { "手动训练" }
                val actualReps = if (exerciseMode == ExerciseMode.REPS) completedSets * targetValue else null
                val recordedWallMs = ZonedDateTime.of(targetDate, selectedTime, zone)
                    .toInstant()
                    .toEpochMilli()
                onSave(
                    WorkoutLog(
                        presetId = activePreset?.id,
                        presetName = resolvedName,
                        date = targetDate,
                        completedAtWallMs = recordedWallMs,
                        exerciseMode = exerciseMode,
                        completedSets = completedSets,
                        targetValue = targetValue,
                        actualTotalReps = actualReps,
                        totalDurationSec = estDurationSec,
                        feedback = feedback,
                        isManual = true,
                        durationSource = estDurationSource,
                        hasRecordedTime = true,
                    )
                )
            },
            enabled = isTimeValid,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text("保存记录", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
    }
}
