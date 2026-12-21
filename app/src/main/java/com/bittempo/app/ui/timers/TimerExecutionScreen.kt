package com.bittempo.app.ui.timers

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bittempo.app.domain.alarm.AlarmScheduleCalculator
import com.bittempo.app.domain.model.AudioFocusMode
import com.bittempo.app.domain.model.PeriodicAlarm
import com.bittempo.app.domain.model.TempoSubPhase
import com.bittempo.app.domain.model.TimerPhase
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.model.TimerRunSnapshot
import com.bittempo.app.domain.model.TimerRuntimeState
import com.bittempo.app.domain.model.WorkoutFeedback
import com.bittempo.app.domain.timer.TimerEngineMath
import com.bittempo.app.domain.workout.WorkoutProgressionEngine
import com.bittempo.app.ui.components.CircularCountdownRing
import com.bittempo.app.ui.components.TickCard
import com.bittempo.app.ui.components.TickSwitch
import com.bittempo.app.ui.theme.BrandColors
import com.bittempo.app.ui.theme.ModeColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private data class PhaseAtmosphere(
    val canvasBg: Color,
    val accent: Color,
    val badgeBg: Color,
    val badgeFg: Color,
)

@Composable
private fun rememberPhaseAtmosphere(phase: TimerPhase, darkTheme: Boolean): PhaseAtmosphere {
    val target = if (!darkTheme) {
        when (phase) {
            TimerPhase.PREPARE -> PhaseAtmosphere(
                canvasBg = Color(0xFFFEF8E6),
                accent = Color(0xFFF59E0B),
                badgeBg = Color(0xFFFEF0C7),
                badgeFg = Color(0xFFB45309),
            )
            TimerPhase.WORK -> PhaseAtmosphere(
                canvasBg = Color(0xFFFFF3EA),
                accent = BrandColors.Orange,
                badgeBg = Color(0xFFFFE6D8),
                badgeFg = Color(0xFFC2410C),
            )
            TimerPhase.REST -> PhaseAtmosphere(
                canvasBg = Color(0xFFEEF5FF),
                accent = Color(0xFF2563EB),
                badgeBg = Color(0xFFDBEAFE),
                badgeFg = Color(0xFF1D4ED8),
            )
            TimerPhase.COOLDOWN -> PhaseAtmosphere(
                canvasBg = Color(0xFFECFEFF),
                accent = Color(0xFF0D9488),
                badgeBg = Color(0xFFCCFBF1),
                badgeFg = Color(0xFF0F766E),
            )
            TimerPhase.PAUSED, TimerPhase.IDLE -> PhaseAtmosphere(
                canvasBg = Color(0xFFF5F2EC),
                accent = Color(0xFF8C8883),
                badgeBg = Color(0xFFE9E4DC),
                badgeFg = Color(0xFF57534E),
            )
            TimerPhase.FINISHED -> PhaseAtmosphere(
                canvasBg = Color(0xFFF0FAF3),
                accent = Color(0xFF16A34A),
                badgeBg = Color(0xFFDCFCE7),
                badgeFg = Color(0xFF15803D),
            )
        }
    } else {
        when (phase) {
            TimerPhase.PREPARE -> PhaseAtmosphere(
                canvasBg = Color(0xFF211C13),
                accent = Color(0xFFFBBF24),
                badgeBg = Color(0xFF3B2E12),
                badgeFg = Color(0xFFFDE68A),
            )
            TimerPhase.WORK -> PhaseAtmosphere(
                canvasBg = Color(0xFF231712),
                accent = Color(0xFFFF7A42),
                badgeBg = Color(0xFF472110),
                badgeFg = Color(0xFFFFD8C4),
            )
            TimerPhase.REST -> PhaseAtmosphere(
                canvasBg = Color(0xFF131A24),
                accent = Color(0xFF60A5FA),
                badgeBg = Color(0xFF1B2E4B),
                badgeFg = Color(0xFFBFDBFE),
            )
            TimerPhase.COOLDOWN -> PhaseAtmosphere(
                canvasBg = Color(0xFF102022),
                accent = Color(0xFF2DD4BF),
                badgeBg = Color(0xFF134E4A),
                badgeFg = Color(0xFF99F6E4),
            )
            TimerPhase.PAUSED, TimerPhase.IDLE -> PhaseAtmosphere(
                canvasBg = Color(0xFF1B1917),
                accent = Color(0xFFA8A29E),
                badgeBg = Color(0xFF2E2A26),
                badgeFg = Color(0xFFD6D3D1),
            )
            TimerPhase.FINISHED -> PhaseAtmosphere(
                canvasBg = Color(0xFF132018),
                accent = Color(0xFF4ADE80),
                badgeBg = Color(0xFF173823),
                badgeFg = Color(0xFFBBF7D0),
            )
        }
    }

    val canvasBg by animateColorAsState(target.canvasBg, tween(350), label = "canvasBg")
    val accent by animateColorAsState(target.accent, tween(300), label = "accent")
    val badgeBg by animateColorAsState(target.badgeBg, tween(300), label = "badgeBg")
    val badgeFg by animateColorAsState(target.badgeFg, tween(300), label = "badgeFg")
    return PhaseAtmosphere(canvasBg, accent, badgeBg, badgeFg)
}

