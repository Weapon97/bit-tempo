package com.bittempo.app.ui.settings

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bittempo.app.BuildConfig
import com.bittempo.app.R
import com.bittempo.app.data.prefs.AppSettings
import com.bittempo.app.domain.model.AudioFocusMode
import com.bittempo.app.domain.model.ThemeMode
import com.bittempo.app.system.PermissionHealth
import com.bittempo.app.system.PermissionStatusChecker
import com.bittempo.app.ui.alarms.resolveRingtoneTitle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    permissionHealth: PermissionHealth,
    onThemeModeChange: (ThemeMode) -> Unit,
    onUse24HourChange: (Boolean) -> Unit,
    onDefaultRingtoneChange: (String?) -> Unit,
    onDefaultAlarmVibrationChange: (Boolean) -> Unit,
    onDefaultSnoozeMinutesChange: (Int) -> Unit,
    onAlarmAutoStopMinutesChange: (Int) -> Unit,
    onDefaultPrepareSecChange: (Int) -> Unit,
    onDefaultTimerSoundChange: (Boolean) -> Unit,
    onDefaultTimerCountdownChange: (Boolean) -> Unit,
    onDefaultTimerVibrationChange: (Boolean) -> Unit,
    onDefaultKeepScreenOnChange: (Boolean) -> Unit,
    onAudioFocusModeChange: (AudioFocusMode) -> Unit,
) {
    val context = LocalContext.current
    var showThemeDialog by remember { mutableStateOf(false) }
    var showAutoStopDialog by remember { mutableStateOf(false) }
    var showPrepareDialog by remember { mutableStateOf(false) }
    var showAudioFocusDialog by remember { mutableStateOf(false) }

    val ringtoneLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            onDefaultRingtoneChange(uri?.toString())
        }
    }

    val ringtoneTitle = remember(settings.defaultRingtoneUri) {
        resolveRingtoneTitle(context, settings.defaultRingtoneUri)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                title = { Text("设置", fontWeight = FontWeight.Bold) },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. General
            SettingsGroupCard("通用") {
                ClickableSettingRow(
                    title = "外观主题",
                    value = settings.themeMode.label,
                    onClick = { showThemeDialog = true },
                )
                HorizontalDivider()
                SwitchSettingRow(
                    title = "使用 24 小时制",
                    subtitle = "关闭后按上午/下午 12 小时制显示",
                    checked = settings.use24Hour,
                    onCheckedChange = onUse24HourChange,
                )
                HorizontalDivider()
                StaticSettingRow(
                    title = "启动页面",
                    subtitle = "默认记住上次使用的一级页面（首次启动进入周期闹钟）",
                )
            }

            // 2. Alarm defaults
            SettingsGroupCard("周期闹钟默认配置（仅影响新建闹钟）") {
                ClickableSettingRow(
                    title = "默认闹钟铃声",
                    value = ringtoneTitle,
                    onClick = {
                        val existingUri = settings.defaultRingtoneUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "选择默认闹钟铃声")
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
                        }
                        runCatching { ringtoneLauncher.launch(intent) }
                    },
                )
                HorizontalDivider()
                SwitchSettingRow(
                    title = "默认开启震动",
                    subtitle = "新建周期闹钟时默认开启震动",
                    checked = settings.defaultAlarmVibration,
                    onCheckedChange = onDefaultAlarmVibrationChange,
                )
                HorizontalDivider()
                SwitchSettingRow(
                    title = "默认开启稍后提醒（10 分钟）",
                    subtitle = "响铃时提供 10 分钟后再次提醒按钮",
                    checked = settings.defaultSnoozeMinutes > 0,
                    onCheckedChange = { onDefaultSnoozeMinutesChange(if (it) 10 else 0) },
                )
                HorizontalDivider()
                ClickableSettingRow(
                    title = "超时自动停止响铃",
                    value = "${settings.alarmAutoStopMinutes} 分钟",
                    onClick = { showAutoStopDialog = true },
                )
            }

            // 3. Timer defaults
            SettingsGroupCard("间歇计时默认配置") {
                ClickableSettingRow(
                    title = "默认准备时间",
                    value = "${settings.defaultPrepareSec} 秒",
                    onClick = { showPrepareDialog = true },
                )
                HorizontalDivider()
                SwitchSettingRow(
                    title = "默认开启声音提示",
                    subtitle = "阶段切换时播放高区分度提示音",
                    checked = settings.defaultTimerSound,
                    onCheckedChange = onDefaultTimerSoundChange,
                )
                HorizontalDivider()
                SwitchSettingRow(
                    title = "默认开启最后 3 秒倒数",
                    subtitle = "剩余 3、2、1 秒发出短提示",
                    checked = settings.defaultTimerCountdown,
                    onCheckedChange = onDefaultTimerCountdownChange,
                )
                HorizontalDivider()
                SwitchSettingRow(
                    title = "默认开启震动提示",
                    subtitle = "动作、休息、完成使用不同震动模式",
                    checked = settings.defaultTimerVibration,
                    onCheckedChange = onDefaultTimerVibrationChange,
                )
                HorizontalDivider()
                SwitchSettingRow(
                    title = "默认开启屏幕常亮",
                    subtitle = "前台运行时保持屏幕常亮",
                    checked = settings.defaultKeepScreenOn,
                    onCheckedChange = onDefaultKeepScreenOnChange,
                )
                HorizontalDivider()
                ClickableSettingRow(
                    title = "提示音与背景音乐策略",
                    value = settings.audioFocusMode.label,
                    onClick = { showAudioFocusDialog = true },
                )
            }

            // 4. Permissions & Reliability
            SettingsGroupCard("权限与运行保障") {
                PermissionRow(
                    title = "通知权限",
                    subtitle = "用于锁屏闹钟提醒与后台计时进度通知",
                    granted = permissionHealth.notificationsEnabled,
                    onClick = { PermissionStatusChecker.openNotificationSettings(context) },
                )
                HorizontalDivider()
                PermissionRow(
                    title = "精确闹钟权限",
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "保障按指定分钟精准响铃" else "Android 11 原生支持精确调度",
                    granted = permissionHealth.canScheduleExactAlarms,
                    onClick = { PermissionStatusChecker.openExactAlarmSettings(context) },
                )
                HorizontalDivider()
                PermissionRow(
                    title = "锁屏全屏提醒",
                    subtitle = "息屏或锁屏时直接亮屏展示响铃页面",
                    granted = permissionHealth.canUseFullScreenIntent,
                    onClick = { PermissionStatusChecker.openFullScreenIntentSettings(context) },
                )
                HorizontalDivider()
                PermissionRow(
                    title = "忽略电池优化",
                    subtitle = "避免系统休眠或国产 ROM 杀后台导致提醒延迟",
                    granted = permissionHealth.ignoringBatteryOptimizations,
                    onClick = { PermissionStatusChecker.openBatteryOptimizationSettings(context) },
                )
                HorizontalDivider()
                ClickableSettingRow(
                    title = "应用系统详情（自启动/锁屏显示）",
                    value = "前往检查",
                    onClick = { PermissionStatusChecker.openAppDetails(context) },
                )
            }

            // 5. About
            SettingsGroupCard("关于应用") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier.size(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_bittempo_logo),
                                contentDescription = "BitTempo Logo",
                                modifier = Modifier.size(38.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "BitTempo v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "纯本地离线运行，无须登录，不申请网络与无关隐私权限，所有配置仅保存在本机。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showThemeDialog) {
        SingleChoiceDialog(
            title = "外观主题",
            options = ThemeMode.entries.map { it to it.label },
            selected = settings.themeMode,
            onSelect = {
                onThemeModeChange(it)
                showThemeDialog = false
            },
            onDismiss = { showThemeDialog = false },
        )
    }

    if (showAutoStopDialog) {
        SingleChoiceDialog(
            title = "超时自动停止响铃",
            options = listOf(1, 3, 5, 10).map { it to "$it 分钟" },
            selected = settings.alarmAutoStopMinutes,
            onSelect = {
                onAlarmAutoStopMinutesChange(it)
                showAutoStopDialog = false
            },
            onDismiss = { showAutoStopDialog = false },
        )
    }

    if (showPrepareDialog) {
        SingleChoiceDialog(
            title = "默认准备时间",
            options = listOf(0, 3, 5, 10, 15).map { it to "$it 秒" },
            selected = settings.defaultPrepareSec,
            onSelect = {
                onDefaultPrepareSecChange(it)
                showPrepareDialog = false
            },
            onDismiss = { showPrepareDialog = false },
        )
    }

    if (showAudioFocusDialog) {
        AlertDialog(
            onDismissRequest = { showAudioFocusDialog = false },
            title = { Text("提示音与背景音乐策略") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioFocusMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onAudioFocusModeChange(mode)
                                    showAudioFocusDialog = false
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = settings.audioFocusMode == mode,
                                onClick = {
                                    onAudioFocusModeChange(mode)
                                    showAudioFocusDialog = false
                                },
                            )
                            Column(modifier = Modifier.padding(start = 8.dp)) {
                                Text(mode.label, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = mode.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAudioFocusDialog = false }) { Text("关闭") }
            },
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ClickableSettingRow(
    title: String,
    value: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Icon(Icons.Default.ChevronRight, contentDescription = null)
        }
    }
}

@Composable
private fun StaticSettingRow(title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (granted) "已就绪" else "去开启",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            Icon(Icons.Default.ChevronRight, contentDescription = null)
        }
    }
}

@Composable
private fun <T> SingleChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelect(value) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = value == selected, onClick = { onSelect(value) })
                        Text(label, modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
