package com.ajx.botforge.ai.tool

import com.ajx.botforge.App
import com.ajx.botforge.plugin.DeviceBridge
import com.ajx.botforge.plugin.PermissionGate
import org.json.JSONArray
import org.json.JSONObject

object DeviceTools {
    private fun ctx() = runCatching { App.instance }.getOrNull()

    private fun fail(reason: String): ToolResult = ToolResult.fail(reason)

    object TimeTool : Tool {
        override val name = "device_time"
        override val description =
            "读取手机当前的日期、时间、星期与时区。用户问「现在几点」「今天周几」，" +
                "或者要判断该不该说早安晚安时用它，别猜。"
        override val parameters: JSONObject = noParams()

        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            val info = DeviceBridge.timeInfo()
            return ToolResult.ok(
                "现在 ${info.optString("date")} ${info.optString("time").take(5)}，" +
                    "${info.optString("weekday")}，时区 ${info.optString("timeZone")}"
            )
        }
    }

    object LocationTool : Tool {
        override val name = "device_location"
        override val description =
            "读取手机当前位置：经纬度、精度、定位时间，以及反查到的地址与省市。用户问" +
                "「我在哪」「这边天气怎么样」，或要做和地点有关的关心时用它。取不到会说明是" +
                "没授权、定位开关没开，还是后台定位受限。"
        override val parameters: JSONObject = noParams()

        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            val c = ctx() ?: return fail("应用上下文不可用")
            val o = DeviceBridge.location(c)
            if (!o.optBoolean("ok")) {
                return fail(o.optString("error").ifBlank { "取不到位置" })
            }
            val lat = o.optDouble("latitude")
            val lon = o.optDouble("longitude")
            val acc = o.optDouble("accuracyMeters", -1.0)
            val age = o.optLong("ageSec", 0L)
            val place = placeOf(o)
            val where = if (place.isEmpty()) "" else "，$place"
            return ToolResult.ok(
                "纬度 %.5f，经度 %.5f（精度约 %s 米，%s 前定位）%s".format(
                    lat, lon,
                    if (acc < 0) "-" else acc.toInt().toString(),
                    when {
                        age < 60 -> "${age} 秒"
                        age < 3600 -> "${age / 60} 分钟"
                        else -> "${age / 3600} 小时"
                    },
                    where
                )
            )
        }
    }

    /** 把反查到的行政区域拼成一句人话；没解析出来就返回空串。 */
    private fun placeOf(o: JSONObject): String {
        val address = o.optString("address").trim()
        if (address.isNotEmpty()) return address
        return listOf("country", "province", "city")
            .map { o.optString(it).trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ")
    }

    object DeviceInfoTool : Tool {
        override val name = "device_info"
        override val description =
            "读取机型、系统版本、屏幕、网络、电量、内存与存储、应用版本等本机信息，可附时间。" +
                "用户问手机配置、还有多少电、还有多少空间时用它。"
        override val parameters: JSONObject = noParams()

        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            val c = ctx() ?: return fail("应用上下文不可用")
            val o = DeviceBridge.deviceInfo(c)
            val freeGb = o.optLong("storageFreeBytes") / 1024.0 / 1024 / 1024
            val totalGb = o.optLong("storageTotalBytes") / 1024.0 / 1024 / 1024
            val battery = o.optInt("batteryLevel", -1)
            val charge = if (o.optBoolean("batteryCharging")) "充电中" else "未充电"
            val memFree = o.optLong("availableMemoryBytes") / 1024.0 / 1024 / 1024
            val memTotal = o.optLong("totalMemoryBytes") / 1024.0 / 1024 / 1024
            return ToolResult.ok(
                buildString {
                    append("${o.optString("manufacturer")} ${o.optString("model")}，")
                    append("Android ${o.optString("androidRelease")}（SDK ${o.optInt("sdkInt")}），")
                    append(o.optString("screenResolution")).append(" 屏，")
                    append(o.optString("networkType")).append(" 网络，")
                    if (battery >= 0) append("电量 $battery%（$charge），")
                    append("内存 %.1f / %.1f GB，".format(memFree, memTotal))
                    append("空间 %.1f / %.1f GB，".format(freeGb, totalGb))
                    append("应用版本 ${o.optString("appVersion")}")
                }
            )
        }
    }

    object PermissionStateTool : Tool {
        override val name = "device_permissions"
        override val description =
            "查看通知、悬浮窗、电池白名单、定位这几项权限有没有开。插件或定位报错时先看这个，" +
                "就能判断是权限没给还是别的原因。"
        override val parameters: JSONObject = noParams()

        override fun run(ctx: AuditContext, args: JSONObject): ToolResult {
            val c = ctx() ?: return fail("应用上下文不可用")
            val o = DeviceBridge.permissionState(c)
            val sb = StringBuilder()
            sb.append("通知：").append(if (o.optBoolean("notifications")) "已开" else "未开").append('\n')
            sb.append("精确定位：").append(if (o.optBoolean("fineLocation")) "已开" else "未开").append('\n')
            sb.append("大致定位：").append(if (o.optBoolean("coarseLocation")) "已开" else "未开").append('\n')
            sb.append("定位（概览）：").append(PermissionGate.summary(c))
            return ToolResult.ok(sb.toString())
        }
    }

    fun all(): List<Tool> = listOf(TimeTool, LocationTool, DeviceInfoTool, PermissionStateTool)
}
