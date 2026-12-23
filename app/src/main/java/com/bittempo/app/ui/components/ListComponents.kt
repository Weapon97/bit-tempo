package com.bittempo.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bittempo.app.domain.model.TaskType
import kotlin.math.roundToInt

@Composable
fun ListHeader(
    title: String,
    subtitle: String?,
    showFilter: Boolean,
    selected: TaskType?,
    onSelect: (TaskType?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (showFilter || selected != null) {
            Box {
                if (selected == null) {
                    IconButton(onClick = { expanded = true }) {
                        Icon(Icons.Default.FilterList, "筛选", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    TextButton(onClick = { expanded = true }) {
                        Text(selected.label)
                        Icon(Icons.Default.FilterList, "筛选", Modifier.padding(start = 4.dp).size(18.dp))
                    }
                }
                DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                    for (mode in listOf(null, TaskType.LIFE, TaskType.WORKOUT)) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    mode?.label ?: "全部",
                                    color = if (mode == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                            },
                            onClick = { expanded = false; onSelect(mode) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun EmptyListHint(icon: ImageVector, text: String, action: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.outline)
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onClick) { Text(action) }
    }
}

@Composable
fun EditorRow(label: String, value: String, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(
            value, Modifier.weight(1f), textAlign = TextAlign.End, maxLines = 2,
            overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
        )
        Icon(Icons.Default.ChevronRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.outline)
    }
    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
}

/** A swipe only reveals buttons; even a full swipe never deletes an item. */
@Composable
fun SwipeActions(
    onDelete: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val width = if (secondaryLabel == null) 72.dp else 144.dp
    var fraction by remember(secondaryLabel) { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val progress by animateFloatAsState(fraction, tween(if (dragging) 0 else 160), label = "reveal")
    Box(
        Modifier.fillMaxWidth().clipToBounds().pointerInput(width, secondaryLabel) {
            val distance = width.toPx()
            detectHorizontalDragGestures(
                onDragStart = { dragging = true },
                onDragEnd = { dragging = false; fraction = if (fraction > 0.4f) 1f else 0f },
                onDragCancel = { dragging = false; fraction = 0f },
            ) { change, delta ->
                change.consume()
                fraction = (fraction - delta / distance).coerceIn(0f, 1f)
            }
        },
    ) {
        if (progress > 0f) {
            Row(Modifier.matchParentSize(), horizontalArrangement = Arrangement.End) {
                val action = Modifier.width(72.dp).fillMaxHeight()
                if (secondaryLabel != null) {
                    Box(
                        action.background(MaterialTheme.colorScheme.primaryContainer)
                            .clickable { fraction = 0f; onSecondary() },
                        contentAlignment = Alignment.Center,
                    ) { Text(secondaryLabel, color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 14.sp) }
                }
                Box(
                    action.background(MaterialTheme.colorScheme.error).clickable { fraction = 0f; onDelete() },
                    contentAlignment = Alignment.Center,
                ) { Text("删除", color = MaterialTheme.colorScheme.onError, fontSize = 14.sp) }
            }
        }
        Box(
            Modifier.offset { IntOffset((-width.toPx() * progress).roundToInt(), 0) }
                .background(MaterialTheme.colorScheme.background),
        ) {
            content()
            if (fraction == 1f) {
                Box(Modifier.matchParentSize().clickable { fraction = 0f })
            }
        }
    }
}
