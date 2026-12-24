package com.bittempo.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.bittempo.app.data.prefs.AppSettings
import com.bittempo.app.data.repository.SaveAlarmResult
import com.bittempo.app.domain.alarm.AlarmScheduleCalculator
import com.bittempo.app.domain.calendar.WorkoutFilter
import com.bittempo.app.domain.model.BottomTab
import com.bittempo.app.domain.model.CalendarScene
import com.bittempo.app.domain.model.TaskType
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.system.AlarmRingingService
import com.bittempo.app.system.PermissionStatusChecker
import com.bittempo.app.ui.alarms.AlarmDraft
import com.bittempo.app.ui.alarms.AlarmEditorScreen
import com.bittempo.app.ui.alarms.AlarmListScreen
import com.bittempo.app.ui.alarms.AlarmRingingActivity
import com.bittempo.app.ui.calendar.CalendarScreen
import com.bittempo.app.ui.components.SlimBottomBar
import com.bittempo.app.ui.components.TimerConflictDialog
import com.bittempo.app.ui.settings.AlarmPermissionsSheet
import com.bittempo.app.ui.settings.SettingsScreen
import com.bittempo.app.ui.theme.BitTempoTheme
import com.bittempo.app.ui.timers.TimerEditorScreen
import com.bittempo.app.ui.timers.TimerExecutionScreen
import com.bittempo.app.ui.timers.TimerListScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

private enum class PermissionEntry { MANUAL, FIRST_ALARM }

private sealed interface Screen {
    data object MainTabs : Screen
    data object AlarmEditor : Screen
    data class TimerEditor(
        val presetId: Long?,
        val fromPicker: Boolean,
        val initialTaskType: TaskType = TaskType.LIFE,
    ) : Screen
    data object TimerExecution : Screen
}

class MainActivity : ComponentActivity() {

    private var openTimerExecutionNonce = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (intent?.action == ACTION_OPEN_TIMER_EXECUTION) {
            openTimerExecutionNonce.intValue += 1
        }

        val app = application as BitTempoApp

        setContent {
            BitTempoRoot(
                app = app,
                openTimerNonce = openTimerExecutionNonce.intValue,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ACTION_OPEN_TIMER_EXECUTION) {
            openTimerExecutionNonce.intValue += 1
        }
    }

    companion object {
        const val ACTION_OPEN_TIMER_EXECUTION = "com.bittempo.app.action.OPEN_TIMER_EXECUTION"
    }
}

