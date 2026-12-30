package com.tideisle.core.audio

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 程序化氛围素材合成。
 *
 * 素材不打包二进制：运行时按纹理合成一段 12 秒的循环片段写进缓存目录，
 * 由 Media3 循环播放。
 *
 * 合成遵守三条规矩：
 * 1. 采样率 44.1kHz，高频细节留在 8kHz 以上，不要一阶低通一刀切；
 * 2. 调制源的周期取循环长度的整数倍，循环点相位连续；
 * 3. 离散事件显式排在时间轴上，起点离边界有余量，尾巴在边界前收干净。
 */
internal object SyntheticAudio {

    /** 采样率。 */
    const val SAMPLE_RATE: Int = AUDIO_SAMPLE_RATE

    /** 循环片段长度（秒）。 */
    const val LOOP_SECONDS: Int = AUDIO_LOOP_SECONDS

    /**
     * 合成一段可无缝循环的单声道 PCM。
     *
     * @param texture 纹理类型。
     * @param seed 随机种子。同一个种子永远得到同一段素材，避免每次启动音色变化。
     * @param variant 同一条氛围里不同层的区分标记，参与参数与随机源。
     */
    fun render(texture: SyntheticTexture, seed: Int, variant: Int = 0): ShortArray {
        val n = SAMPLE_RATE * LOOP_SECONDS
        val params = RenderParams(seed, variant)
        val buffer = Textures.build(texture, params, n)
        return toPcm(buffer, targetPeak(texture))
    }

    /**
     * 每种纹理的峰值目标。
     *
     * 统一归一化到同一个峰值，听感上所有素材一样响；
     * 而且白噪这种满频素材跟棕噪用同一个峰值，明显过响。
     */
    private fun targetPeak(texture: SyntheticTexture): Float = when (texture) {
        SyntheticTexture.WhiteNoise -> 0.42f
        SyntheticTexture.PinkNoise -> 0.55f
        SyntheticTexture.BrownNoise -> 0.76f
        SyntheticTexture.Rain -> 0.82f
        SyntheticTexture.RainDrizzle -> 0.60f
        SyntheticTexture.RainDownpour -> 0.85f
        SyntheticTexture.Thunder -> 0.80f
        SyntheticTexture.Waves -> 0.84f
        SyntheticTexture.SurfBreak -> 0.78f
        SyntheticTexture.Wind -> 0.72f
        SyntheticTexture.WindGust -> 0.74f
        SyntheticTexture.Fire -> 0.80f
        SyntheticTexture.FireCrackle -> 0.70f
        SyntheticTexture.Stream -> 0.74f
        SyntheticTexture.StreamSplash -> 0.70f
        SyntheticTexture.Insects -> 0.68f
        SyntheticTexture.Frogs -> 0.66f
        SyntheticTexture.RoomTone -> 0.26f
        SyntheticTexture.PaperRustle -> 0.52f
        SyntheticTexture.BreathCue -> 0.45f
    }

    /**
     * 去直流、峰值归一化、软限幅，最后转成 16 位 PCM。
     *
     * 残余的直流会让循环点出现台阶，所以先减掉均值；
     * 归一化之后瞬态仍可能顶到 0dBFS，软限幅把超出的部分压回去。
     */
    private fun toPcm(buffer: FloatArray, targetPeak: Float): ShortArray {
        var mean = 0f
        for (value in buffer) mean += value
        mean /= buffer.size
        var peak = 0f
        for (value in buffer) peak = max(peak, abs(value - mean))
        val scale = if (peak > 0f) targetPeak / peak else 1f

        val out = ShortArray(buffer.size)
        for (i in buffer.indices) {
            val value = softLimit((buffer[i] - mean) * scale)
            out[i] = (value * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    /** 写成 16 位 PCM 的 WAV 文件。 */
    fun writeWav(file: File, samples: ShortArray, sampleRate: Int = SAMPLE_RATE) {
        val dataSize = samples.size * 2
        val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt(36 + dataSize)
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(16)
        buffer.putShort(1) // PCM
        buffer.putShort(1) // 单声道
        buffer.putInt(sampleRate)
        buffer.putInt(sampleRate * 2)
        buffer.putShort(2)
        buffer.putShort(16)
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(dataSize)
        samples.forEach { buffer.putShort(it) }
        RandomAccessFile(file, "rw").use { raf ->
            raf.setLength(0)
            raf.write(buffer.array())
        }
    }
}

/** 音量的线性斜坡工具。切换爆音的解法是在零交叉点切换并对音量做 80 毫秒斜坡。 */
internal fun rampVolume(from: Float, to: Float, durationMs: Long, onFrame: (Float) -> Unit): ((() -> Unit) -> Unit) {
    return { done ->
        val steps = max(1, (durationMs / 16L).toInt())
        var step = 0
        fun tick() {
            step++
            val t = (step.toFloat() / steps).coerceIn(0f, 1f)
            onFrame(from + (to - from) * t)
            if (step >= steps) done() else tick()
        }
        tick()
    }
}

/** 把分贝转换成线性音量。 */
fun decibelsToGain(db: Double): Float = (10.0.pow(db / 20.0)).toFloat()

/** 把线性音量转换成分贝。 */
fun gainToDecibels(gain: Float): Double = 20.0 * kotlin.math.log10(max(gain, 1e-6f).toDouble())

/** 把 [value] 限制在 [minValue] 与 [maxValue] 之间。 */
internal fun clamp(value: Float, minValue: Float, maxValue: Float): Float = min(max(value, minValue), maxValue)
