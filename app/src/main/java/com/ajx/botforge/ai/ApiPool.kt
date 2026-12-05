package com.ajx.botforge.ai
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import java.util.concurrent.ConcurrentHashMap
object ApiPool {
    private const val TAG = "Pool"
    private val failures = ConcurrentHashMap<String, Int>()
    private fun keyOf(modelId: String, entryId: String) = "$modelId::$entryId"
    fun failCount(modelId: String, entryId: String): Int =
        failures[keyOf(modelId, entryId)] ?: 0
    private fun markOk(modelId: String, entryId: String) {
        failures.remove(keyOf(modelId, entryId))
    }
    private fun markFail(modelId: String, entryId: String) {
        val k = keyOf(modelId, entryId)
        failures[k] = (failures[k] ?: 0) + 1
    }
    private fun candidates(model: Config.Model): List<Config.Model> {
        val out = mutableListOf<Config.Model>()
        out.add(model.copy(pool = emptyList()))
        model.pool.forEachIndexed { i, e ->
            val eid = e.id.ifBlank { "p$i" }
            out.add(
                model.copy(
                    id = "${model.id}::$eid",
                    baseUrl = e.baseUrl.ifBlank { model.baseUrl },
                    apiKey = e.apiKey.ifBlank { model.apiKey },
                    model = e.model.ifBlank { model.model },
                    pool = emptyList()
                )
            )
        }
        return out.sortedBy { failCount(model.id, it.id.substringAfter("::", "main")) }
    }
    fun chat(
        model: Config.Model,
        system: String,
        history: List<AiEngine.Msg>,
        user: String,
        temperature: Float,
        maxTokens: Int,
        images: List<String> = emptyList()
    ): String? {
        val list = candidates(model)
        if (list.isEmpty()) return null
        val total = list.size
        list.forEachIndexed { idx, target ->
            val entryId = target.id.substringAfter("::", "main")
            Logger.i(TAG, "候选 #${idx + 1}/$total：model=${target.model} url=${target.baseUrl}")
            val r = AiEngine.chat(
                model = target,
                system = system,
                history = history,
                user = user,
                temperature = temperature,
                maxTokens = maxTokens,
                images = images
            )
            if (r != null) {
                markOk(model.id, entryId)
                if (idx > 0) {
                    Logger.i(TAG, "「${model.name}」由候选 #${idx + 1}/$total 返回成功")
                }
                return r
            }
            markFail(model.id, entryId)
            if (idx < total - 1) {
                Logger.w(TAG, "「${model.name}」候选 #${idx + 1}/$total 失败，切换下一条")
            }
        }
        Logger.w(TAG, "「${model.name}」全部 $total 条候选均失败")
        return null
    }
    fun reset() {
        failures.clear()
    }
    fun reset(modelId: String) {
        failures.keys.removeAll { it.startsWith("$modelId::") }
    }
}
