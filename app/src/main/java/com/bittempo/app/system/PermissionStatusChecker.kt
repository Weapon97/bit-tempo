package com.bittempo.app.system

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

enum class RingingChannelStatus {
    BLOCKED, HIDDEN_ON_LOCK_SCREEN, LOW_IMPORTANCE, HIGH_IMPORTANCE, UNKNOWN;

    companion object {
        fun from(importance: Int?, visibility: Int?): RingingChannelStatus = when {
            importance == NotificationManager.IMPORTANCE_NONE -> BLOCKED
            visibility == Notification.VISIBILITY_SECRET -> HIDDEN_ON_LOCK_SCREEN
            importance == null || importance == NotificationManager.IMPORTANCE_UNSPECIFIED -> UNKNOWN
            importance < NotificationManager.IMPORTANCE_HIGH -> LOW_IMPORTANCE
            else -> HIGH_IMPORTANCE
        }
    }
}

data class PermissionHealth(
    val notificationsEnabled: Boolean,
    val ringingChannel: RingingChannelStatus,
    // null means this Android version has no separate user-controlled permission.
    val exactAlarmAccess: Boolean?,
    val fullScreenAccess: Boolean?,
    val backgroundRestricted: Boolean,
    val ignoringBatteryOptimizations: Boolean,
    val canDrawOverlays: Boolean = false,
) {
    val canScheduleExactAlarms: Boolean get() = exactAlarmAccess != false
    val allowsLockScreenFallback: Boolean
        get() = notificationsEnabled && fullScreenAccess != false &&
            ringingChannel == RingingChannelStatus.HIGH_IMPORTANCE

    // Only report restrictions we can actually observe. OEM switches require manual review.
    val alarmWarning: String?
        get() = when {
            !canScheduleExactAlarms -> "请开启精确闹钟，否则提醒无法按时响铃"
            !notificationsEnabled -> "通知已关闭，响铃时可能看不到关闭按钮"
            ringingChannel == RingingChannelStatus.BLOCKED -> "响铃通知已关闭，可能只响铃、不弹窗"
            ringingChannel == RingingChannelStatus.HIDDEN_ON_LOCK_SCREEN -> "响铃通知已在锁屏上隐藏"
            ringingChannel == RingingChannelStatus.LOW_IMPORTANCE -> "响铃通知优先级较低，可能不会弹出"
            fullScreenAccess == false -> "全屏提醒未开启，锁屏时可能看不到响铃页"
            backgroundRestricted -> "后台运行受限，锁屏后闹钟可能不响"
            else -> null
        }
}

object PermissionStatusChecker {

    fun check(context: Context): PermissionHealth {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = nm.getNotificationChannel(NotificationChannels.ALARM_RINGING)
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
        } else null
        val canFullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            nm.canUseFullScreenIntent()
        } else null
        val restricted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isBackgroundRestricted
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager

        return PermissionHealth(
            notificationsEnabled = nm.areNotificationsEnabled(),
            ringingChannel = RingingChannelStatus.from(channel?.importance, channel?.lockscreenVisibility),
            exactAlarmAccess = canExact,
            fullScreenAccess = canFullScreen,
            backgroundRestricted = restricted,
            ignoringBatteryOptimizations = pm.isIgnoringBatteryOptimizations(context.packageName),
            canDrawOverlays = Settings.canDrawOverlays(context),
        )
    }

    private fun notificationSettings(context: Context) =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    fun openNotificationSettings(context: Context) = startSafely(context, notificationSettings(context))

    fun openRingingChannel(context: Context) {
        val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, NotificationChannels.ALARM_RINGING)
        startSafely(context, intent, notificationSettings(context))
    }

    fun openExactAlarmSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            return
        }
        startSafely(context, intent)
    }

    fun openFullScreenIntentSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            return openRingingChannel(context)
        }
        startSafely(context, intent)
    }

    fun openBatteryOptimizationSettings(context: Context) {
        startSafely(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    fun openOverlaySettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        )
        startSafely(context, intent)
    }

    val isXiaomi: Boolean
        get() = listOf(Build.MANUFACTURER, Build.BRAND).any {
            it.equals("Xiaomi", true) || it.equals("Redmi", true) || it.equals("POCO", true)
        }

    val isOppoFamily: Boolean
        get() = listOf(Build.MANUFACTURER, Build.BRAND).any {
            it.equals("OPPO", true) || it.equals("realme", true) || it.equals("OnePlus", true)
        }

    fun openManufacturerPermissions(context: Context) {
        if (isXiaomi) {
            val editor = Intent("miui.intent.action.APP_PERM_EDITOR")
                .setPackage("com.miui.securitycenter")
                .putExtra("extra_pkgname", context.packageName)
            startSafely(context, editor)
        } else if (isOppoFamily) {
            openOverlaySettings(context)
        } else {
            openAppDetails(context)
        }
    }

    fun openAutoStart(context: Context) {
        when {
            isXiaomi -> {
                val autoStart = Intent().setClassName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity",
                )
                startSafely(context, autoStart)
            }
            isOppoFamily -> {
                val colorOs = Intent().setClassName(
                    "com.coloros.safecenter",
                    "com.coloros.safecenter.permission.startup.StartupAppListActivity",
                )
                val oplus = Intent().setClassName(
                    "com.oplus.safecenter",
                    "com.oplus.safecenter.permission.startup.StartupAppListActivity",
                )
                startSafely(context, colorOs, oplus)
            }
            else -> openAppDetails(context)
        }
    }

    fun openAppDetails(context: Context) = startSafely(context)

    private fun startSafely(context: Context, vararg targets: Intent) {
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        for (target in listOf(*targets, details, Intent(Settings.ACTION_SETTINGS))) {
            try {
                context.startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: ActivityNotFoundException) {
                // Some ROMs don't provide the per-app or per-channel settings page.
            } catch (_: SecurityException) {
                // The manufacturer's editor may be private on this build.
            }
        }
    }
}
