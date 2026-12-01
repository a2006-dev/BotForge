package com.ajx.botforge.permission

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.ajx.botforge.data.Logger

object PermissionGuide {

    private const val REQ_RUNTIME = 1001

    data class Status(
        val notification: Boolean,
        val notificationSupported: Boolean,
        val overlay: Boolean,
        val battery: Boolean,
        val location: Boolean
    ) {

        val needsRuntimeRequest: Boolean
            get() = notificationSupported && !notification

        val needsLocationRequest: Boolean
            get() = !location

        val needsSettingsJump: Boolean
            get() = !overlay || !battery

        val allGood: Boolean
            get() = notification && overlay && battery && location
    }

    fun hasNotification(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            ctx, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun notificationSupported(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun hasLocation(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(
            ctx, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    fun hasOverlay(ctx: Context): Boolean = Settings.canDrawOverlays(ctx)

    fun hasBatteryWhitelist(ctx: Context): Boolean {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(ctx.packageName)
    }

    fun status(ctx: Context): Status = Status(
        notification = hasNotification(ctx),
        notificationSupported = notificationSupported(),
        overlay = hasOverlay(ctx),
        battery = hasBatteryWhitelist(ctx),
        location = hasLocation(ctx)
    )

    fun requestRuntime(activity: Activity) {
        val wanted = mutableListOf<String>()
        if (notificationSupported() && !hasNotification(activity)) {
            wanted.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (!hasLocation(activity)) {
            wanted.add(Manifest.permission.ACCESS_COARSE_LOCATION)
            wanted.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (wanted.isEmpty()) return
        Logger.i("Permission", "申请运行时权限 " + wanted.joinToString())
        ActivityCompat.requestPermissions(
            activity,
            wanted.toTypedArray(),
            REQ_RUNTIME
        )
    }

    fun openOverlaySettings(ctx: Context) {
        Logger.i("Permission", "跳转悬浮窗授权页")
        runCatching {
            ctx.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + ctx.packageName)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure {
            Logger.w("Permission", "打开悬浮窗设置失败: " + it.message)
            toastFallback(ctx, "无法打开悬浮窗设置，请手动到 系统设置→应用→特殊权限 中开启")
        }
    }

    fun requestBatteryWhitelist(ctx: Context) {
        if (hasBatteryWhitelist(ctx)) {
            Logger.i("Permission", "已在电池白名单中，跳过")
            return
        }
        val direct = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:" + ctx.packageName)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val ok = runCatching { ctx.startActivity(direct); true }.getOrDefault(false)
        if (!ok) {
            Logger.w("Permission", "电池优化弹窗不可用，跳转列表页")
            runCatching {
                ctx.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.onFailure { toastFallback(ctx, "无法打开电池优化设置，请手动添加白名单") }
        }
    }

    fun ensureAll(activity: Activity, jumpSettings: Boolean) {
        val st = status(activity)
        Logger.i(
            "Permission",
            "权限检查 通知=${st.notification} 悬浮窗=${st.overlay} 电池=${st.battery} 定位=${st.location}"
        )
        if (st.needsRuntimeRequest || st.needsLocationRequest) requestRuntime(activity)
        if (!jumpSettings) return
        if (!st.overlay) openOverlaySettings(activity)
        else if (!st.battery) requestBatteryWhitelist(activity)
    }

    fun summary(ctx: Context): String {
        val st = status(ctx)
        val n = if (st.notification) "通知✓" else "通知✗"
        val o = if (st.overlay) "悬浮窗✓" else "悬浮窗✗"
        val b = if (st.battery) "电池✓" else "电池✗"
        val l = if (st.location) "定位✓" else "定位✗"
        return "$n  $o  $b  $l"
    }

    fun missingText(st: Status): String {
        val miss = mutableListOf<String>()
        if (st.notificationSupported && !st.notification) {
            miss.add("通知权限未开，前台服务通知不可见，后台容易被系统降级冻结")
        }
        if (!st.overlay) {
            miss.add("悬浮窗权限未开，保活悬浮窗无法显示")
        }
        if (!st.battery) {
            miss.add("未加入电池优化白名单，熄屏后进程可能被回收")
        }
        if (!st.location) {
            miss.add("定位权限未开，位置插件读不到当前位置")
        }
        return if (miss.isEmpty()) "权限已全部就绪" else miss.joinToString("；")
    }

    private fun toastFallback(ctx: Context, msg: String) {
        runCatching {
            android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
        }
    }
}