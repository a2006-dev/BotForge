package com.ajx.botforge.ai

import android.content.Context
import java.io.File
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsZipVoiceModelConfig

/**
 * 本地神经网络 TTS：ZipVoice 零样本音色克隆。
 * 音色由 assets/tts/ref.wav + ref.txt 决定，推理全程在设备上完成。
 */
object Tts {

    private const val ASSET_DIR = "tts"
    private const val TOKENS = "tokens.txt"
    private const val LEXICON = "lexicon.txt"
    private const val ENCODER = "encoder.int8.onnx"
    private const val DECODER = "decoder.int8.onnx"
    private const val VOCODER = "vocos_24khz.onnx"
    private const val REF_WAV = "ref.wav"
    private const val REF_TXT = "ref.txt"

    // 实测（骁龙 8 Elite, arm64）：3.5s 参考 + 5 步 + guidance 2.5 时 RTF ≈ 1.5
    // guidance 默认值 1.0 等于不启用 CFG，输出会有弥散拖尾（听感像混响）；2.5 明显变干净
    private const val NUM_THREADS = 8
    private const val NUM_STEPS = 5
    private const val GUIDANCE_SCALE = 2.5f

    @Volatile
    private var engine: OfflineTts? = null

    private val lock = Any()

    @Synchronized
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
        val ref = loadReference(ctx, outError) ?: return null
        return runCatching {
            val gen = GenerationConfig(
                speed = speed,
                referenceAudio = ref.first,
                referenceSampleRate = ref.second,
                referenceText = ref.third,
                numSteps = NUM_STEPS
            )
            val audio = e.generateWithConfig(t, gen)
            if (audio.samples.isEmpty()) {
                outError("合成结果为空")
                return null
            }
            val sr = audio.sampleRate.takeIf { it > 0 } ?: 24000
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
                        zipvoice = OfflineTtsZipVoiceModelConfig(
                            tokens = "$ASSET_DIR/$TOKENS",
                            encoder = "$ASSET_DIR/$ENCODER",
                            decoder = "$ASSET_DIR/$DECODER",
                            vocoder = "$ASSET_DIR/$VOCODER",
                            lexicon = "$ASSET_DIR/$LEXICON",
                            guidanceScale = GUIDANCE_SCALE
                        ),
                        numThreads = NUM_THREADS,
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

    /** 参考音频目录：优先用应用私有目录下的 tts/，可覆盖而不必重新打包；否则回退到 assets。 */
    private fun refDir(ctx: Context): File? {
        val d = File(ctx.filesDir, ASSET_DIR)
        return if (File(d, REF_WAV).isFile && File(d, REF_TXT).isFile) d else null
    }

    private fun readRef(ctx: Context, name: String): ByteArray {
        val d = refDir(ctx)
        return if (d != null) File(d, name).readBytes()
        else ctx.assets.open("$ASSET_DIR/$name").use { it.readBytes() }
    }

    /** 参考音频（16-bit PCM WAV）与对应文本，音色由此决定。 */
    private fun loadReference(ctx: Context, outError: (String) -> Unit): Triple<FloatArray, Int, String>? {
        return try {
            val bytes = readRef(ctx, REF_WAV)
            val text = readRef(ctx, REF_TXT).toString(Charsets.UTF_8).trim()
            val parsed = parseWav(bytes) ?: run {
                outError("参考音频格式不支持")
                return null
            }
            Triple(parsed.first, parsed.second, text)
        } catch (t: Throwable) {
            outError("参考音频读取失败：${t.javaClass.simpleName}: ${t.message}")
            null
        }
    }

    /** 只接受 16-bit PCM 单/双声道 WAV，返回 (单声道采样, 采样率)。 */
    private fun parseWav(b: ByteArray): Pair<FloatArray, Int>? {
        if (b.size < 44) return null
        if (String(b, 0, 4, Charsets.US_ASCII) != "RIFF") return null
        if (String(b, 8, 4, Charsets.US_ASCII) != "WAVE") return null
        fun le16(o: Int) = (b[o].toInt() and 0xff) or ((b[o + 1].toInt() and 0xff) shl 8)
        fun le32(o: Int) = le16(o) or (le16(o + 2) shl 16)
        var p = 12
        var channels = 1
        var rate = 24000
        var bits = 16
        var dataOff = -1
        var dataLen = 0
        while (p + 8 <= b.size) {
            val id = String(b, p, 4, Charsets.US_ASCII)
            val size = le32(p + 4)
            val body = p + 8
            when (id) {
                "fmt " -> {
                    channels = le16(body + 2)
                    rate = le32(body + 4)
                    bits = le16(body + 14)
                }
                "data" -> {
                    dataOff = body
                    dataLen = minOf(size, b.size - body)
                }
            }
            if (id == "data") break
            p = body + size + (size % 2)
        }
        if (dataOff < 0 || bits != 16 || channels < 1) return null
        val frames = dataLen / (2 * channels)
        if (frames <= 0) return null
        val out = FloatArray(frames)
        var o = dataOff
        for (i in 0 until frames) {
            var acc = 0
            for (c in 0 until channels) {
                val v = (b[o].toInt() and 0xff) or (b[o + 1].toInt() shl 8)
                acc += v
                o += 2
            }
            out[i] = (acc.toFloat() / channels / 32768f).coerceIn(-1f, 1f)
        }
        return out to rate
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
