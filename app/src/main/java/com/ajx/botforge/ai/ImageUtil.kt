package com.ajx.botforge.ai
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.ajx.botforge.data.Logger
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
object ImageUtil {
    private const val UA = "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"
    private const val UA_QQ = "QQBot/1.0 (Android 12)"
    private const val TOTAL_TIMEOUT_MS = 8000L
    private const val MAX_SIDE = 1280
    private const val QUALITY = 85
    data class Loaded(val dataUrl: String, val width: Int, val height: Int)
    fun load(url: String): Loaded? {
        val raw = download(url) ?: return null
        val bmp = runCatching { BitmapFactory.decodeByteArray(raw, 0, raw.size) }.getOrNull()
            ?: run {
                Logger.w("Img", "解码失败，非图片或格式不支持")
                return null
            }
        val scaled = scale(bmp)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
        val bytes = out.toByteArray()
        val srcW = bmp.width
        val srcH = bmp.height
        val outW = scaled.width
        val outH = scaled.height
        if (scaled !== bmp) scaled.recycle()
        bmp.recycle()
        val b64 = Base64.getEncoder().encodeToString(bytes)
        Logger.i("Img", "已加载图片 ${srcW}x$srcH -> ${outW}x$outH, ${bytes.size / 1024}KB")
        return Loaded("data:image/jpeg;base64,$b64", outW, outH)
    }
    private fun download(url: String): ByteArray? {
        val task = java.util.concurrent.FutureTask<ByteArray?> { downloadInner(url) }
        val th = Thread(task, "img-dl")
        th.isDaemon = true
        th.start()
        return try {
            task.get(TOTAL_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
        } catch (e: java.util.concurrent.TimeoutException) {
            Logger.w("Img", "下载超时 ${TOTAL_TIMEOUT_MS}ms，放弃")
            runCatching { task.cancel(true) }
            runCatching { th.interrupt() }
            null
        } catch (e: Exception) {
            Logger.w("Img", "下载异常: ${e.message}")
            null
        }
    }
    private fun downloadInner(url: String): ByteArray? {
        for (ua in listOf(UA_QQ, UA)) {
            val data = tryOnce(url, ua)
            if (data != null) return data
        }
        return null
    }
    private fun tryOnce(url: String, ua: String): ByteArray? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 6000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", ua)
                setRequestProperty("Accept", "image/*,*/*")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                Logger.w("Img", "下载失败 HTTP $code (ua=${ua.take(8)})")
                return null
            }
            val ct = conn.contentType ?: ""
            if (ct.isNotEmpty() && !ct.startsWith("image/") && !ct.contains("octet-stream")) {
                Logger.w("Img", "返回非图片类型: $ct")
                return null
            }
            val data = conn.inputStream.use { it.readBytes() }
            if (data.size > 12 * 1024 * 1024) {
                Logger.w("Img", "图片过大 ${data.size / 1024 / 1024}MB，跳过")
                return null
            }
            if (data.isEmpty()) {
                Logger.w("Img", "下载到空数据")
                return null
            }
            data
        } catch (e: Exception) {
            Logger.w("Img", "下载异常(${ua.take(8)}): ${e.message}")
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
    private fun scale(src: Bitmap): Bitmap {
        val max = maxOf(src.width, src.height)
        if (max <= MAX_SIDE) return src
        val ratio = MAX_SIDE.toFloat() / max
        return Bitmap.createScaledBitmap(
            src,
            (src.width * ratio).toInt().coerceAtLeast(1),
            (src.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }
    fun loadAll(urls: List<String>, limit: Int = 3): List<Loaded> {
        val out = mutableListOf<Loaded>()
        for (u in urls.take(limit)) {
            val l = load(u) ?: continue
            out.add(l)
        }
        return out
    }
}
