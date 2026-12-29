package com.tideisle.focus.permissions

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.net.toUri

/**
 * 应用要用到的系统权限。
 *
 * 这里只做两件事：查当前有没有拿到，以及跳到系统里对应的那一页去拿。
 * 每种权限的用途写在界面上，用户看得懂为什么要给。
 */
object AppPermissions {

    /**
     * 使用情况访问权限。
     *
     * 没有它就查不到前台是哪个应用，「不要分心」也就没法判断用户有没有跑题。
     * 这是系统里的特殊权限，只能由用户在系统设置里手动打开。
     */
    fun usageAccessGranted(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        // 公开签名是（操作名，调用方 uid，调用方包名）：
        // 第三个参数是包名，不是进程号，传错会一直读成「未允许」。
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** 去系统里打开「使用情况访问」的开关页。 */
    fun usageAccessSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            data = "package:${context.packageName}".toUri()
        }

    /** 通知权限。Android 13 以下不需要运行时授权。 */
    fun notificationsGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * 请求通知权限用的权限名。
     *
     * Android 13 以下没有这个权限，申请它会直接失败，所以按版本给。
     */
    fun notificationPermission(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.POST_NOTIFICATIONS
        } else {
            null
        }

    /** 电池优化豁免。拿到它，专注计时在后台才不会被系统掐掉。 */
    fun batteryUnrestricted(context: Context): Boolean {
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return power.isIgnoringBatteryOptimizations(context.packageName)
    }

    /**
     * 去系统里申请电池优化豁免。
     *
     * 走系统的优化应用列表，不申请「忽略电池优化」那个权限：
     * 那个权限受应用商店政策限制，没有正当理由不该申请。
     */
    fun batterySettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

    /** 精确闹钟。Android 12 以上要单独授权，否则到点的提醒会晚。 */
    fun exactAlarmAllowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return alarm.canScheduleExactAlarms()
    }

    /**
     * 去系统里申请精确闹钟。
     *
     * Android 12 以下没有这一页，也不需要申请，直接给一个空的结果。
     */
    fun exactAlarmSettingsIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return Intent(
            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            "package:${context.packageName}".toUri(),
        )
    }
}