@Composable
fun TimerExecutionScreen(
    runtimeState: TimerRuntimeState,
    audioFocusMode: AudioFocusMode,
    currentPreset: TimerPreset? = null,
    linkedEnabledAlarms: List<PeriodicAlarm> = emptyList(),
    onTickSync: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onResetConfirm: () -> Unit,
    onStopAndExit: () -> Unit,
    onRestartFinished: () -> Unit,
    onNavigateBackToList: () -> Unit,
    onAdjustSetReps: (Int, Int) -> Unit = { _, _ -> },
    onCompleteFreeRepsSet: () -> Unit = {},
    onApplyWorkoutFeedback: (TimerPreset, List<Long>, WorkoutFeedback, Int?, String) -> Unit = { _, _, _, _, _ -> },
    onSkipAndFinishWorkout: (Int?) -> Unit = { _ -> },
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val snapshot = runtimeState.snapshot
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onTickSync()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val shouldKeepScreenOn = runtimeState.phase.isRunning && (snapshot?.keepScreenOn == true)
    DisposableEffect(activity, shouldKeepScreenOn) {
        if (shouldKeepScreenOn) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var showResetDialog by remember { mutableStateOf(false) }
    var wasRunningBeforeReset by remember { mutableStateOf(false) }
    var showFinishConfirmDialog by remember { mutableStateOf(false) }

    BackHandler {
        if (runtimeState.phase == TimerPhase.FINISHED) {
            val snap = runtimeState.snapshot
            if (snap != null && snap.isWorkout) {
                val totalActual = if (snap.isRepsMode) {
                    (1..snap.sets).sumOf { runtimeState.completedRepsBySet[it] ?: snap.targetReps }
                } else {
                    null
                }
                onSkipAndFinishWorkout(totalActual)
            } else {
                onStopAndExit()
            }
        } else if (runtimeState.phase == TimerPhase.IDLE) {
            onStopAndExit()
        } else {
            onNavigateBackToList()
        }
    }

    if (snapshot == null || runtimeState.phase == TimerPhase.IDLE) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("当前没有进行中的计时任务", style = MaterialTheme.typography.titleLarge)
                Button(onClick = onNavigateBackToList, shape = RoundedCornerShape(24.dp)) {
                    Text("返回列表")
                }
            }
        }
        return
    }

    val atmosphere = rememberPhaseAtmosphere(runtimeState.phase, darkTheme)

    val isVisualOnly = audioFocusMode == AudioFocusMode.SILENT ||
        (!snapshot.soundEnabled && !snapshot.vibrationEnabled) ||
        (audioFocusMode == AudioFocusMode.VIBRATE_ONLY && !snapshot.vibrationEnabled)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(atmosphere.canvasBg)
            .safeDrawingPadding()
            .padding(horizontal = 22.dp, vertical = 12.dp),
    ) {
        if (runtimeState.phase == TimerPhase.FINISHED) {
            if (snapshot.isWorkout) {
                WorkoutFinishedContent(
                    snapshot = snapshot,
                    basePreset = currentPreset ?: presetFromSnapshot(snapshot),
                    completedRepsBySet = runtimeState.completedRepsBySet,
                    displayTotalDurationSec = TimerEngineMath.actualTotalDurationSec(runtimeState),
                    linkedEnabledAlarms = linkedEnabledAlarms,
                    atmosphere = atmosphere,
                    onAdjustSetReps = onAdjustSetReps,
                    onApplyFeedback = onApplyWorkoutFeedback,
                    onRestart = onRestartFinished,
                    onBackToList = onSkipAndFinishWorkout,
                )
            } else {
                FinishedContent(
                    presetName = snapshot.presetName,
                    completedSets = snapshot.sets,
                    totalWorkSec = snapshot.totalWorkSec,
                    totalRestSec = snapshot.totalRestSec,
                    totalDurationSec = snapshot.totalDurationSec,
                    atmosphere = atmosphere,
                    onRestart = onRestartFinished,
                    onBackToList = onStopAndExit,
                )
            }
        } else {
            ActiveExecutionContent(
                runtimeState = runtimeState,
                atmosphere = atmosphere,
                isVisualOnly = isVisualOnly,
                onMinimize = onNavigateBackToList,
                onPause = onPause,
                onResume = onResume,
                onAdjustSetReps = onAdjustSetReps,
                onCompleteFreeRepsSet = onCompleteFreeRepsSet,
                onRequestReset = {
                    wasRunningBeforeReset = runtimeState.phase.isRunning
                    if (wasRunningBeforeReset) {
                        onPause()
                    }
                    showResetDialog = true
                },
                onRequestFinishEarly = { showFinishConfirmDialog = true },
            )
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = {
                showResetDialog = false
                if (wasRunningBeforeReset) onResume()
            },
            title = { Text("确定重新开始？") },
            text = { Text("当前计时进度将被清空，将从整套起点重新开始。") },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDialog = false
                        wasRunningBeforeReset = false
                        onResetConfirm()
                    }
                ) { Text("重新开始") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        if (wasRunningBeforeReset) onResume()
                    }
                ) { Text("取消") }
            },
        )
    }

    if (showFinishConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showFinishConfirmDialog = false },
            title = { Text("提前结束计时？") },
            text = { Text("结束后将停止本次计时并清除运行通知，不影响任何周期闹钟计划。") },
            confirmButton = {
                Button(
                    onClick = {
                        showFinishConfirmDialog = false
                        onStopAndExit()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("结束计时") }
            },
            dismissButton = {
                TextButton(onClick = { showFinishConfirmDialog = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun ActiveExecutionContent(
    runtimeState: TimerRuntimeState,
    atmosphere: PhaseAtmosphere,
    isVisualOnly: Boolean,
    onMinimize: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onAdjustSetReps: (Int, Int) -> Unit,
    onCompleteFreeRepsSet: () -> Unit,
    onRequestReset: () -> Unit,
    onRequestFinishEarly: () -> Unit,
) {
    val snapshot = runtimeState.snapshot ?: return
    val isFreeRepsWork = snapshot.isFreeRepsMode && runtimeState.effectivePhase == TimerPhase.WORK
    val displaySec = TimerEngineMath.displaySeconds(runtimeState.remainingMs).toLong()
    val clockText = TimerEngineMath.formatClock(displaySec)
    val elapsedWorkText = TimerEngineMath.formatClock(runtimeState.elapsedInPhaseMs / 1000L)
    val totalRemSec = TimerEngineMath.displaySeconds(TimerEngineMath.totalRemainingMs(runtimeState)).toLong()
    val totalRemText = TimerEngineMath.formatClock(totalRemSec)

    val repProgress = if (snapshot.isTempoRepsMode && runtimeState.effectivePhase == TimerPhase.WORK) {
        TimerEngineMath.computeTempoRepProgress(
            snapshot = snapshot,
            phaseDurationMs = runtimeState.phaseDurationMs,
            remainingMs = runtimeState.remainingMs,
        )
    } else {
        null
    }

    val phaseProgress = if (isFreeRepsWork) {
        1f
    } else if (repProgress != null && repProgress.subPhaseDurationSec > 0) {
        val elapsedInPhaseMs = (runtimeState.phaseDurationMs - runtimeState.remainingMs).coerceAtLeast(0L)
        val cycleMs = snapshot.tempoConfig.repCycleSec.coerceAtLeast(1) * 1000L
        val msInCycle = (elapsedInPhaseMs % cycleMs).toFloat()
        if (repProgress.subPhase == TempoSubPhase.PREP) {
            val prepMs = snapshot.tempoConfig.repPrepSec.coerceAtLeast(1) * 1000f
            (1f - msInCycle / prepMs).coerceIn(0f, 1f)
        } else {
            val actionMs = snapshot.tempoConfig.repActionSec.coerceAtLeast(1) * 1000f
            val prepMs = snapshot.tempoConfig.repPrepSec * 1000f
            (1f - (msInCycle - prepMs) / actionMs).coerceIn(0f, 1f)
        }
    } else if (runtimeState.phaseDurationMs > 0L) {
        (runtimeState.remainingMs.toFloat() / runtimeState.phaseDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val phaseTitle = when (runtimeState.phase) {
        TimerPhase.PREPARE -> if (snapshot.prepareSec >= 60) "热身准备" else "准备"
        TimerPhase.WORK -> when {
            isFreeRepsWork -> "自由按次"
            repProgress != null -> if (repProgress.subPhase == TempoSubPhase.PREP) {
                "准备 · ${repProgress.subPhaseRemainingSec}s"
            } else {
                "${snapshot.effectiveWorkLabel} · ${repProgress.subPhaseRemainingSec}s"
            }
            else -> snapshot.effectiveWorkLabel
        }
        TimerPhase.REST -> snapshot.effectiveRestLabel
        TimerPhase.COOLDOWN -> "冷身"
        TimerPhase.PAUSED -> {
            val orig = when (runtimeState.pausedFromPhase) {
                TimerPhase.PREPARE -> "准备"
                TimerPhase.WORK -> if (snapshot.isFreeRepsMode) "自由按次" else snapshot.effectiveWorkLabel
                TimerPhase.REST -> snapshot.effectiveRestLabel
                TimerPhase.COOLDOWN -> "冷身"
                else -> ""
            }
            "已暂停 · $orig"
        }
        else -> ""
    }

    val setHeader = when (runtimeState.effectivePhase) {
        TimerPhase.PREPARE -> "共 ${snapshot.sets} 组"
        TimerPhase.REST -> "已完成 ${runtimeState.completedSets}/${snapshot.sets} 组"
        TimerPhase.COOLDOWN -> "冷身收尾"
        else -> "第 ${runtimeState.currentSet}/${snapshot.sets} 组"
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Minimal TickTick-Focus top bar with back/minimize + title + set pill
        Box(modifier = Modifier.fillMaxWidth()) {
            IconButton(
                onClick = onMinimize,
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回列表",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = snapshot.presetName,
                    color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = setHeader,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                )
            }
        }

        // Centerpiece: floating pure-white dial with luminous phase-colored ring
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            if (isVisualOnly) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                ) {
                    Text(
                        text = "纯视觉计时",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }

            // Floating white dial housing the colored progress ring
            Box(
                modifier = Modifier
                    .size(292.dp)
                    .shadow(
                        elevation = 14.dp,
                        shape = CircleShape,
                        ambientColor = atmosphere.accent.copy(alpha = 0.14f),
                        spotColor = atmosphere.accent.copy(alpha = 0.22f),
                    )
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center,
            ) {
                CircularCountdownRing(
                    progress = phaseProgress,
                    color = atmosphere.accent,
                    strokeWidth = 10.dp,
                    modifier = Modifier.size(264.dp),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Colored phase pill badge
                        Surface(
                            shape = CircleShape,
                            color = atmosphere.badgeBg,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(atmosphere.accent),
                                )
                                Text(
                                    text = phaseTitle,
                                    color = atmosphere.badgeFg,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }

                        if (isFreeRepsWork) {
                            Text(
                                text = "目标 ${snapshot.targetReps} 次",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 40.sp,
                                fontWeight = FontWeight.ExtraBold,
                                style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "本组已用 $elapsedWorkText",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            )
                        } else if (repProgress != null) {
                            Text(
                                text = "${repProgress.currentRep}/${repProgress.totalReps}",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 62.sp,
                                fontWeight = FontWeight.ExtraBold,
                                style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "本组剩余 $clockText · 总剩余 $totalRemText",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.sp,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        } else {
                            val clockFontSize = if (clockText.length > 5) 48.sp else 66.sp
                            Text(
                                text = clockText,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = clockFontSize,
                                fontWeight = FontWeight.ExtraBold,
                                style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                            )

                            Text(
                                text = "总剩余 $totalRemText",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                }
            }

            // Set dots or slim bar
            if (snapshot.sets <= 12) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (setIdx in 1..snapshot.sets) {
                        val isDone = setIdx <= runtimeState.completedSets
                        val isCurrent = setIdx == runtimeState.currentSet && runtimeState.effectivePhase == TimerPhase.WORK
                        val dotColor = when {
                            isDone -> atmosphere.accent
                            isCurrent -> atmosphere.accent.copy(alpha = 0.65f)
                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                        }
                        Box(
                            modifier = Modifier
                                .size(if (isCurrent) 11.dp else 8.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                    }
                }
            } else {
                val progress = (runtimeState.completedSets.toFloat() / snapshot.sets.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth(0.68f)
                        .height(6.dp)
                        .clip(CircleShape),
                    color = atmosphere.accent,
                    trackColor = atmosphere.accent.copy(alpha = 0.16f),
                )
            }

            // Prominent manual complete CTA during free-reps WORK phase
            if (isFreeRepsWork && runtimeState.phase.isRunning) {
                val completeLabel = when {
                    runtimeState.currentSet >= snapshot.sets -> "完成全部训练"
                    snapshot.restSec > 0 -> "完成第 ${runtimeState.currentSet} 组 · 开始休息"
                    else -> "完成第 ${runtimeState.currentSet} 组 · 下一组"
                }
                Button(
                    onClick = onCompleteFreeRepsSet,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = atmosphere.accent,
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = completeLabel,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            // Large +/- rep adjustment card during REST in REPS mode
            if (snapshot.isRepsMode && runtimeState.effectivePhase == TimerPhase.REST && runtimeState.completedSets > 0) {
                val setNum = runtimeState.completedSets
                val recordedReps = runtimeState.completedRepsBySet[setNum] ?: snapshot.targetReps
                val hasCustom = runtimeState.completedRepsBySet.containsKey(setNum)
                RestRepAdjustCard(
                    setNumber = setNum,
                    recordedReps = recordedReps,
                    targetReps = snapshot.targetReps,
                    confirmed = hasCustom,
                    accent = atmosphere.accent,
                    onDecrement = { onAdjustSetReps(setNum, -1) },
                    onIncrement = { onAdjustSetReps(setNum, 1) },
                    onConfirmCurrent = { onAdjustSetReps(setNum, 0) },
                )
            }

            // Soft white next-up pill
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
            ) {
                Text(
                    text = TimerEngineMath.nextPhaseLabel(runtimeState),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Bottom sleek tactile circular controls
        if (runtimeState.phase.isRunning) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleControlAction(
                    icon = Icons.Default.Replay,
                    label = "重置",
                    circleSize = 58.dp,
                    containerColor = MaterialTheme.colorScheme.surface,
                    iconTint = MaterialTheme.colorScheme.onSurface,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    shadowColor = Color(0x18B88D5E),
                    onClick = onRequestReset,
                )
                CircleControlAction(
                    icon = Icons.Default.Pause,
                    label = "暂停",
                    circleSize = 76.dp,
                    containerColor = atmosphere.accent,
                    iconTint = Color.White,
                    labelColor = MaterialTheme.colorScheme.onBackground,
                    shadowColor = atmosphere.accent.copy(alpha = 0.45f),
                    onClick = onPause,
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleControlAction(
                    icon = Icons.Default.Replay,
                    label = "重新开始",
                    circleSize = 56.dp,
                    containerColor = MaterialTheme.colorScheme.surface,
                    iconTint = MaterialTheme.colorScheme.onSurface,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    shadowColor = Color(0x18B88D5E),
                    onClick = onRequestReset,
                )
                CircleControlAction(
                    icon = Icons.Default.PlayArrow,
                    label = "继续",
                    circleSize = 76.dp,
                    containerColor = BrandColors.Orange,
                    iconTint = Color.White,
                    labelColor = MaterialTheme.colorScheme.onBackground,
                    shadowColor = BrandColors.Orange.copy(alpha = 0.45f),
                    onClick = onResume,
                )
                CircleControlAction(
                    icon = Icons.Default.Stop,
                    label = "结束",
                    circleSize = 56.dp,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    iconTint = MaterialTheme.colorScheme.error,
                    labelColor = MaterialTheme.colorScheme.error,
                    shadowColor = Color(0x14D93829),
                    onClick = onRequestFinishEarly,
                )
            }
        }
    }
}

@Composable
private fun CircleControlAction(
    icon: ImageVector,
    label: String,
    circleSize: Dp,
    containerColor: Color,
    iconTint: Color,
    labelColor: Color,
    shadowColor: Color,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(circleSize)
                .shadow(
                    elevation = 8.dp,
                    shape = CircleShape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor,
                )
                .clip(CircleShape)
                .background(containerColor)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(circleSize * 0.44f),
            )
        }
        Text(
            text = label,
            color = labelColor,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
        )
    }
}

@Composable
private fun FinishedContent(
    presetName: String,
    completedSets: Int,
    totalWorkSec: Long,
    totalRestSec: Long,
    totalDurationSec: Long,
    atmosphere: PhaseAtmosphere,
    onRestart: () -> Unit,
    onBackToList: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(Modifier.height(20.dp))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .shadow(
                        elevation = 10.dp,
                        shape = CircleShape,
                        ambientColor = atmosphere.accent.copy(alpha = 0.28f),
                        spotColor = atmosphere.accent.copy(alpha = 0.4f),
                    )
                    .clip(CircleShape)
                    .background(atmosphere.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "全部完成",
                    tint = Color.White,
                    modifier = Modifier.size(40.dp),
                )
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = "全部完成",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = presetName,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleMedium,
            )

            Spacer(Modifier.height(10.dp))
            TickCard(
                cornerRadius = 24.dp,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
            ) {
                SummaryMetricRow("完成组数", "$completedSets/$completedSets 组", highlight = true, accent = atmosphere.accent)
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                SummaryMetricRow("动作总时长", TimerEngineMath.formatClock(totalWorkSec))
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                SummaryMetricRow("休息总时长", TimerEngineMath.formatClock(totalRestSec))
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                SummaryMetricRow("总计时时长", TimerEngineMath.formatClock(totalDurationSec))
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = onRestart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(27.dp),
            ) {
                Text("再来一次", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(25.dp))
                    .clickable(onClick = onBackToList),
                shape = RoundedCornerShape(25.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "返回列表",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricRow(
    label: String,
    value: String,
    highlight: Boolean = false,
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = value,
            color = if (highlight) accent else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

private fun presetFromSnapshot(snapshot: TimerRunSnapshot): TimerPreset = TimerPreset(
    id = snapshot.presetId,
    name = snapshot.presetName,
    prepareSec = snapshot.prepareSec,
    workSec = snapshot.workSec,
    restSec = snapshot.restSec,
    sets = snapshot.sets,
    soundEnabled = snapshot.soundEnabled,
    vibrationEnabled = snapshot.vibrationEnabled,
    countdownEnabled = snapshot.countdownEnabled,
    keepScreenOn = snapshot.keepScreenOn,
    taskType = snapshot.taskType,
    exerciseMode = snapshot.exerciseMode,
    targetReps = snapshot.targetReps,
    tempoConfig = snapshot.tempoConfig,
    tempoCueMode = snapshot.tempoCueMode,
    progressionStep = snapshot.progressionStep,
    maxTargetValue = snapshot.maxTargetValue,
    tempoEnabled = snapshot.tempoEnabled,
    workLabel = snapshot.workLabel,
    restLabel = snapshot.restLabel,
    cooldownSec = snapshot.cooldownSec,
    voiceAnnounceEnabled = snapshot.voiceAnnounceEnabled,
)

@Composable
private fun RestRepAdjustCard(
    setNumber: Int,
    recordedReps: Int,
    targetReps: Int,
    confirmed: Boolean,
    accent: Color,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onConfirmCurrent: () -> Unit,
) {
    TickCard(
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "第 $setNumber 组实际完成（目标 $targetReps 次）",
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onConfirmCurrent),
                shape = CircleShape,
                color = if (confirmed) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Text(
                    text = if (confirmed) "已记录" else "确认",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                    color = if (confirmed) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .clickable(enabled = recordedReps > 0, onClick = onDecrement),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = "减少本组次数",
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            Text(
                text = "$recordedReps 次",
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Surface(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .clickable(enabled = recordedReps < 200, onClick = onIncrement),
                shape = CircleShape,
                color = accent,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "增加本组次数",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkoutFinishedContent(
    snapshot: TimerRunSnapshot,
    basePreset: TimerPreset,
    completedRepsBySet: Map<Int, Int>,
    displayTotalDurationSec: Long,
    linkedEnabledAlarms: List<PeriodicAlarm>,
    atmosphere: PhaseAtmosphere,
    onAdjustSetReps: (Int, Int) -> Unit,
    onApplyFeedback: (TimerPreset, List<Long>, WorkoutFeedback, Int?, String) -> Unit,
    onRestart: () -> Unit,
    onBackToList: (Int?) -> Unit,
) {
    val suggestedFeedback = remember(snapshot.targetReps, snapshot.sets, completedRepsBySet) {
        if (snapshot.isRepsMode) {
            WorkoutProgressionEngine.suggestFeedbackFromReps(snapshot.targetReps, snapshot.sets, completedRepsBySet)
        } else {
            null
        }
    }
    var selectedFeedback by remember { mutableStateOf<WorkoutFeedback?>(suggestedFeedback) }
    var postponeEnabled by remember { mutableStateOf(true) }

    val preview = remember(basePreset, selectedFeedback, completedRepsBySet) {
        selectedFeedback?.let {
            WorkoutProgressionEngine.computeProgression(basePreset, it, completedRepsBySet)
        }
    }

    val totalTargetReps = snapshot.sets * snapshot.targetReps
    val totalActualReps = if (snapshot.isRepsMode) {
        (1..snapshot.sets).sumOf { completedRepsBySet[it] ?: snapshot.targetReps }
    } else {
        0
    }
    val lastSetNumber = snapshot.sets
    val lastSetReps = completedRepsBySet[lastSetNumber] ?: snapshot.targetReps

    val zone = remember { ZoneId.systemDefault() }
    val nowInstant = remember { Instant.now() }
    val refYear = remember { LocalDate.now(zone).year }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .size(66.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = CircleShape,
                    ambientColor = atmosphere.accent.copy(alpha = 0.28f),
                    spotColor = atmosphere.accent.copy(alpha = 0.4f),
                )
                .clip(CircleShape)
                .background(atmosphere.accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "训练完成",
                tint = Color.White,
                modifier = Modifier.size(34.dp),
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "训练完成",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = "${snapshot.presetName} · ${WorkoutProgressionEngine.formatTargetSummary(basePreset)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
            )
        }

        // Compact stats card (+ final set rep adjuster for REPS mode)
        TickCard(
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        ) {
            SummaryMetricRow("完成组数", "${snapshot.sets}/${snapshot.sets} 组", highlight = true, accent = atmosphere.accent)
            if (snapshot.isRepsMode) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                SummaryMetricRow("实际总次数", "$totalActualReps / $totalTargetReps 次")
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("微调最后一组（第 $lastSetNumber 组）", style = MaterialTheme.typography.bodyMedium)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable(enabled = lastSetReps > 0) { onAdjustSetReps(lastSetNumber, -1) },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Remove, contentDescription = "减少", modifier = Modifier.size(20.dp))
                            }
                        }
                        Text(
                            text = "$lastSetReps 次",
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        )
                        Surface(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable(enabled = lastSetReps < 200) { onAdjustSetReps(lastSetNumber, 1) },
                            shape = CircleShape,
                            color = ModeColors.TempoElectricBlue,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Add, contentDescription = "增加", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            SummaryMetricRow("总计时时长", TimerEngineMath.formatClock(displayTotalDurationSec))
        }

        // 3-tier RM subjective feedback cards
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "本次体感如何？（自动调节下次目标）",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            WorkoutFeedback.entries.forEach { tier ->
                val selected = selectedFeedback == tier
                val tierColor = when (tier) {
                    WorkoutFeedback.EASY -> Color(0xFF16A34A)
                    WorkoutFeedback.JUST_RIGHT -> ModeColors.TempoElectricBlue
                    WorkoutFeedback.HARD -> BrandColors.Orange
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { selectedFeedback = tier },
                    shape = RoundedCornerShape(18.dp),
                    color = if (selected) tierColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = tier.label,
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                                    color = if (selected) tierColor else MaterialTheme.colorScheme.onSurface,
                                )
                                if (suggestedFeedback == tier) {
                                    Surface(
                                        shape = CircleShape,
                                        color = tierColor.copy(alpha = 0.16f),
                                    ) {
                                        Text(
                                            text = "推荐",
                                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                                            color = tierColor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = tier.subtitle,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(tierColor),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "已选择",
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live progression preview + cap hint + postpone alarm toggle
        preview?.let { p ->
            TickCard(
                cornerRadius = 20.dp,
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Text(
                    text = p.summaryText,
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                if (p.reachedCap && !p.capHintText.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = p.capHintText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = BrandColors.Orange,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (p.recommendPostponeAlarm && linkedEnabledAlarms.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "关联闹钟顺延 1 天",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val alarmPreview = linkedEnabledAlarms.joinToString("；") { alarm ->
                                val nextDate = AlarmScheduleCalculator.computeNextOccurrence(
                                    alarm.startDate, alarm.alarmTime, alarm.intervalDays, nowInstant, zone,
                                ).toLocalDate()
                                val postponed = nextDate.plusDays(1)
                                "${alarm.name}（${AlarmScheduleCalculator.formatShortDate(nextDate, refYear)} → ${AlarmScheduleCalculator.formatShortDate(postponed, refYear)}）"
                            }
                            Text(
                                text = alarmPreview,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        TickSwitch(
                            checked = postponeEnabled,
                            onCheckedChange = { postponeEnabled = it },
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = {
                    val activePreview = preview ?: return@Button
                    val alarmIds = if (activePreview.recommendPostponeAlarm && postponeEnabled) {
                        linkedEnabledAlarms.map { it.id }
                    } else {
                        emptyList()
                    }
                    val message = buildString {
                        append(activePreview.summaryText)
                        if (alarmIds.isNotEmpty()) append(" · 关联闹钟已顺延 1 天")
                    }
                    onApplyFeedback(
                        activePreview.updatedPreset,
                        alarmIds,
                        activePreview.feedback,
                        if (snapshot.isRepsMode) totalActualReps else null,
                        message,
                    )
                },
                enabled = preview != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(27.dp),
            ) {
                Text("确认并更新参数", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(onClick = onRestart),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("再来一次", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable {
                            onBackToList(if (snapshot.isRepsMode) totalActualReps else null)
                        },
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "跳过调整返回",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
