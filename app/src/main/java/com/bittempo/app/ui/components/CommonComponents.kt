package com.bittempo.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bittempo.app.domain.model.TimerPhase
import com.bittempo.app.domain.model.TimerRuntimeState
import com.bittempo.app.domain.timer.TimerEngineMath
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ActiveTimerBanner(
    runtimeState: TimerRuntimeState,
    onReturnToTimer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snap = runtimeState.snapshot ?: return
    if (!runtimeState.phase.isActiveTask) return

    val phaseText = when (runtimeState.phase) {
        TimerPhase.PREPARE -> "准备中"
        TimerPhase.WORK -> "动作中"
        TimerPhase.REST -> "休息中"
        TimerPhase.PAUSED -> "已暂停"
        else -> ""
    }
    val clock = TimerEngineMath.formatClock(TimerEngineMath.displaySeconds(runtimeState.remainingMs).toLong())

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onReturnToTimer),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${snap.presetName} · $phaseText",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = "第 ${runtimeState.currentSet}/${snap.sets} 组 · 剩余 $clock · 点击返回",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                )
            }
        }
    }
}

@Composable
fun TimerConflictDialog(
    currentTaskName: String,
    newTaskName: String,
    onReturnCurrent: () -> Unit,
    onReplaceWithNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("当前已有计时任务") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("正在进行（或已暂停）：「$currentTaskName」")
                Text(
                    text = "首版同时仅支持运行一个计时任务。你可以返回当前计时，或结束旧任务并开始「$newTaskName」。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onReturnCurrent,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("返回当前计时")
                }
                OutlinedButton(
                    onClick = onReplaceWithNew,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text("结束并开始新的")
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("取消")
                }
            }
        },
    )
}

@Composable
fun RepeatingIconButton(
    onStep: () -> Unit,
    enabled: Boolean,
    contentDescription: String,
    isAdd: Boolean,
) {
    val currentStep by rememberUpdatedState(onStep)
    val currentEnabled by rememberUpdatedState(enabled)
    val scope = rememberCoroutineScope()

    Surface(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitFirstDown(requireUnconsumed = false)
                        if (!currentEnabled) continue
                        currentStep()
                        val job = scope.launch {
                            delay(420L)
                            var interval = 110L
                            while (currentEnabled) {
                                currentStep()
                                delay(interval)
                                interval = (interval - 10L).coerceAtLeast(45L)
                            }
                        }
                        waitForUpOrCancellation()
                        job.cancel()
                    }
                }
            },
        color = if (enabled) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(12.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isAdd) Icons.Default.Add else Icons.Default.Remove,
                contentDescription = contentDescription,
                tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
            )
        }
    }
}

@Composable
fun DurationPickerCard(
    title: String,
    subtitle: String,
    seconds: Int,
    minSec: Int,
    maxSec: Int,
    quickPresets: List<Int>,
    errorMessage: String? = null,
    onSecondsChange: (Int) -> Unit,
) {
    var showManualDialog by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val stepSize = if (seconds >= 300) 10 else if (seconds >= 60) 5 else 1
                RepeatingIconButton(
                    onStep = { onSecondsChange((seconds - stepSize).coerceAtLeast(minSec)) },
                    enabled = seconds > minSec,
                    contentDescription = "减少$title",
                    isAdd = false,
                )
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showManualDialog = true },
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = TimerEngineMath.formatClock(seconds.toLong()),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                    }
                }
                RepeatingIconButton(
                    onStep = { onSecondsChange((seconds + stepSize).coerceAtMost(maxSec)) },
                    enabled = seconds < maxSec,
                    contentDescription = "增加$title",
                    isAdd = true,
                )
            }

            if (errorMessage != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                quickPresets.forEach { preset ->
                    FilterChip(
                        selected = seconds == preset,
                        onClick = { onSecondsChange(preset.coerceIn(minSec, maxSec)) },
                        label = { Text(formatShortQuickChip(preset)) },
                    )
                }
            }
        }
    }

    if (showManualDialog) {
        HmsInputDialog(
            title = "设置$title",
            initialSeconds = seconds,
            minSec = minSec,
            maxSec = maxSec,
            onConfirm = { newSec ->
                onSecondsChange(newSec)
                showManualDialog = false
            },
            onDismiss = { showManualDialog = false },
        )
    }
}

private fun formatShortQuickChip(sec: Int): String = when {
    sec == 0 -> "0 秒"
    sec < 60 -> "${sec} 秒"
    sec % 60 == 0 -> "${sec / 60} 分钟"
    else -> TimerEngineMath.formatClock(sec.toLong())
}

@Composable
fun HmsInputDialog(
    title: String,
    initialSeconds: Int,
    minSec: Int,
    maxSec: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var hoursText by remember { mutableStateOf((initialSeconds / 3600).toString()) }
    var minutesText by remember { mutableStateOf(((initialSeconds % 3600) / 60).toString()) }
    var secondsText by remember { mutableStateOf((initialSeconds % 60).toString()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { hoursText = it.filter(Char::isDigit).take(2); validationError = null },
                        label = { Text("时") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { minutesText = it.filter(Char::isDigit).take(2); validationError = null },
                        label = { Text("分") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = secondsText,
                        onValueChange = { secondsText = it.filter(Char::isDigit).take(2); validationError = null },
                        label = { Text("秒") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val h = hoursText.toIntOrNull() ?: 0
                    val m = minutesText.toIntOrNull() ?: 0
                    val s = secondsText.toIntOrNull() ?: 0
                    val total = h * 3600 + m * 60 + s
                    if (total < minSec || total > maxSec) {
                        validationError = "请输入 ${TimerEngineMath.formatDurationChinese(minSec.toLong())} 到 ${TimerEngineMath.formatDurationChinese(maxSec.toLong())} 之间的时长"
                    } else {
                        onConfirm(total)
                    }
                }
            ) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
