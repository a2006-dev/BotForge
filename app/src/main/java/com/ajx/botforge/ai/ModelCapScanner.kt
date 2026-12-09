package com.ajx.botforge.ai

import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import kotlin.concurrent.thread

/**
 * 模型能力自动探测。
 *
 * 新增或修改模型后，在后台各发一轮探针请求，把「能不能看图」「能不能调工具」记下来。
 * 结果只用于提示与降级，拿不准时不写结论，避免把能用的模型误判成不能用。
 */
object ModelCapScanner {
    private const val TAG = "CapScan"

    private val running = java.util.Collections.synchronizedSet(HashSet<String>())

    /** 扫一遍所有模型；已有结论的默认跳过，[force] 为真时全部重测。 */
    fun scanAll(force: Boolean = false) {
        val models = runCatching { Config.loadModels() }.getOrDefault(mutableListOf())
        models.forEach { scan(it, force) }
    }

    /** 探测单个模型。[force] 为真时哪怕已有结论也重测。 */
    fun scan(model: Config.Model, force: Boolean = false) {
        if (model.id.isEmpty()) return
        val key = model.id
        val seen = Config.visionCap(key).isNotEmpty() && Config.toolCap(key).isNotEmpty()
        if (seen && !force) return
        if (!running.add(key)) return
        thread(name = "cap-scan-" + key.take(8), isDaemon = true) {
            try {
                if (force || Config.visionCap(key).isEmpty()) {
                    val v = ModelProbe.autoVision(model)
                    if (v != null) {
                        Config.setVisionCap(key, if (v) "ok" else "no")
                        Logger.i(TAG, "「${model.name}」看图能力：${if (v) "可以" else "不行"}")
                    } else {
                        Logger.i(TAG, "「${model.name}」看图能力未定，下次发图时再试")
                    }
                }
                if (force || Config.toolCap(key).isEmpty()) {
                    val t = ModelProbe.autoTools(model)
                    if (t != null) {
                        Config.setToolCap(key, if (t) "ok" else "no")
                        Logger.i(TAG, "「${model.name}」工具调用能力：${if (t) "可以" else "不行"}")
                    } else {
                        Logger.i(TAG, "「${model.name}」工具调用能力未定")
                    }
                }
            } catch (e: Exception) {
                Logger.w(TAG, "探测失败：${e.message}")
            } finally {
                running.remove(key)
            }
        }
    }
}
