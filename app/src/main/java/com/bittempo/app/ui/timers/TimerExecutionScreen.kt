package com.bittempo.app.ui.timers

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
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
import com.bittempo.app.domain.model.AudioFocusMode
import com.bittempo.app.domain.model.TimerPhase
import com.bittempo.app.domain.model.TimerRuntimeState
import com.bittempo.app.domain.timer.TimerEngineMath
import com.bittempo.app.ui.components.CircularCountdownRing
import com.bittempo.app.ui.theme.PhaseColors

@Composable
fun TimerExecutionScreen(
    runtimeState: TimerRuntimeState,
    audioFocusMode: AudioFocusMode,
    onTickSync: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onResetConfirm: () -> Unit,
    onStopAndExit: () -> Unit,
    onRestartFinished: () -> Unit,
    onNavigateBackToList: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val snapshot = runtimeState.snapshot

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
        if (runtimeState.phase == TimerPhase.FINISHED || runtimeState.phase == TimerPhase.IDLE) {
            onStopAndExit()
        } else {
            onNavigateBackToList()
        }
    }

    if (snapshot == null || runtimeState.phase == TimerPhase.IDLE) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PhaseColors.PausedBg)
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("当前没有进行中的计时任务", color = Color.White, style = MaterialTheme.typography.titleLarge)
                Button(onClick = onNavigateBackToList, shape = RoundedCornerShape(24.dp)) {
                    Text("返回列表")
                }
            }
        }
        return
    }

    val targetBg = when (runtimeState.phase) {
        TimerPhase.PREPARE -> PhaseColors.PrepareBg
        TimerPhase.WORK -> PhaseColors.WorkBg
        TimerPhase.REST -> PhaseColors.RestBg
        TimerPhase.PAUSED -> PhaseColors.PausedBg
        TimerPhase.FINISHED -> PhaseColors.FinishedBg
        TimerPhase.IDLE -> PhaseColors.PausedBg
    }
    val fgColor = when (runtimeState.phase) {
        TimerPhase.PREPARE -> PhaseColors.PrepareFg
        else -> Color.White
    }
    val bgColor by animateColorAsState(targetValue = targetBg, label = "phaseBg")

    val isVisualOnly = audioFocusMode == AudioFocusMode.SILENT ||
        (!snapshot.soundEnabled && !snapshot.vibrationEnabled) ||
        (audioFocusMode == AudioFocusMode.VIBRATE_ONLY && !snapshot.vibrationEnabled)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 22.dp),
    ) {
        if (runtimeState.phase == TimerPhase.FINISHED) {
            FinishedContent(
                presetName = snapshot.presetName,
                completedSets = snapshot.sets,
                totalWorkSec = snapshot.totalWorkSec,
                totalRestSec = snapshot.totalRestSec,
                totalDurationSec = snapshot.totalDurationSec,
                onRestart = onRestartFinished,
                onBackToList = onStopAndExit,
            )
        } else {
            ActiveExecutionContent(
                runtimeState = runtimeState,
                fgColor = fgColor,
                isVisualOnly = isVisualOnly,
                onPause = onPause,
                onResume = onResume,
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
    fgColor: Color,
    isVisualOnly: Boolean,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRequestReset: () -> Unit,
    onRequestFinishEarly: () -> Unit,
) {
    val snapshot = runtimeState.snapshot ?: return
    val displaySec = TimerEngineMath.displaySeconds(runtimeState.remainingMs).toLong()
    val clockText = TimerEngineMath.formatClock(displaySec)
    val totalRemSec = TimerEngineMath.displaySeconds(TimerEngineMath.totalRemainingMs(runtimeState)).toLong()
    val totalRemText = TimerEngineMath.formatClock(totalRemSec)

    val phaseProgress = if (runtimeState.phaseDurationMs > 0L) {
        (runtimeState.remainingMs.toFloat() / runtimeState.phaseDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val phaseTitle = when (runtimeState.phase) {
        TimerPhase.PREPARE -> "准备"
        TimerPhase.WORK -> "动作"
        TimerPhase.REST -> "休息"
        TimerPhase.PAUSED -> {
            val orig = when (runtimeState.pausedFromPhase) {
                TimerPhase.PREPARE -> "准备"
                TimerPhase.WORK -> "动作"
                TimerPhase.REST -> "休息"
                else -> ""
            }
            "已暂停 · $orig"
        }
        else -> ""
    }

    val setHeader = when (runtimeState.effectivePhase) {
        TimerPhase.PREPARE -> "共 ${snapshot.sets} 组"
        TimerPhase.REST -> "已完成 ${runtimeState.completedSets}/${snapshot.sets} 组"
        else -> "第 ${runtimeState.currentSet}/${snapshot.sets} 组"
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Top minimal header
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = snapshot.presetName,
                color = fgColor.copy(alpha = 0.92f),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = setHeader,
                color = fgColor.copy(alpha = 0.78f),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontFeatureSettings = "tnum",
                ),
            )
            if (isVisualOnly) {
                Surface(
                    shape = CircleShape,
                    color = fgColor.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = "纯视觉计时",
                        color = fgColor.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
        }

        // Center TickTick-Focus-style luminous countdown ring
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            CircularCountdownRing(
                progress = phaseProgress,
                color = fgColor,
                strokeWidth = 10.dp,
                modifier = Modifier.size(276.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = phaseTitle,
                        color = fgColor.copy(alpha = 0.82f),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    val clockFontSize = if (clockText.length > 5) 50.sp else 70.sp
                    Text(
                        text = clockText,
                        color = fgColor,
                        fontSize = clockFontSize,
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "总剩余 $totalRemText",
                        color = fgColor.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }

            // Set progress indicator
            if (snapshot.sets <= 12) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (setIdx in 1..snapshot.sets) {
                        val filled = when {
                            setIdx <= runtimeState.completedSets -> 1f
                            setIdx == runtimeState.currentSet && runtimeState.effectivePhase == TimerPhase.WORK -> 0.85f
                            else -> 0.25f
                        }
                        val dotSize = if (setIdx == runtimeState.currentSet && runtimeState.effectivePhase == TimerPhase.WORK) 12.dp else 9.dp
                        Box(
                            modifier = Modifier
                                .size(dotSize)
                                .clip(CircleShape)
                                .background(fgColor.copy(alpha = filled)),
                        )
                    }
                }
            } else {
                val progress = (runtimeState.completedSets.toFloat() / snapshot.sets.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth(0.7f)
                        .height(6.dp)
                        .clip(CircleShape),
                    color = fgColor,
                    trackColor = fgColor.copy(alpha = 0.24f),
                )
            }

            Text(
                text = TimerEngineMath.nextPhaseLabel(runtimeState),
                color = fgColor.copy(alpha = 0.9f),
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                textAlign = TextAlign.Center,
            )
        }

        // Bottom sleek tactile circular controls (TickTick Pomodoro feel)
        if (runtimeState.phase.isRunning) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleControlAction(
                    icon = Icons.Default.Replay,
                    label = "重置",
                    circleSize = 58.dp,
                    containerColor = fgColor.copy(alpha = 0.16f),
                    iconTint = fgColor,
                    labelColor = fgColor.copy(alpha = 0.85f),
                    onClick = onRequestReset,
                )
                CircleControlAction(
                    icon = Icons.Default.Pause,
                    label = "暂停",
                    circleSize = 76.dp,
                    containerColor = fgColor,
                    iconTint = if (fgColor == Color.White) Color(0xFF1F2937) else Color.White,
                    labelColor = fgColor,
                    onClick = onPause,
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleControlAction(
                    icon = Icons.Default.Replay,
                    label = "重新开始",
                    circleSize = 56.dp,
                    containerColor = Color.White.copy(alpha = 0.16f),
                    iconTint = Color.White,
                    labelColor = Color.White.copy(alpha = 0.85f),
                    onClick = onRequestReset,
                )
                CircleControlAction(
                    icon = Icons.Default.PlayArrow,
                    label = "继续",
                    circleSize = 76.dp,
                    containerColor = PhaseColors.WorkBg,
                    iconTint = Color.White,
                    labelColor = Color.White,
                    onClick = onResume,
                )
                CircleControlAction(
                    icon = Icons.Default.Stop,
                    label = "结束",
                    circleSize = 56.dp,
                    containerColor = Color(0xFFEF4444).copy(alpha = 0.25f),
                    iconTint = Color(0xFFFCA5A5),
                    labelColor = Color(0xFFFCA5A5),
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
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(circleSize)
                .clip(CircleShape)
                .background(containerColor)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(circleSize * 0.45f),
            )
        }
        Text(
            text = label,
            color = labelColor,
            style = MaterialTheme.typography.labelLarge,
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
    onRestart: () -> Unit,
    onBackToList: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(Modifier.height(16.dp))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "全部完成",
                color = Color.White,
                fontSize = 38.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = presetName,
                color = Color.White.copy(alpha = 0.88f),
                style = MaterialTheme.typography.titleLarge,
            )

            Spacer(Modifier.height(8.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = Color.White.copy(alpha = 0.14f),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SummaryMetricRow("完成组数", "$completedSets/$completedSets 组")
                    SummaryMetricRow("动作总时长", TimerEngineMath.formatClock(totalWorkSec))
                    SummaryMetricRow("休息总时长", TimerEngineMath.formatClock(totalRestSec))
                    SummaryMetricRow("总计时时长", TimerEngineMath.formatClock(totalDurationSec))
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = onRestart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(27.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = PhaseColors.FinishedBg,
                ),
            ) {
                Text("再来一次", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onBackToList,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(25.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            ) {
                Text("返回列表", fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun SummaryMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.85f),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = value,
            color = Color.White,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}
