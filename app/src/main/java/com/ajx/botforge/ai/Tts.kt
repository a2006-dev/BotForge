package com.ajx.botforge.ai

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig

object Tts {

    private const val ASSET_DIR = "tts"
    private const val MODEL = "model.onnx"
    private const val LEXICON = "lexicon.txt"
    private const val TOKENS = "tokens.txt"

    @Volatile
    private var engine: OfflineTts? = null

    private val lock = Any()

    fun synth(
        ctx: Context,
        text: String,
        speed: Float = 1.0f,
        outError: (String) -> Unit
    ): ByteArray? {
        val t = text.trim()
        if (t.isEmpty()) {
            outError("待合成文本为空")
            return null
        }
        val e = obtain(ctx, outError) ?: return null
        return runCatching {
            val audio = e.generate(t, 0, speed)
            if (audio.samples.isEmpty()) {
                outError("合成结果为空")
                return null
            }
            val sr = audio.sampleRate.takeIf { it > 0 } ?: 44100
            wavBytes(audio.samples, sr)
        }.getOrElse {
            outError("合成抛异常：${it.javaClass.simpleName}: ${it.message}")
            null
        }
    }

    private fun obtain(ctx: Context, outError: (String) -> Unit): OfflineTts? {
        engine?.let { return it }
        synchronized(lock) {
            engine?.let { return it }
            return try {
                val cfg = OfflineTtsConfig(
                    model = OfflineTtsModelConfig(
                        vits = OfflineTtsVitsModelConfig(
                            model = "$ASSET_DIR/$MODEL",
                            lexicon = "$ASSET_DIR/$LEXICON",
                            tokens = "$ASSET_DIR/$TOKENS"
                        ),
                        numThreads = 4,
                        debug = false,
                        provider = "cpu"
                    )
                )
                OfflineTts(assetManager = ctx.assets, config = cfg).also { engine = it }
            } catch (t: Throwable) {
                outError("模型加载失败：${t.javaClass.simpleName}: ${t.message}")
                null
            }
        }
    }

    private fun wavBytes(samples: FloatArray, sampleRate: Int): ByteArray {
        val dataLen = samples.size * 2
        val buf = ByteArray(44 + dataLen)
        fun i32(off: Int, v: Int) {
            buf[off] = (v and 0xff).toByte()
            buf[off + 1] = ((v shr 8) and 0xff).toByte()
            buf[off + 2] = ((v shr 16) and 0xff).toByte()
            buf[off + 3] = ((v shr 24) and 0xff).toByte()
        }
        fun i16(off: Int, v: Int) {
            buf[off] = (v and 0xff).toByte()
            buf[off + 1] = ((v shr 8) and 0xff).toByte()
        }
        "RIFF".toByteArray().copyInto(buf, 0)
        i32(4, 36 + dataLen)
        "WAVE".toByteArray().copyInto(buf, 8)
        "fmt ".toByteArray().copyInto(buf, 12)
        i32(16, 16)
        i16(20, 1)
        i16(22, 1)
        i32(24, sampleRate)
        i32(28, sampleRate * 2)
        i16(32, 2)
        i16(34, 16)
        "data".toByteArray().copyInto(buf, 36)
        i32(40, dataLen)
        var o = 44
        for (s in samples) {
            i16(o, (s.coerceIn(-1f, 1f) * 32767f).toInt())
            o += 2
        }
        return buf
    }
}
