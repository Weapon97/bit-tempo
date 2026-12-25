package com.bittempo.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bittempo.app.system.PermissionHealth
import com.bittempo.app.system.PermissionStatusChecker
import com.bittempo.app.system.RingingChannelStatus
import com.bittempo.app.ui.components.SectionLabel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmPermissionsSheet(
    health: PermissionHealth,
    afterSave: Boolean,
    onNotificationClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val xiaomi = PermissionStatusChecker.isXiaomi
    val oppoFamily = PermissionStatusChecker.isOppoFamily
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Row(Modifier.padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("闹钟权限与保障", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onDismiss) { Text("完成") }
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            val warning = health.alarmWarning
            val hint = if (health.fullScreenAccess == null) {
                "此系统没有单独的全屏提醒开关。请在「响铃通知」中检查锁屏显示和弹出提醒。"
            } else {
                "如果闹钟只响铃、不弹窗，请检查锁屏和悬浮通知。"
            }
            Text(
                text = (if (afterSave) "提醒已保存。" else "") + (warning ?: hint),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = if (warning != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SectionLabel("响铃与通知")
            health.exactAlarmAccess?.let { granted ->
                PermissionRow("精确闹钟", "允许在设定的时间响铃", granted) {
                    PermissionStatusChecker.openExactAlarmSettings(context)
                }
            }
            PermissionRow(
                "通知权限", "在通知中直接关闭或稍后提醒",
                granted = health.notificationsEnabled, onClick = onNotificationClick,
            )
            val channel = health.ringingChannel
            PermissionRow(
                title = "响铃通知",
                subtitle = when {
                    !health.notificationsEnabled -> "先开启通知权限，再检查弹出提醒"
                    channel == RingingChannelStatus.BLOCKED -> "开启「周期闹钟响铃」通知"
                    channel == RingingChannelStatus.HIDDEN_ON_LOCK_SCREEN -> "允许在锁屏上显示此类通知"
                    channel == RingingChannelStatus.LOW_IMPORTANCE -> "选择「提醒」或高优先级，允许弹出"
                    else -> "在「周期闹钟响铃」中允许锁屏通知和悬浮通知"
                },
                granted = when {
                    !health.notificationsEnabled || channel == RingingChannelStatus.UNKNOWN -> null
                    else -> channel == RingingChannelStatus.HIGH_IMPORTANCE
                },
            ) {
                if (channel == RingingChannelStatus.UNKNOWN || !health.notificationsEnabled) {
                    PermissionStatusChecker.openNotificationSettings(context)
                } else {
                    PermissionStatusChecker.openRingingChannel(context)
                }
            }
            health.fullScreenAccess?.let { granted ->
                PermissionRow("全屏提醒", "锁屏时显示可直接关闭的响铃页", granted) {
                    PermissionStatusChecker.openFullScreenIntentSettings(context)
                }
            }
            if (health.backgroundRestricted) {
                PermissionRow("后台运行", "在应用信息的电池设置中解除后台限制", false) {
                    PermissionStatusChecker.openAppDetails(context)
                }
            }

            SectionLabel(
                when {
                    xiaomi -> "小米 / Redmi · 需手动检查"
                    oppoFamily -> "OPPO / realme / 一加 · 需手动检查"
                    else -> "手机系统设置 · 如无对应选项可跳过"
                }
            )
            PermissionRow(
                "锁屏显示",
                when {
                    xiaomi -> "在权限管理中允许「锁屏显示」"
                    oppoFamily -> "在「周期闹钟响铃」中允许锁屏通知和横幅通知"
                    else -> "在通知设置中允许锁屏显示闹钟"
                },
            ) {
                when {
                    xiaomi -> PermissionStatusChecker.openManufacturerPermissions(context)
                    oppoFamily -> PermissionStatusChecker.openRingingChannel(context)
                    else -> PermissionStatusChecker.openNotificationSettings(context)
                }
            }
            PermissionRow(
                title = if (oppoFamily) "悬浮窗（息屏弹出保障）" else "后台弹出界面",
                subtitle = when {
                    xiaomi -> "在权限管理中允许「后台弹出界面」"
                    oppoFamily -> "ColorOS 会拦截第三方全屏通知，需开启悬浮窗才能息屏自动弹出响铃页"
                    else -> "如系统限制弹窗，请在应用权限中允许后台弹出"
                },
                granted = if (oppoFamily) health.canDrawOverlays else null,
            ) { PermissionStatusChecker.openManufacturerPermissions(context) }
            PermissionRow("后台自启动", "重启后不响铃时，在自启动管理中允许 BitTempo") {
                PermissionStatusChecker.openAutoStart(context)
            }
            PermissionRow(
                "电池优化", "提醒经常延迟时，可将 BitTempo 设为「不优化」",
                granted = if (health.ignoringBatteryOptimizations) true else null,
                enabledLabel = "不优化",
            ) { PermissionStatusChecker.openBatteryOptimizationSettings(context) }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean? = null,
    enabledLabel: String = "已开启",
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, fontSize = 13.sp, color = colors.onSurfaceVariant)
        }
        Text(
            when (granted) {
                true -> enabledLabel
                false -> "去开启"
                null -> "去检查"
            },
            style = MaterialTheme.typography.labelLarge,
            color = when (granted) {
                true -> colors.tertiary
                false -> colors.error
                null -> colors.primary
            },
        )
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = colors.onSurfaceVariant)
    }
    HorizontalDivider(Modifier.padding(start = 20.dp), thickness = 0.5.dp, color = colors.outlineVariant)
}