@Composable
private fun BitTempoRoot(
    app: BitTempoApp,
    openTimerNonce: Int,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val settings by app.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val alarms by app.repository.alarmsFlow.collectAsState(initial = emptyList())
    val presets by app.repository.presetsFlow.collectAsState(initial = emptyList())
    val workoutLogs by app.repository.workoutLogsFlow.collectAsState(initial = emptyList())
    val alarmEvents by app.repository.alarmEventsFlow.collectAsState(initial = emptyList())
    val lifeTimerLogs by app.repository.lifeTimerLogsFlow.collectAsState(initial = emptyList())
    val runtimeTimerState by app.timerController.state.collectAsState()

    val presetsById = remember(presets) { presets.associateBy { it.id } }

    var selectedTab by remember { mutableStateOf(BottomTab.ALARMS) }
    var selectedCalendarScene by remember { mutableStateOf(CalendarScene.ALL) }
    var calendarSelectedDateIso by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var calendarPreferredDay by rememberSaveable { mutableIntStateOf(LocalDate.now().dayOfMonth) }
    var calendarFilterPresetId by rememberSaveable { mutableStateOf<Long?>(null) }
    var calendarFilterPresetName by rememberSaveable { mutableStateOf<String?>(null) }
    var calendarFilterLabel by rememberSaveable { mutableStateOf("全部训练") }
    var initializedTab by remember { mutableStateOf(false) }
    var backStack by remember { mutableStateOf<List<Screen>>(listOf(Screen.MainTabs)) }
    var alarmDraft by remember { mutableStateOf(AlarmDraft()) }
    var pendingConflictPreset by remember { mutableStateOf<TimerPreset?>(null) }
    var permissionHealth by remember { mutableStateOf(PermissionStatusChecker.check(context)) }
    var permissionEntry by rememberSaveable { mutableStateOf<PermissionEntry?>(null) }
    var notificationPromptShown by rememberSaveable { mutableStateOf(false) }
    val alarmSnackbarHostState = remember { SnackbarHostState() }
    val timerSnackbarHostState = remember { SnackbarHostState() }
    val calendarSnackbarHostState = remember { SnackbarHostState() }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        permissionHealth = PermissionStatusChecker.check(context)
    }

    fun requestNotificationPermissionIfNeeded(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted && !notificationPromptShown) {
                notificationPromptShown = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return true
            }
        }
        return false
    }

    fun markPermissionGuideSeen() {
        if (!settings.alarmPermissionGuideSeen) {
            scope.launch { app.settingsRepository.markAlarmPermissionGuideSeen() }
        }
    }

    fun openPermissions(entry: PermissionEntry) {
        permissionHealth = PermissionStatusChecker.check(context)
        permissionEntry = entry
        markPermissionGuideSeen()
    }

    val firstEnabledAlarm = !settings.alarmPermissionGuideSeen && alarms.none { it.enabled }

    suspend fun showAlarmSaved(result: SaveAlarmResult) {
        val next = result.nextTriggerAt ?: return
        if (firstEnabledAlarm) {
            openPermissions(PermissionEntry.FIRST_ALARM)
            return
        }
        val message = if (result.scheduledSuccessfully) {
            val remaining = AlarmScheduleCalculator.formatRelativeRemaining(next, System.currentTimeMillis())
            "提醒已保存，$remaining 后响铃"
        } else {
            "提醒已保存，但未能安排响铃，请检查闹钟权限"
        }
        val host = when (selectedTab) {
            BottomTab.TIMERS -> timerSnackbarHostState
            BottomTab.CALENDAR -> calendarSnackbarHostState
            else -> alarmSnackbarHostState
        }
        host.showSnackbar(message)
    }

    // Restore last used bottom tab & calendar scene once on startup
    LaunchedEffect(Unit) {
        if (!initializedTab) {
            val initial = app.settingsRepository.settingsFlow.first()
            selectedTab = initial.lastTab
            selectedCalendarScene = initial.lastCalendarScene
            initializedTab = true
        }
    }

    // Jump straight to TimerExecution when opened from alarm ringing or timer notification
    LaunchedEffect(openTimerNonce) {
        if (openTimerNonce > 0 && app.timerController.state.value.snapshot != null) {
            selectedTab = BottomTab.TIMERS
            backStack = listOf(Screen.MainTabs, Screen.TimerExecution)
        }
    }

    // Keep a way to stop an alarm even if the OS suppresses all notifications.
    // Only show it over our own visible UI, once per occurrence (including on Back).
    LaunchedEffect(lifecycleOwner) {
        var lastShownAt: Long? = null
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            AlarmRingingService.activeAlarmsFlow.collect { active ->
                val alarm = active.firstOrNull() ?: return@collect
                if (alarm.triggeredAtWallMs != lastShownAt) {
                    lastShownAt = alarm.triggeredAtWallMs
                    context.startActivity(Intent(context, AlarmRingingActivity::class.java))
                }
            }
        }
    }

    // Refresh permissions & recheck schedules on resume
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val previousExact = permissionHealth.canScheduleExactAlarms
                val latest = PermissionStatusChecker.check(context)
                permissionHealth = latest
                if (!previousExact && latest.canScheduleExactAlarms) {
                    scope.launch { app.repository.rescheduleAllEnabledAlarms() }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun pushScreen(screen: Screen) {
        backStack = backStack + screen
    }

    fun popScreen() {
        if (backStack.size > 1) {
            backStack = backStack.dropLast(1)
        }
    }

    fun startPresetWithConflictCheck(preset: TimerPreset) {
        requestNotificationPermissionIfNeeded()
        if (app.timerController.hasActiveTask()) {
            pendingConflictPreset = preset
        } else {
            app.timerController.startPreset(preset)
            selectedTab = BottomTab.TIMERS
            backStack = listOf(Screen.MainTabs, Screen.TimerExecution)
        }
    }

    val currentScreen = backStack.lastOrNull() ?: Screen.MainTabs

    BackHandler(enabled = backStack.size > 1 && currentScreen != Screen.TimerExecution) {
        popScreen()
    }

    BitTempoTheme(themeMode = settings.themeMode) {
        when (currentScreen) {
            Screen.MainTabs, Screen.AlarmEditor -> {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        SlimBottomBar(
                            selectedTab = selectedTab,
                            onSelect = { tab ->
                                selectedTab = tab
                                scope.launch { app.settingsRepository.setLastTab(tab) }
                            },
                        )
                    },
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = innerPadding.calculateBottomPadding()),
                    ) {
                        when (selectedTab) {
                            BottomTab.ALARMS -> AlarmListScreen(
                                alarms = alarms,
                                presetsById = presetsById,
                                use24Hour = settings.use24Hour,
                                permissionWarning = permissionHealth.alarmWarning,
                                showPermissionTip = !settings.alarmPermissionGuideSeen,
                                onDismissPermissionTip = { markPermissionGuideSeen() },
                                runtimeTimerState = runtimeTimerState,
                                snackbarHostState = alarmSnackbarHostState,
                                onCreateAlarm = {
                                    alarmDraft = AlarmDraft.newFromSettings(settings)
                                    pushScreen(Screen.AlarmEditor)
                                },
                                onEditAlarm = { alarmId ->
                                    val found = alarms.firstOrNull { it.id == alarmId } ?: return@AlarmListScreen
                                    alarmDraft = AlarmDraft.fromDomain(found)
                                    pushScreen(Screen.AlarmEditor)
                                },
                                onToggleAlarm = { alarmId, enabled ->
                                    scope.launch {
                                        val res = app.repository.toggleAlarm(alarmId, enabled)
                                        if (res != null && enabled) showAlarmSaved(res)
                                    }
                                },
                                onSkipNext = { alarmId ->
                                    scope.launch {
                                        app.repository.skipNextOccurrence(alarmId)
                                        alarmSnackbarHostState.showSnackbar("已跳过最近一次提醒，可随时撤销")
                                    }
                                },
                                onUndoSkip = { alarmId ->
                                    scope.launch {
                                        app.repository.undoSkip(alarmId)
                                        alarmSnackbarHostState.showSnackbar("已恢复原定提醒")
                                    }
                                },
                                onDeleteAlarm = { alarmId ->
                                    scope.launch { app.repository.deleteAlarm(alarmId) }
                                },
                                onOpenLinkedPreset = { presetId ->
                                    pushScreen(Screen.TimerEditor(presetId = presetId, fromPicker = false))
                                },
                                onOpenPermissions = { openPermissions(PermissionEntry.MANUAL) },
                                onReturnToActiveTimer = {
                                    pushScreen(Screen.TimerExecution)
                                },
                            )

                            BottomTab.TIMERS -> TimerListScreen(
                                presets = presets,
                                alarms = alarms,
                                use24Hour = settings.use24Hour,
                                runtimeTimerState = runtimeTimerState,
                                snackbarHostState = timerSnackbarHostState,
                                onCreatePreset = {
                                    pushScreen(Screen.TimerEditor(presetId = null, fromPicker = false))
                                },
                                onEditPreset = { presetId ->
                                    pushScreen(Screen.TimerEditor(presetId = presetId, fromPicker = false))
                                },
                                onStartPreset = { preset ->
                                    startPresetWithConflictCheck(preset)
                                },
                                onDeletePreset = { presetId ->
                                    scope.launch { app.repository.deletePreset(presetId) }
                                },
                                onOpenLinkedAlarm = { alarmId ->
                                    val found = alarms.firstOrNull { it.id == alarmId } ?: return@TimerListScreen
                                    alarmDraft = AlarmDraft.fromDomain(found)
                                    pushScreen(Screen.AlarmEditor)
                                },
                                onReturnToActiveTimer = {
                                    pushScreen(Screen.TimerExecution)
                                },
                            )

                            BottomTab.CALENDAR -> {
                                val selectedCalendarDate = runCatching { LocalDate.parse(calendarSelectedDateIso) }
                                    .getOrElse { LocalDate.now() }
                                val selectedCalendarFilter = WorkoutFilter(
                                    presetId = calendarFilterPresetId,
                                    presetName = calendarFilterPresetName,
                                    label = calendarFilterLabel,
                                )
                                CalendarScreen(
                                    scene = selectedCalendarScene,
                                    selectedDate = selectedCalendarDate,
                                    preferredDayOfMonth = calendarPreferredDay,
                                    selectedWorkoutFilter = selectedCalendarFilter,
                                    workoutLogs = workoutLogs,
                                    alarmEvents = alarmEvents,
                                    lifeTimerLogs = lifeTimerLogs,
                                    presets = presets,
                                    alarms = alarms,
                                    use24Hour = settings.use24Hour,
                                    runtimeTimerState = runtimeTimerState,
                                    snackbarHostState = calendarSnackbarHostState,
                                    onSelectScene = { nextScene ->
                                        selectedCalendarScene = nextScene
                                        scope.launch { app.settingsRepository.setLastCalendarScene(nextScene) }
                                    },
                                    onSelectDate = { date, preferredDay ->
                                        calendarSelectedDateIso = date.toString()
                                        calendarPreferredDay = preferredDay
                                    },
                                    onSelectWorkoutFilter = { filter ->
                                        calendarFilterPresetId = filter.presetId
                                        calendarFilterPresetName = filter.presetName
                                        calendarFilterLabel = filter.label
                                    },
                                    onOpenAlarmEditor = { alarmId ->
                                        val found = alarms.firstOrNull { it.id == alarmId } ?: return@CalendarScreen
                                        alarmDraft = AlarmDraft.fromDomain(found)
                                        pushScreen(Screen.AlarmEditor)
                                    },
                                    onAddManualLog = { log ->
                                        scope.launch {
                                            app.repository.addWorkoutLog(log)
                                            calendarSnackbarHostState.showSnackbar("已记录「${log.presetName}」")
                                        }
                                    },
                                    onDeleteLog = { id ->
                                        scope.launch {
                                            app.repository.deleteWorkoutLog(id)
                                            calendarSnackbarHostState.showSnackbar("已删除训练记录")
                                        }
                                    },
                                    onCreateWorkoutPreset = {
                                        pushScreen(
                                            Screen.TimerEditor(
                                                presetId = null,
                                                fromPicker = false,
                                                initialTaskType = TaskType.WORKOUT,
                                            )
                                        )
                                    },
                                    onReturnToActiveTimer = {
                                        pushScreen(Screen.TimerExecution)
                                    },
                                )
                            }

                            BottomTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                permissionHealth = permissionHealth,
                                onOpenPermissions = { openPermissions(PermissionEntry.MANUAL) },
                                onThemeModeChange = { scope.launch { app.settingsRepository.setThemeMode(it) } },
                                onUse24HourChange = { scope.launch { app.settingsRepository.setUse24Hour(it) } },
                                onDefaultRingtoneChange = { scope.launch { app.settingsRepository.setDefaultRingtoneUri(it) } },
                                onDefaultAlarmVibrationChange = { scope.launch { app.settingsRepository.setDefaultAlarmVibration(it) } },
                                onDefaultSnoozeMinutesChange = { scope.launch { app.settingsRepository.setDefaultSnoozeMinutes(it) } },
                                onAlarmAutoStopMinutesChange = { scope.launch { app.settingsRepository.setAlarmAutoStopMinutes(it) } },
                                onDefaultPrepareSecChange = { scope.launch { app.settingsRepository.setDefaultPrepareSec(it) } },
                                onDefaultTimerSoundChange = { scope.launch { app.settingsRepository.setDefaultTimerSound(it) } },
                                onDefaultTimerCountdownChange = { scope.launch { app.settingsRepository.setDefaultTimerCountdown(it) } },
                                onDefaultTimerVibrationChange = { scope.launch { app.settingsRepository.setDefaultTimerVibration(it) } },
                                onDefaultKeepScreenOnChange = { scope.launch { app.settingsRepository.setDefaultKeepScreenOn(it) } },
                                onAudioFocusModeChange = { scope.launch { app.settingsRepository.setAudioFocusMode(it) } },
                            )
                        }
                    }
                }
            }

            is Screen.TimerEditor -> {
                val existing = currentScreen.presetId?.let { presetsById[it] }
                TimerEditorScreen(
                    existingPreset = existing,
                    settings = settings,
                    pickerCreateMode = currentScreen.fromPicker,
                    initialTaskType = currentScreen.initialTaskType,
                    onCancel = { popScreen() },
                    onSave = { preset, startImmediately ->
                        scope.launch {
                            val savedId = app.repository.savePreset(preset)
                            val savedPreset = preset.copy(id = savedId)
                            if (currentScreen.fromPicker) {
                                // PRD 5.1: auto-select new preset and return to TimerPicker, preserving alarm draft
                                alarmDraft = alarmDraft.copy(
                                    timerPresetId = savedId,
                                    taskType = savedPreset.taskType,
                                )
                                popScreen()
                            } else if (startImmediately) {
                                popScreen()
                                startPresetWithConflictCheck(savedPreset)
                            } else {
                                popScreen()
                            }
                        }
                    },
                )
            }

            Screen.TimerExecution -> {
                val snap = runtimeTimerState.snapshot
                val currentPreset = snap?.presetId?.let { presetsById[it] }
                val linkedEnabledAlarms = remember(alarms, snap?.sourceAlarmId, snap?.presetId) {
                    if (snap == null) {
                        emptyList()
                    } else if (snap.sourceAlarmId != null) {
                        alarms.filter { it.id == snap.sourceAlarmId && it.timerPresetId == snap.presetId && it.enabled }
                    } else {
                        alarms.filter { it.timerPresetId == snap.presetId && it.enabled }
                    }
                }
                TimerExecutionScreen(
                    runtimeState = runtimeTimerState,
                    audioFocusMode = settings.audioFocusMode,
                    currentPreset = currentPreset,
                    linkedEnabledAlarms = linkedEnabledAlarms,
                    onTickSync = { app.timerController.tickNow() },
                    onPause = { app.timerController.pause() },
                    onResume = { app.timerController.resume() },
                    onResetConfirm = { app.timerController.resetCurrent() },
                    onStopAndExit = {
                        app.timerController.stopAndClear()
                        selectedTab = BottomTab.TIMERS
                        backStack = listOf(Screen.MainTabs)
                    },
                    onRestartFinished = {
                        app.timerController.resetCurrent()
                    },
                    onNavigateBackToList = {
                        selectedTab = BottomTab.TIMERS
                        backStack = listOf(Screen.MainTabs)
                    },
                    onAdjustSetReps = { setNumber, delta ->
                        app.timerController.adjustSetReps(setNumber, delta)
                    },
                    onCompleteFreeRepsSet = {
                        app.timerController.completeCurrentSet()
                    },
                    onSelectWorkoutFeedback = { feedback ->
                        app.timerController.setWorkoutFeedback(runtimeTimerState.taskId, feedback)
                    },
                    onApplyWorkoutFeedback = { updatedPreset, postponeAlarmIds, feedback, message ->
                        if (app.timerController.confirmWorkout(runtimeTimerState.taskId, feedback)) {
                            selectedTab = BottomTab.TIMERS
                            backStack = listOf(Screen.MainTabs)
                            scope.launch {
                                app.repository.applyWorkoutProgression(updatedPreset, postponeAlarmIds)
                                timerSnackbarHostState.showSnackbar(message)
                            }
                        }
                    },
                )
            }
        }

        if (currentScreen == Screen.AlarmEditor) {
            AlarmEditorScreen(
                draft = alarmDraft,
                original = alarms.firstOrNull { it.id == alarmDraft.id },
                presets = presets,
                linkedPreset = alarmDraft.timerPresetId?.let { presetsById[it] },
                use24Hour = settings.use24Hour,
                defaultSnoozeMinutes = settings.defaultSnoozeMinutes,
                onDraftChange = { alarmDraft = it },
                onCreateNewPresetFromSheet = {
                    pushScreen(
                        Screen.TimerEditor(
                            presetId = null,
                            fromPicker = true,
                            initialTaskType = alarmDraft.taskType,
                        )
                    )
                },
                onCancel = { popScreen() },
                onSave = { domainAlarm ->
                    scope.launch {
                        val res = app.repository.saveAlarm(domainAlarm)
                        popScreen()
                        if (domainAlarm.enabled) showAlarmSaved(res)
                    }
                },
            )
        }

        permissionEntry?.let { entry ->
            AlarmPermissionsSheet(
                health = permissionHealth,
                afterSave = entry == PermissionEntry.FIRST_ALARM,
                onNotificationClick = {
                    if (!requestNotificationPermissionIfNeeded()) {
                        PermissionStatusChecker.openNotificationSettings(context)
                    }
                },
                onDismiss = { permissionEntry = null },
            )
        }

        pendingConflictPreset?.let { newPreset ->
            val currentName = runtimeTimerState.snapshot?.presetName ?: "当前计时"
            TimerConflictDialog(
                currentTaskName = currentName,
                newTaskName = newPreset.name,
                onReturnCurrent = {
                    pendingConflictPreset = null
                    selectedTab = BottomTab.TIMERS
                    backStack = listOf(Screen.MainTabs, Screen.TimerExecution)
                },
                onReplaceWithNew = {
                    pendingConflictPreset = null
                    app.timerController.startPreset(newPreset)
                    selectedTab = BottomTab.TIMERS
                    backStack = listOf(Screen.MainTabs, Screen.TimerExecution)
                },
                onDismiss = {
                    pendingConflictPreset = null
                },
            )
        }
    }
}
