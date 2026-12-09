package com.ajx.botforge.plugin

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Environment
import android.os.BatteryManager
import android.os.StatFs
import android.location.Geocoder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.DisplayMetrics
import android.view.WindowManager
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object DeviceBridge {
    fun timeInfo(): JSONObject {
        val now = System.currentTimeMillis()
        val tz = TimeZone.getDefault()
        val o = JSONObject()
        o.put("epochMs", now)
        o.put("iso", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date(now)))
        o.put("date", SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now)))
        o.put("time", SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(now)))
        o.put("weekday", weekdayOf(now))
        o.put("timeZone", tz.id)
        o.put("timeZoneName", tz.getDisplayName(false, TimeZone.SHORT, Locale.getDefault()))
        o.put("offsetMinutes", tz.getOffset(now) / 60_000)
        o.put("hour", SimpleDateFormat("H", Locale.US).format(Date(now)).toIntOrNull() ?: 0)
        o.put("minute", SimpleDateFormat("m", Locale.US).format(Date(now)).toIntOrNull() ?: 0)
        return o
    }

    private fun weekdayOf(ms: Long): String {
        val names = arrayOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")
        val c = java.util.Calendar.getInstance()
        c.timeInMillis = ms
        return names[c.get(java.util.Calendar.DAY_OF_WEEK) - 1]
    }

    @SuppressLint("HardwareIds")
    fun deviceInfo(ctx: Context): JSONObject {
        val o = JSONObject()
        o.put("brand", Build.BRAND)
        o.put("manufacturer", Build.MANUFACTURER)
        o.put("model", Build.MODEL)
        o.put("device", Build.DEVICE)
        o.put("product", Build.PRODUCT)
        o.put("androidRelease", Build.VERSION.RELEASE)
        o.put("sdkInt", Build.VERSION.SDK_INT)
        o.put("buildId", Build.ID)
        o.put("fingerprint", Build.FINGERPRINT)
        o.put("hardware", Build.HARDWARE)
        o.put("abi", Build.SUPPORTED_ABIS.joinToString(","))
        o.put("cpuCores", Runtime.getRuntime().availableProcessors())
        o.put("bootMs", System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime())
        o.put("uptimeSec", android.os.SystemClock.elapsedRealtime() / 1000)
        val rt = Runtime.getRuntime()
        o.put("heapMaxBytes", rt.maxMemory())
        o.put("heapUsedBytes", rt.totalMemory() - rt.freeMemory())
        try {
            val sf = StatFs(Environment.getDataDirectory().path)
            o.put("storageTotalBytes", sf.totalBytes)
            o.put("storageFreeBytes", sf.availableBytes)
        } catch (_: Exception) {
        }
        o.put("appPackage", ctx.packageName)
        o.put(
            "appVersion",
            runCatching {
                ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
            }.getOrNull().orEmpty()
        )
        // 电量、屏幕、内存、网络、CPU：Operit2 的 device info 都带，模型判断“还能用多久”全靠这些
        runCatching {
            val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            if (bm != null) {
                o.put("batteryLevel", bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY))
                o.put(
                    "batteryCharging",
                    bm.isCharging()
                )
            }
        }
        runCatching {
            val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm?.defaultDisplay?.getRealMetrics(dm)
            o.put("screenResolution", "${dm.widthPixels}x${dm.heightPixels}")
            o.put("screenDensity", dm.density)
        }
        runCatching {
            val am =
                ctx.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            val mi = android.app.ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            o.put("totalMemoryBytes", mi.totalMem)
            o.put("availableMemoryBytes", mi.availMem)
            o.put("lowMemory", mi.lowMemory)
        }
        o.put("networkType", networkType(ctx))
        o.put("cpuInfo", cpuInfo())
        o.put("time", timeInfo())
        return o
    }

    private fun networkType(ctx: Context): String {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return "unknown"
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "offline"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            else -> "other"
        }
    }

    private fun cpuInfo(): String = runCatching {
        val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
        "$abi / ${Runtime.getRuntime().availableProcessors()} 核"
    }.getOrDefault("")

    fun permissionState(ctx: Context): JSONObject {
        val o = JSONObject()
        o.put("fineLocation", granted(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION))
        o.put("coarseLocation", granted(ctx, android.Manifest.permission.ACCESS_COARSE_LOCATION))
        o.put("notifications", granted(ctx, "android.permission.POST_NOTIFICATIONS"))
        return o
    }

    private fun granted(ctx: Context, perm: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        return ctx.checkSelfPermission(perm) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun location(ctx: Context): JSONObject {
        val o = JSONObject()
        val fine = granted(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = granted(ctx, android.Manifest.permission.ACCESS_COARSE_LOCATION)
        val background = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            granted(ctx, android.Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        o.put("fineLocation", fine)
        o.put("coarseLocation", coarse)
        o.put("backgroundLocation", background)
        if (!fine && !coarse) {
            o.put("ok", false)
            o.put("error", "未授予定位权限，请在应用权限中开启")
            return o
        }
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (lm == null) {
            o.put("ok", false)
            o.put("error", "定位服务不可用")
            return o
        }
        val gps = runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        val network = runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
        o.put("gpsEnabled", gps)
        o.put("networkEnabled", network)
        if (!gps && !network) {
            o.put("ok", false)
            o.put("error", "手机的定位开关是关的，打开系统定位再试")
            return o
        }
        val cached = newestCached(lm)
        val best = cached ?: requestFresh(lm)
        if (best == null) {
            o.put("ok", false)
            o.put(
                "error",
                if (!background) {
                    "拿不到坐标：应用在后台，系统只给了前台定位权限。" +
                        "到 设置 → 应用 → BotForge → 权限 → 位置 里改成「始终允许」再试"
                } else {
                    "拿不到当前位置：信号差或定位服务刚被重启，过一会儿再试"
                }
            )
            return o
        }
        o.put("ok", true)
        o.put("latitude", round(best.latitude, 6))
        o.put("longitude", round(best.longitude, 6))
        o.put("accuracyMeters", round(best.accuracy.toDouble(), 1))
        o.put("provider", best.provider)
        o.put("ageSec", ((System.currentTimeMillis() - best.time) / 1000).coerceAtLeast(0))
        // 坐标对模型没用，说得清“在哪”才有用：Operit2 的 LocationData 也带 address/city/province/country
        putAddress(ctx, o, best.latitude, best.longitude)
        o.put("time", timeInfo())
        return o
    }

    /** 反向地理编码。取不到就把字段留空，不让定位整体失败。 */
    @Suppress("DEPRECATION")
    private fun putAddress(ctx: Context, o: JSONObject, lat: Double, lon: Double) {
        o.put("address", "")
        o.put("city", "")
        o.put("province", "")
        o.put("country", "")
        try {
            if (!Geocoder.isPresent()) return
            val list = Geocoder(ctx, Locale.getDefault()).getFromLocation(lat, lon, 1)
            val a = list?.firstOrNull() ?: return
            val parts = ArrayList<String>(6)
            for (i in 0..a.maxAddressLineIndex) {
                val line = a.getAddressLine(i)?.trim().orEmpty()
                if (line.isNotEmpty()) parts.add(line)
            }
            o.put("address", parts.joinToString(", "))
            o.put("city", a.locality ?: a.subAdminArea.orEmpty())
            o.put("province", a.adminArea.orEmpty())
            o.put("country", a.countryName.orEmpty())
        } catch (e: Exception) {
            Logger.w("Device", "反向地理解析失败：${e.message}")
        }
    }

    private fun newestCached(lm: LocationManager): Location? {
        var best: Location? = null
        for (provider in listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )) {
            val l = runCatching { lm.getLastKnownLocation(provider) }.getOrNull() ?: continue
            if (best == null || l.time > best.time) best = l
        }
        return best
    }

    @SuppressLint("MissingPermission")
    private fun requestFresh(lm: LocationManager): Location? {
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) return null
        val latch = java.util.concurrent.CountDownLatch(1)
        val slot = java.util.concurrent.atomic.AtomicReference<Location?>(null)
        val listener = object : android.location.LocationListener {
            override fun onLocationChanged(location: Location) {
                if (slot.get() == null) {
                    slot.set(location)
                    latch.countDown()
                }
            }

            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Suppress("DEPRECATION")
            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
        }
        return try {
            val looper = android.os.Looper.getMainLooper()
            providers.forEach { p ->
                runCatching { lm.requestLocationUpdates(p, 0L, 0f, listener, looper) }
            }
            latch.await(8, java.util.concurrent.TimeUnit.SECONDS)
            slot.get() ?: newestCached(lm)
        } catch (e: Exception) {
            Logger.w("Device", "现取定位失败：${e.message}")
            null
        } finally {
            runCatching { lm.removeUpdates(listener) }
        }
    }

    private fun round(v: Double, digits: Int): Double {
        var f = 1.0
        repeat(digits) { f *= 10 }
        return Math.round(v * f) / f
    }

    fun settingsSnapshot(): JSONObject = JSONObject()
        .put("proactiveEnabled", Config.proactiveEnabled)
        .put("proactiveWindow", Config.proactiveWindow)
        .put("proactiveDailyLimit", Config.proactiveDailyLimit)
        .put("proactiveMinGapMin", Config.proactiveMinGapMin)
        .put("proactiveQuietMin", Config.proactiveQuietMin)
        .put("searchEnabled", Config.searchEnabled)
        .put("agentEnabled", Config.agentEnabled)

    fun call(ctx: Context, action: String, args: JSONObject): String? {
        val body = when (action) {
            "device.info" -> deviceInfo(ctx).toString()
            "device.time" -> timeInfo().toString()
            "device.location" -> location(ctx).toString()
            "device.permissions" -> permissionState(ctx).toString()
            "device.settings" -> settingsSnapshot().toString()
            else -> return null
        }
        return body
    }

    val ACTIONS: List<String> = listOf(
        "device.info",
        "device.time",
        "device.location",
        "device.permissions",
        "device.settings"
    )

    fun available(): JSONArray = JSONArray(ACTIONS)

    fun logUnavailable(ctx: Context, action: String) {
        Logger.w("Device", "设备能力不可用：$action")
    }
}
