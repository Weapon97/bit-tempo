package com.bittempo.app.ui.timers

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.bittempo.app.domain.model.AudioFocusMode
import com.bittempo.app.domain.model.TimerPhase
import com.bittempo.app.domain.model.TimerRuntimeState
import com.bittempo.app.domain.timer.TimerEngineMath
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

    // Sync exact progress immediately when returning from background/lock screen
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onTickSync()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // PRD 4.8: keep screen on ONLY during foreground running phases; release on pause/finish/exit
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

    // Back button while running returns to list cleanly while keeping foreground timer alive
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
                Button(onClick = onNavigateBackToList) {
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
            .padding(horizontal = 24.dp, vertical = 20.dp),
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
                ) {
                    Text("重新开始")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        if (wasRunningBeforeReset) onResume()
                    }
                ) {
                    Text("取消")
                }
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
                ) {
                    Text("结束计时")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFinishConfirmDialog = false }) {
                    Text("取消")
                }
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
        // Top header
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = snapshot.presetName,
                color = fgColor.copy(alpha = 0.9f),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = setHeader,
                color = fgColor.copy(alpha = 0.85f),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 20.sp,
                    fontFeatureSettings = "tnum",
                ),
            )
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = fgColor.copy(alpha = 0.14f),
            ) {
                Text(
                    text = phaseTitle,
                    color = fgColor,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                )
            }
            if (isVisualOnly) {
                Text(
                    text = "纯视觉计时（声音与震动已关闭）",
                    color = fgColor.copy(alpha = 0.78f),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        // Center massive countdown + progress
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            val clockFontSize = if (clockText.length > 5) 68.sp else 92.sp
            Text(
                text = clockText,
                color = fgColor,
                fontSize = clockFontSize,
                fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
                textAlign = TextAlign.Center,
            )

            // Progress dots for <= 12 sets, progress bar for large set counts
            if (snapshot.sets <= 12) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (setIdx in 1..snapshot.sets) {
                        val filled = when {
                            setIdx <= runtimeState.completedSets -> 1f
                            setIdx == runtimeState.currentSet && runtimeState.effectivePhase == TimerPhase.WORK -> 0.85f
                            else -> 0.28f
                        }
                        val dotSize = if (setIdx == runtimeState.currentSet && runtimeState.effectivePhase == TimerPhase.WORK) 14.dp else 11.dp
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
                        .fillMaxWidth(0.75f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = fgColor,
                    trackColor = fgColor.copy(alpha = 0.25f),
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = TimerEngineMath.nextPhaseLabel(runtimeState),
                    color = fgColor.copy(alpha = 0.92f),
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "总剩余 $totalRemText",
                    color = fgColor.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 17.sp,
                        fontFeatureSettings = "tnum",
                    ),
                )
            }
        }

        // Bottom wide touch controls
        if (runtimeState.phase.isRunning) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                OutlinedButton(
                    onClick = onRequestReset,
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = fgColor),
                ) {
                    Text("重置", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onPause,
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = fgColor,
                        contentColor = if (fgColor == Color.White) Color(0xFF0F172A) else Color.White,
                    ),
                ) {
                    Text("暂停", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            // Paused controls: Continue, Restart, End
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onResume,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PhaseColors.WorkBg,
                        contentColor = Color.White,
                    ),
                ) {
                    Text("继续", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    OutlinedButton(
                        onClick = onRequestReset,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    ) {
                        Text("重新开始", fontSize = 16.sp)
                    }
                    OutlinedButton(
                        onClick = onRequestFinishEarly,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFCA5A5)),
                    ) {
                        Text("结束计时", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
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
                fontSize = 40.sp,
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
                shape = RoundedCornerShape(20.dp),
                color = Color.White.copy(alpha = 0.14f),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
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
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = onRestart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = PhaseColors.FinishedBg,
                ),
            ) {
                Text("再来一次", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onBackToList,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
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
