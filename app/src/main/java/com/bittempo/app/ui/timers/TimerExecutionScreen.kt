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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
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
import com.bittempo.app.domain.model.AudioFocusMode
import com.bittempo.app.domain.model.TimerPhase
import com.bittempo.app.domain.model.TimerRuntimeState
import com.bittempo.app.domain.timer.TimerEngineMath
import com.bittempo.app.ui.components.CircularCountdownRing
import com.bittempo.app.ui.components.TickCard
import com.bittempo.app.ui.theme.BrandColors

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
        } else {
            ActiveExecutionContent(
                runtimeState = runtimeState,
                atmosphere = atmosphere,
                isVisualOnly = isVisualOnly,
                onMinimize = onNavigateBackToList,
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
    atmosphere: PhaseAtmosphere,
    isVisualOnly: Boolean,
    onMinimize: () -> Unit,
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
