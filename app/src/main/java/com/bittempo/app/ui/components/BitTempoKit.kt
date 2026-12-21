package com.bittempo.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bittempo.app.domain.model.BottomTab
import com.bittempo.app.domain.model.TaskType
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.ui.theme.BrandColors
import com.bittempo.app.ui.theme.ModeColors
import com.bittempo.app.ui.theme.PhaseColors
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import java.time.LocalTime

/**
 * TickTick-inspired borderless floating card with ultra-soft warm diffused shadow.
 */
@Composable
fun TickCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 5.dp,
                shape = shape,
                ambientColor = Color(0x16B88D5E),
                spotColor = Color(0x1AB88D5E),
            ),
        shape = shape,
        color = containerColor,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content,
        )
    }
}

/**
 * Sleek custom pill toggle replacing chunky Material 3 stock Switch.
 */
@Composable
fun TickSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
        animationSpec = tween(durationMillis = 180),
        label = "switchTrack",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 21.dp else 3.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "switchThumb",
    )

    Box(
        modifier = modifier
            .size(width = 46.dp, height = 26.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onCheckedChange(!checked) },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(20.dp)
                .shadow(2.dp, CircleShape, ambientColor = Color(0x28000000), spotColor = Color(0x30000000))
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

/**
 * Borderless warm capsule chip replacing boxy Material 3 FilterChip.
 */
@Composable
fun SoftPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = tween(150),
        label = "pillBg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
        animationSpec = tween(150),
        label = "pillFg",
    )

    Surface(
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = bg,
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp),
            maxLines = 1,
        )
    }
}

/**
 * TickTick-style bottom-right floating vibrant orange circular '+' button.
 */
@Composable
fun OrangeFab(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(58.dp)
            .shadow(
                elevation = 10.dp,
                shape = CircleShape,
                ambientColor = BrandColors.Orange.copy(alpha = 0.35f),
                spotColor = BrandColors.Orange.copy(alpha = 0.55f),
            )
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.Add,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(28.dp),
        )
    }
}

/**
 * Refined circular play button for timer preset cards.
 */
@Composable
fun CircularPlayButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(46.dp)
            .shadow(
                elevation = 6.dp,
                shape = CircleShape,
                ambientColor = BrandColors.Orange.copy(alpha = 0.3f),
                spotColor = BrandColors.Orange.copy(alpha = 0.45f),
            )
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.PlayArrow,
            contentDescription = "开始计时",
            tint = Color.White,
            modifier = Modifier.size(24.dp),
        )
    }
}

/**
 * Minimalist slim bottom bar (TickTick style: no bulky oval pill blob, crisp filled/outlined states).
 */
@Composable
fun SlimBottomBar(
    selectedTab: BottomTab,
    onSelect: (BottomTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BottomTab.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    val icon = when (tab) {
                        BottomTab.ALARMS -> if (selected) Icons.Filled.Alarm else Icons.Outlined.Alarm
                        BottomTab.TIMERS -> if (selected) Icons.Filled.Timer else Icons.Outlined.Timer
                        BottomTab.CALENDAR -> if (selected) Icons.Filled.CalendarMonth else Icons.Outlined.CalendarMonth
                        BottomTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
                    }
                    val tint by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(160),
                        label = "tabTint",
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelect(tab) },
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = tab.label,
                            tint = tint,
                            modifier = Modifier.size(23.dp),
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = tab.label,
                            color = tint,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Proportional visual rhythm bar for interval presets: shows prepare (yellow), work (green), rest (blue).
 */
@Composable
fun IntervalRhythmBar(
    preset: TimerPreset,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val workColor = if (preset.isWorkout) {
        if (isDark) ModeColors.WorkoutAccentDark else ModeColors.WorkoutAccentLight
    } else {
        if (isDark) ModeColors.LifeAccentDark else ModeColors.LifeAccentLight
    }
    val workWeight = if (preset.isFreeRepsMode) 18f else preset.effectiveWorkSec.toFloat().coerceAtLeast(4f)
    val segments = remember(preset.prepareSec, workWeight, preset.restSec, preset.cooldownSec, preset.sets, workColor) {
        val list = mutableListOf<Pair<Float, Color>>()
        if (preset.prepareSec > 0) {
            list.add(preset.prepareSec.toFloat().coerceAtLeast(3f) to PhaseColors.PrepareBg)
        }
        val visualSets = preset.sets.coerceAtMost(6)
        for (i in 1..visualSets) {
            list.add(workWeight to workColor)
            if (i < visualSets && preset.restSec > 0) {
                list.add(preset.restSec.toFloat().coerceAtLeast(4f) to PhaseColors.RestBg)
            }
        }
        if (preset.cooldownSec > 0) {
            list.add(preset.cooldownSec.toFloat().coerceAtLeast(4f) to PhaseColors.CooldownBg)
        }
        val total = list.sumOf { it.first.toDouble() }.toFloat().coerceAtLeast(1f)
        list.map { (weight, color) -> (weight / total).coerceAtLeast(0.04f) to color }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
    ) {
        segments.forEach { (weight, color) ->
            Box(
                modifier = Modifier
                    .weight(weight)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.85f)),
            )
        }
    }
}

