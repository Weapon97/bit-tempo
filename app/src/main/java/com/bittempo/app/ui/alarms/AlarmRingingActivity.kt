package com.bittempo.app.ui.alarms

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bittempo.app.BitTempoApp
import com.bittempo.app.MainActivity
import com.bittempo.app.domain.model.RingingAlarmItem
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.timer.TimerEngineMath
import com.bittempo.app.system.AlarmRingingService
import com.bittempo.app.ui.components.TimerConflictDialog
import com.bittempo.app.ui.theme.BitTempoTheme
import com.bittempo.app.ui.theme.BrandColors
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

class AlarmRingingActivity : ComponentActivity() {

    private var mutedByVolumeKey = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenWindow()

        val app = application as BitTempoApp

        setContent {
            val settings by app.settingsRepository.settingsFlow.collectAsState(initial = null)
            val activeAlarms by AlarmRingingService.activeAlarmsFlow.collectAsState()
            val isRinging by AlarmRingingService.isRingingFlow.collectAsState()
            val isTriggerPending by AlarmRingingService.isTriggerPendingFlow.collectAsState()
            val runtimeTimerState by app.timerController.state.collectAsState()
            var pendingConflict by remember { mutableStateOf<Pair<RingingAlarmItem, TimerPreset>?>(null) }

            var hasSeenAlarm by remember { mutableStateOf(activeAlarms.isNotEmpty()) }
            LaunchedEffect(activeAlarms, isRinging, isTriggerPending) {
                if (activeAlarms.isNotEmpty()) {
                    hasSeenAlarm = true
                } else if (!isTriggerPending && (hasSeenAlarm || !isRinging)) {
                    finish()
                } else if (isTriggerPending) {
                    // Guard against staying blank if service fails to deliver an active alarm
                    delay(5_000L)
                    if (AlarmRingingService.activeAlarmsFlow.value.isEmpty() && !AlarmRingingService.isRingingFlow.value) {
                        finish()
                    }
                }
            }

            BitTempoTheme(
                themeMode = settings?.themeMode ?: com.bittempo.app.domain.model.ThemeMode.DARK,
                forceDarkStatusBarIcons = false,
            ) {
                RingingScreenContent(
                    alarms = activeAlarms,
                    muted = mutedByVolumeKey.value,
                    onStartLinkedTimer = { alarm, preset ->
                        if (app.timerController.hasActiveTask()) {
                            pendingConflict = alarm to preset
                        } else {
                            launchPresetFromAlarm(app, alarm.alarmId, preset)
                        }
                    },
                    onSnooze = { alarm ->
                        AlarmRingingService.snoozeAlarm(this, alarm.alarmId)
                    },
                    onDismiss = { alarm ->
                        AlarmRingingService.dismissAlarm(alarm.alarmId)
                    },
                )

                pendingConflict?.let { (alarm, preset) ->
                    val currentName = runtimeTimerState.snapshot?.presetName ?: "进行中的计时"
                    TimerConflictDialog(
                        currentTaskName = currentName,
                        newTaskName = preset.name,
                        onReturnCurrent = {
                            pendingConflict = null
                            AlarmRingingService.dismissAlarm(alarm.alarmId)
                            openTimerExecutionInMain()
                        },
                        onReplaceWithNew = {
                            pendingConflict = null
                            launchPresetFromAlarm(app, alarm.alarmId, preset)
                        },
                        onDismiss = {
                            pendingConflict = null
                        },
                    )
                }
            }
        }
    }

    private fun launchPresetFromAlarm(app: BitTempoApp, alarmId: Long, preset: TimerPreset) {
        AlarmRingingService.dismissAlarm(alarmId)
        app.timerController.startPreset(preset, sourceAlarmId = alarmId)
        openTimerExecutionInMain()
    }

    private fun openTimerExecutionInMain() {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val openMain = {
            val intent = Intent(this, MainActivity::class.java).apply {
                action = MainActivity.ACTION_OPEN_TIMER_EXECUTION
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            startActivity(intent)
            finish()
        }
        if (km.isKeyguardLocked) {
            km.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() = openMain()
                    override fun onDismissCancelled() = openMain()
                    override fun onDismissError() = openMain()
                }
            )
        } else {
            openMain()
        }
    }

    override fun onStart() {
        super.onStart()
        isShowing = true
    }

    override fun onStop() {
        isShowing = false
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        mutedByVolumeKey.value = false
    }

    companion object {
        @Volatile
        var isShowing: Boolean = false
            private set
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            AlarmRingingService.muteAudio()
            mutedByVolumeKey.value = true
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun configureLockScreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON,
        )
    }
}

