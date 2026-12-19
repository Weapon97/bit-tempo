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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.bittempo.app.data.prefs.AppSettings
import com.bittempo.app.domain.alarm.AlarmScheduleCalculator
import com.bittempo.app.domain.model.BottomTab
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.system.PermissionStatusChecker
import com.bittempo.app.ui.alarms.AlarmDraft
import com.bittempo.app.ui.alarms.AlarmEditorScreen
import com.bittempo.app.ui.alarms.AlarmListScreen
import com.bittempo.app.ui.alarms.TimerPickerScreen
import com.bittempo.app.ui.components.TimerConflictDialog
import com.bittempo.app.ui.settings.SettingsScreen
import com.bittempo.app.ui.theme.BitTempoTheme
import com.bittempo.app.ui.timers.TimerEditorScreen
import com.bittempo.app.ui.timers.TimerExecutionScreen
import com.bittempo.app.ui.timers.TimerListScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private sealed interface Screen {
    data object MainTabs : Screen
    data object AlarmEditor : Screen
    data object TimerPicker : Screen
    data class TimerEditor(val presetId: Long?, val fromPicker: Boolean) : Screen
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
    val runtimeTimerState by app.timerController.state.collectAsState()

    val presetsById = remember(presets) { presets.associateBy { it.id } }

    var selectedTab by remember { mutableStateOf(BottomTab.ALARMS) }
    var initializedTab by remember { mutableStateOf(false) }
    var backStack by remember { mutableStateOf<List<Screen>>(listOf(Screen.MainTabs)) }
    var alarmDraft by remember { mutableStateOf(AlarmDraft()) }
    var pendingConflictPreset by remember { mutableStateOf<TimerPreset?>(null) }
    var permissionHealth by remember { mutableStateOf(PermissionStatusChecker.check(context)) }
    val alarmSnackbarHostState = remember { SnackbarHostState() }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        permissionHealth = PermissionStatusChecker.check(context)
    }

    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Restore last used bottom tab once on startup
    LaunchedEffect(Unit) {
        if (!initializedTab) {
            val initial = app.settingsRepository.settingsFlow.first()
            selectedTab = initial.lastTab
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
            Screen.MainTabs -> {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        Column {
                            HorizontalDivider(
                                thickness = 0.8.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp,
                            ) {
                                val navItemColors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                NavigationBarItem(
                                    selected = selectedTab == BottomTab.ALARMS,
                                    onClick = {
                                        selectedTab = BottomTab.ALARMS
                                        scope.launch { app.settingsRepository.setLastTab(BottomTab.ALARMS) }
                                    },
                                    icon = { Icon(Icons.Default.Alarm, contentDescription = "周期闹钟") },
                                    label = { Text(BottomTab.ALARMS.label) },
                                    colors = navItemColors,
                                )
                                NavigationBarItem(
                                    selected = selectedTab == BottomTab.TIMERS,
                                    onClick = {
                                        selectedTab = BottomTab.TIMERS
                                        scope.launch { app.settingsRepository.setLastTab(BottomTab.TIMERS) }
                                    },
                                    icon = { Icon(Icons.Default.Timer, contentDescription = "间歇计时") },
                                    label = { Text(BottomTab.TIMERS.label) },
                                    colors = navItemColors,
                                )
                                NavigationBarItem(
                                    selected = selectedTab == BottomTab.SETTINGS,
                                    onClick = {
                                        selectedTab = BottomTab.SETTINGS
                                        scope.launch { app.settingsRepository.setLastTab(BottomTab.SETTINGS) }
                                    },
                                    icon = { Icon(Icons.Default.Settings, contentDescription = "设置") },
                                    label = { Text(BottomTab.SETTINGS.label) },
                                    colors = navItemColors,
                                )
                            }
                        }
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
                                permissionHealth = permissionHealth,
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
                                    if (enabled) requestNotificationPermissionIfNeeded()
                                    scope.launch {
                                        val res = app.repository.toggleAlarm(alarmId, enabled)
                                        if (res != null && enabled && res.nextTriggerAt != null) {
                                            val rel = AlarmScheduleCalculator.formatRelativeRemaining(
                                                res.nextTriggerAt,
                                                System.currentTimeMillis(),
                                            )
                                            val msg = if (res.scheduledSuccessfully) {
                                                "闹钟已开启，将在 $rel 后响铃"
                                            } else {
                                                "闹钟已保存，但调度权限受限，请前往设置授权"
                                            }
                                            alarmSnackbarHostState.showSnackbar(msg)
                                        }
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
                                onOpenPermissions = {
                                    selectedTab = BottomTab.SETTINGS
                                    scope.launch { app.settingsRepository.setLastTab(BottomTab.SETTINGS) }
                                },
                                onReturnToActiveTimer = {
                                    pushScreen(Screen.TimerExecution)
                                },
                            )

                            BottomTab.TIMERS -> TimerListScreen(
                                presets = presets,
                                alarms = alarms,
                                use24Hour = settings.use24Hour,
                                runtimeTimerState = runtimeTimerState,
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

                            BottomTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                permissionHealth = permissionHealth,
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

            Screen.AlarmEditor -> {
                AlarmEditorScreen(
                    draft = alarmDraft,
                    linkedPreset = alarmDraft.timerPresetId?.let { presetsById[it] },
                    use24Hour = settings.use24Hour,
                    defaultSnoozeMinutes = settings.defaultSnoozeMinutes,
                    onDraftChange = { alarmDraft = it },
                    onOpenTimerPicker = { pushScreen(Screen.TimerPicker) },
                    onCancel = { popScreen() },
                    onSave = { domainAlarm ->
                        requestNotificationPermissionIfNeeded()
                        scope.launch {
                            val res = app.repository.saveAlarm(domainAlarm)
                            popScreen()
                            if (domainAlarm.enabled && res.nextTriggerAt != null) {
                                val rel = AlarmScheduleCalculator.formatRelativeRemaining(
                                    res.nextTriggerAt,
                                    System.currentTimeMillis(),
                                )
                                val msg = if (res.scheduledSuccessfully) {
                                    "闹钟已设置，将在 $rel 后响铃"
                                } else {
                                    "闹钟已保存，但精确闹钟权限未授予，请前往设置授权"
                                }
                                alarmSnackbarHostState.showSnackbar(msg)
                            }
                        }
                    },
                )
            }

            Screen.TimerPicker -> {
                TimerPickerScreen(
                    presets = presets,
                    selectedPresetId = alarmDraft.timerPresetId,
                    onSelect = { presetId ->
                        alarmDraft = alarmDraft.copy(timerPresetId = presetId)
                        popScreen()
                    },
                    onCreateNewPreset = {
                        pushScreen(Screen.TimerEditor(presetId = null, fromPicker = true))
                    },
                    onBack = { popScreen() },
                )
            }

            is Screen.TimerEditor -> {
                val existing = currentScreen.presetId?.let { presetsById[it] }
                TimerEditorScreen(
                    existingPreset = existing,
                    settings = settings,
                    pickerCreateMode = currentScreen.fromPicker,
                    onCancel = { popScreen() },
                    onSave = { preset, startImmediately ->
                        scope.launch {
                            val savedId = app.repository.savePreset(preset)
                            val savedPreset = preset.copy(id = savedId)
                            if (currentScreen.fromPicker) {
                                // PRD 5.1: auto-select new preset and return to TimerPicker, preserving alarm draft
                                alarmDraft = alarmDraft.copy(timerPresetId = savedId)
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
                TimerExecutionScreen(
                    runtimeState = runtimeTimerState,
                    audioFocusMode = settings.audioFocusMode,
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
                )
            }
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