@Composable
fun ModeFilterRow(
    selected: TaskType?,
    onSelect: (TaskType?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SoftPill(
            label = "全部",
            selected = selected == null,
            onClick = { onSelect(null) },
        )
        SoftPill(
            label = "生活",
            selected = selected == TaskType.LIFE,
            onClick = { onSelect(TaskType.LIFE) },
        )
        SoftPill(
            label = "运动",
            selected = selected == TaskType.WORKOUT,
            onClick = { onSelect(TaskType.WORKOUT) },
        )
    }
}

@Composable
fun TaskModeBadge(
    taskType: TaskType,
    extraLabel: String? = null,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val bgColor = when (taskType) {
        TaskType.LIFE -> if (isDark) ModeColors.LifeBadgeBgDark else ModeColors.LifeBadgeBgLight
        TaskType.WORKOUT -> if (isDark) ModeColors.WorkoutBadgeBgDark else ModeColors.WorkoutBadgeBgLight
    }
    val fgColor = when (taskType) {
        TaskType.LIFE -> if (isDark) ModeColors.LifeBadgeFgDark else ModeColors.LifeBadgeFgLight
        TaskType.WORKOUT -> if (isDark) ModeColors.WorkoutBadgeFgDark else ModeColors.WorkoutBadgeFgLight
    }
    val icon = when (taskType) {
        TaskType.LIFE -> Icons.Default.Schedule
        TaskType.WORKOUT -> Icons.Default.FitnessCenter
    }
    val text = if (extraLabel.isNullOrBlank()) taskType.label else "${taskType.label} · $extraLabel"

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = bgColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = text,
                color = fgColor,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
        }
    }
}

/**
 * Embedded TickTick/iOS-style snapping vertical time wheel picker (no ugly system clock dialog!).
 */
@Composable
fun InlineTimeWheelPicker(
    time: LocalTime,
    onTimeChange: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentTime by rememberUpdatedState(time)
    val currentCallback by rememberUpdatedState(onTimeChange)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(168.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Soft centered highlight band
        Box(
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .height(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)),
        )

        Row(
            modifier = Modifier.fillMaxWidth(0.76f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            NumberWheelColumn(
                range = 0..23,
                selectedValue = time.hour,
                onValueSelected = { newHour ->
                    if (newHour != currentTime.hour) {
                        currentCallback(LocalTime.of(newHour, currentTime.minute))
                    }
                },
                modifier = Modifier.weight(1f),
            )

            Text(
                text = ":",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 4.dp),
            )

            NumberWheelColumn(
                range = 0..59,
                selectedValue = time.minute,
                onValueSelected = { newMin ->
                    if (newMin != currentTime.minute) {
                        currentCallback(LocalTime.of(currentTime.hour, newMin))
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun NumberWheelColumn(
    range: IntRange,
    selectedValue: Int,
    onValueSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val values = remember(range) { range.toList() }
    val count = values.size
    // Repeat cyclically around a large middle anchor so users can wrap 23 -> 00 smoothly
    val totalItems = count * 400
    val middleBase = (totalItems / 2) - ((totalItems / 2) % count)
    val initialIndex = middleBase + (selectedValue - range.first).coerceIn(0, count - 1)

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val haptic = LocalHapticFeedback.current
    val currentOnSelected by rememberUpdatedState(onValueSelected)

    val centeredIndex by remember {
        derivedStateOf { listState.firstVisibleItemIndex }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .filter { !it }
            .collect {
                val value = values[listState.firstVisibleItemIndex % count]
                currentOnSelected(value)
            }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { idx ->
                val value = values[idx % count]
                if (value != selectedValue) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnSelected(value)
                }
            }
    }

    // Item height = 56.dp, container height = 168.dp -> top/bottom padding = 56.dp centers index 0 cleanly!
    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = 56.dp),
        modifier = modifier.height(168.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(totalItems) { index ->
            val value = values[index % count]
            val isSelected = index == centeredIndex
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = String.format("%02d", value),
                    fontSize = if (isSelected) 34.sp else 21.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier.alpha(if (isSelected) 1f else 0.42f),
                )
            }
        }
    }
}

/**
 * Smooth TickTick-Pomodoro-style circular countdown progress ring for TimerExecutionScreen.
 */
@Composable
fun CircularCountdownRing(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 10.dp,
    content: @Composable () -> Unit,
) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)

            // Soft translucent track
            drawArc(
                color = color.copy(alpha = 0.22f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            // Luminous active sweep arc
            if (clamped > 0.001f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * clamped,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        content()
    }
}