@Composable
private fun RingingScreenContent(
    alarms: List<RingingAlarmItem>,
    muted: Boolean,
    onStartLinkedTimer: (RingingAlarmItem, TimerPreset) -> Unit,
    onSnooze: (RingingAlarmItem) -> Unit,
    onDismiss: (RingingAlarmItem) -> Unit,
) {
    val today = remember { LocalDate.now() }
    val weekdayText = remember(today) {
        today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.SIMPLIFIED_CHINESE)
    }
    val dateLine = "${today.monthValue} 月 ${today.dayOfMonth} 日 $weekdayText"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF141820))
            .safeDrawingPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (muted) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = "已按音量键静音，等待操作",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }

            if (alarms.size > 1) {
                Text(
                    text = "同时触发 ${alarms.size} 个闹钟，请逐项处理",
                    color = Color(0xFFFACC15),
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            alarms.forEach { alarm ->
                RingingAlarmCard(
                    alarm = alarm,
                    dateLine = dateLine,
                    compact = alarms.size > 1,
                    onStartLinkedTimer = { preset -> onStartLinkedTimer(alarm, preset) },
                    onSnooze = { onSnooze(alarm) },
                    onDismiss = { onDismiss(alarm) },
                )
            }
        }
        // Keep the single alarm's controls visible even with long notes or large fonts.
        alarms.singleOrNull()?.let { alarm ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp)) {
                AlarmControls(alarm, allowSwipe = true, onSnooze = { onSnooze(alarm) }, onDismiss = { onDismiss(alarm) })
            }
        }
    }
}

@Composable
private fun RingingAlarmCard(
    alarm: RingingAlarmItem,
    dateLine: String,
    compact: Boolean,
    onStartLinkedTimer: (TimerPreset) -> Unit,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (compact) {
                    Modifier
                        .background(Color(0xFF222937), RoundedCornerShape(14.dp))
                        .padding(20.dp)
                } else {
                    Modifier.padding(top = 24.dp)
                }
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = alarm.alarmTimeLabel,
            color = Color.White,
            fontSize = if (compact) 46.sp else 72.sp,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = dateLine,
            color = Color(0xFFCBD5E1),
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = alarm.alarmName + if (alarm.isSnooze) "（稍后提醒）" else "",
            color = Color.White,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp),
            textAlign = TextAlign.Center,
        )
        Text(
            text = alarm.intervalLabel,
            color = Color(0xFF94A3B8),
            style = MaterialTheme.typography.bodyLarge,
        )
        if (alarm.remark.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = alarm.remark,
                color = Color(0xFFCBD5E1),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }

        val preset = alarm.linkedPreset
        if (preset != null) {
            Spacer(Modifier.height(24.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF222937),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = preset.name,
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    val specLine = when {
                        preset.isFreeRepsMode -> "目标 ${preset.targetReps} 次（自由按次）/ ${preset.effectiveRestLabel} ${TimerEngineMath.formatDurationChinese(preset.restSec.toLong())} / ${preset.sets} 组"
                        preset.isTempoRepsMode -> "目标 ${preset.targetReps} 次（节拍 ${preset.tempoConfig.formatCompact()}）/ ${preset.effectiveRestLabel} ${TimerEngineMath.formatDurationChinese(preset.restSec.toLong())} / ${preset.sets} 组"
                        else -> "${preset.effectiveWorkLabel} ${TimerEngineMath.formatDurationChinese(preset.workSec.toLong())} / ${preset.effectiveRestLabel} ${TimerEngineMath.formatDurationChinese(preset.restSec.toLong())} / ${preset.sets} 组"
                    } + if (preset.cooldownSec > 0) " + 运动后放松 ${TimerEngineMath.formatDurationChinese(preset.cooldownSec.toLong())}" else ""
                    Text(
                        text = specLine,
                        color = Color(0xFFCBD5E1),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                    val durationLine = if (preset.isFreeRepsMode) {
                        "组间休息共 ${TimerEngineMath.formatDurationChinese(preset.totalRestSec)}（动作不限时）"
                    } else {
                        "预计 ${TimerEngineMath.formatDurationChinese(preset.totalDurationSec)}（${TimerEngineMath.formatClock(preset.totalDurationSec)}）"
                    }
                    Text(
                        text = durationLine,
                        color = Color(0xFFA9C2FF),
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = { onStartLinkedTimer(preset) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrandColors.Blue,
                    contentColor = Color.White,
                ),
            ) {
                Text("开始计时", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (compact) {
            Spacer(Modifier.height(14.dp))
            AlarmControls(alarm, allowSwipe = false, onSnooze = onSnooze, onDismiss = onDismiss)
        }
    }
}

@Composable
private fun AlarmControls(
    alarm: RingingAlarmItem,
    allowSwipe: Boolean,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (alarm.snoozeMinutes > 0) {
        OutlinedButton(
            onClick = onSnooze,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
        ) {
            Text("${alarm.snoozeMinutes} 分钟后提醒", fontSize = 16.sp)
        }
        Spacer(Modifier.height(14.dp))
    }

    // Only the fixed button handles swipes. Scrolling a list of alarms must not dismiss one.
    var progress by remember(alarm.alarmId) { mutableFloatStateOf(0f) }
    val swipe = if (!allowSwipe) Modifier else Modifier.pointerInput(alarm.alarmId) {
        val threshold = 52.dp.toPx()
        detectVerticalDragGestures(
            onDragStart = { progress = 0f },
            onDragCancel = { progress = 0f },
            onDragEnd = {
                if (progress >= 1f) onDismiss()
                progress = 0f
            },
        ) { change, delta ->
            change.consume()
            progress = (progress - delta / threshold).coerceIn(0f, 1f)
        }
    }
    Button(
        onClick = onDismiss,
        modifier = Modifier.fillMaxWidth().height(56.dp).then(swipe),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626), contentColor = Color.White),
    ) {
        val label = when {
            !allowSwipe -> "关闭本次提醒"
            progress >= 1f -> "松开关闭"
            else -> "点击或上滑关闭"
        }
        Text(label, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}
