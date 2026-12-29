package com.tideisle.core.audio

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.tanh

/** 一圈的角度。 */
internal const val TAU = 6.2831855f

/** 半个圆周的角度。 */
internal const val PI_F = 3.1415927f

/**
 * 采样率。
 *
 * 原来用 32kHz，奈奎斯特频率只有 16kHz，高频细节先丢了一半，
 * 再被一阶低通削一次，听着就是"糊"。44.1kHz 把这段空间还回来。
 */
internal const val AUDIO_SAMPLE_RATE = 44100

/** 循环长度（秒）。 */
internal const val AUDIO_LOOP_SECONDS = 12

/** 循环长度（采样）。 */
internal const val AUDIO_LOOP_SAMPLES = AUDIO_SAMPLE_RATE * AUDIO_LOOP_SECONDS

/**
 * 确定性伪随机数（xorshift32）。
 *
 * 不用 kotlin.random 是为了保证同一个 seed 在任何设备、任何 Kotlin 版本上
 * 都得到完全相同的一段素材：素材会缓存成文件，跨设备不一致时很难排查。
 */
internal class Rng(seed: Int) {

    private var s: Int = if (seed == 0) 0x1B873593.toInt() else seed

    /** 下一个 32 位随机数。 */
    fun nextInt(): Int {
        var x = s
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        s = x
        return x
    }

    /** [0,1) 的浮点数。 */
    fun nextFloat(): Float = (nextInt() ushr 8) / 16777216f

    /** [min,max) 的浮点数。 */
    fun range(min: Float, max: Float): Float = min + (max - min) * nextFloat()

    /** [0,bound) 的整数。 */
    fun below(bound: Int): Int = if (bound <= 0) 0 else (nextInt() ushr 1) % bound
}

/**
 * 滤波器接口。
 *
 * 状态放在数组里，是为了在"环形"处理时把末态原样交给下一遍：
 * 滤波器是有记忆的，循环点上的连续性全靠这个状态对得上。
 */
internal interface Filter {

    /** 内部状态。 */
    val state: FloatArray

    /** 处理一个采样。[index] 是采样在循环中的位置，供时变系数使用。 */
    fun process(x: Float, index: Int): Float
}

/**
 * 双二阶滤波器（RBJ cookbook）。
 *
 * 用它而不是一阶低通，是因为一阶只有 6dB/oct 的滚降：
 * 想压掉 8kHz 以上，必然把 2kHz 以上的有效细节一起削掉，
 * 那正是原来所有纹理听着一样糊的根因。
 */
internal class Biquad(private val sampleRate: Int = AUDIO_SAMPLE_RATE) : Filter {

    /** x1 x2 y1 y2。 */
    override val state = FloatArray(4)

    private var b0 = 1f
    private var b1 = 0f
    private var b2 = 0f
    private var a1 = 0f
    private var a2 = 0f

    /** 低通。 */
    fun lowpass(fc: Float, q: Float = 0.7071f) {
        val w = TAU * fc / sampleRate
        val c = cos(w)
        val alpha = sin(w) / (2f * q)
        val a0 = 1f + alpha
        b0 = (1f - c) / 2f / a0
        b1 = (1f - c) / a0
        b2 = b0
        a1 = -2f * c / a0
        a2 = (1f - alpha) / a0
    }

    /** 高通。 */
    fun highpass(fc: Float, q: Float = 0.7071f) {
        val w = TAU * fc / sampleRate
        val c = cos(w)
        val alpha = sin(w) / (2f * q)
        val a0 = 1f + alpha
        b0 = (1f + c) / 2f / a0
        b1 = -(1f + c) / a0
        b2 = b0
        a1 = -2f * c / a0
        a2 = (1f - alpha) / a0
    }

    /** 带通，峰值增益为 1。 */
    fun bandpass(fc: Float, q: Float) {
        val w = TAU * fc / sampleRate
        val c = cos(w)
        val alpha = sin(w) / (2f * q)
        val a0 = 1f + alpha
        b0 = alpha / a0
        b1 = 0f
        b2 = -b0
        a1 = -2f * c / a0
        a2 = (1f - alpha) / a0
    }

    /** 峰值均衡：给某个频段加一顶帽子。 */
    fun peaking(fc: Float, q: Float, gainDb: Float) {
        val amp = 10f.pow(gainDb / 40f)
        val w = TAU * fc / sampleRate
        val c = cos(w)
        val alpha = sin(w) / (2f * q)
        val a0 = 1f + alpha / amp
        b0 = (1f + alpha * amp) / a0
        b1 = -2f * c / a0
        b2 = (1f - alpha * amp) / a0
        a1 = -2f * c / a0
        a2 = (1f - alpha / amp) / a0
    }

    /**
     * 一阶全通：幅度响应是平的，只改相位。
     *
     * 用它把白噪声变成严格周期的序列：幅度不变，频谱还是平的，
     * 但首尾两个采样接得上。
     */
    fun allpass(a: Float) {
        b0 = a
        b1 = 1f
        b2 = 0f
        a1 = a
        a2 = 0f
    }

    override fun process(x: Float, index: Int): Float {
        val y = b0 * x + b1 * state[0] + b2 * state[1] - a1 * state[2] - a2 * state[3]
        state[3] = state[2]
        state[2] = y
        state[1] = state[0]
        state[0] = x
        return y
    }
}

/**
 * 一阶低通。
 *
 * 只用在很低的频段（屋檐闷响、远处海面），那里听不出相位失真，
 * 用便宜的结构省下 CPU。
 */
internal class OnePoleLp(private val sampleRate: Int = AUDIO_SAMPLE_RATE) : Filter {

    override val state = FloatArray(1)

    private var a = 0f

    /** 设置截止频率。 */
    fun setCutoff(fc: Float) {
        a = 1f - exp(-TAU * fc / sampleRate)
    }

    override fun process(x: Float, index: Int): Float {
        val y = state[0] + a * (x - state[0])
        state[0] = y
        return y
    }
}

/**
 * 粉噪滤波器（Paul Kellet 的七系数近似）。
 *
 * 每倍频程等能量，比三个一阶极点串出来的 -3dB/oct 平坦得多。
 */
internal class PinkFilter : Filter {

    override val state = FloatArray(7)

    override fun process(x: Float, index: Int): Float {
        val b0 = 0.99886f * state[0] + x * 0.0555179f
        val b1 = 0.99332f * state[1] + x * 0.0750759f
        val b2 = 0.96900f * state[2] + x * 0.1538520f
        val b3 = 0.86650f * state[3] + x * 0.3104856f
        val b4 = 0.55000f * state[4] + x * 0.5329522f
        val b5 = -0.7616f * state[5] - x * 0.0168980f
        val out = b0 + b1 + b2 + b3 + b4 + b5 + state[6] + x * 0.5362f
        state[6] = x * 0.115926f
        state[0] = b0
        state[1] = b1
        state[2] = b2
        state[3] = b3
        state[4] = b4
        state[5] = b5
        return out
    }
}

/**
 * 棕噪滤波器：漏极点的积分器，-6dB/oct。
 *
 * 漏系数取 0.008：拐点压到 55Hz 上下，低频很沉，
 * 也让棕噪和室内底噪、远雷这些同样偏低的素材拉开距离。
 */
internal class BrownFilter : Filter {

    override val state = FloatArray(1)

    override fun process(x: Float, index: Int): Float {
        val last = (state[0] + 0.008f * x) / 1.008f
        state[0] = last
        return last * 3.5f
    }
}

/**
 * 系数随时间变化的滤波器。
 *
 * 阵风时截止频率要慢慢移动，风声才有呼吸感；
 * 系数每隔若干采样重算一次，既跟得上变化又不至于每点都算三角函数。
 */
internal class SweepingBiquad(
    private val sampleRate: Int = AUDIO_SAMPLE_RATE,
    private val updateEvery: Int = 64,
    private val updater: (Biquad, Int) -> Unit,
) : Filter {

    private val biquad = Biquad(sampleRate)

    override val state: FloatArray get() = biquad.state

    override fun process(x: Float, index: Int): Float {
        if (index % updateEvery == 0) updater(biquad, index)
        return biquad.process(x, index)
    }
}

/**
 * 环形滤波：跑两遍，第二遍继承第一遍的末态。
 *
 * 滤波器是有记忆的。只跑一遍的话，开头的历史是零、末尾的历史却是整段信号，
 * 循环回到起点时波形会跳一下。把末态当初态再跑一遍，
 * 第二遍就等价于对"首尾相接的环形序列"做滤波，循环点听不出接缝。
 */
internal fun filterPeriodic(input: FloatArray, make: () -> Filter): FloatArray {
    val warm = make()
    for (i in input.indices) warm.process(input[i], i)
    val filter = make()
    warm.state.copyInto(filter.state)
    val out = FloatArray(input.size)
    for (i in input.indices) out[i] = filter.process(input[i], i)
    return out
}

/**
 * 循环内的周期调制。
 *
 * 频率取循环长度的整数分之一：12 秒里正好走完整数个周期，
 * 循环回起点时相位连续，不会因为调制源自己制造接缝。
 */
internal fun cycleLfo(t: Float, cycles: Int, phase: Float = 0f): Float =
    sin(TAU * cycles * t / AUDIO_LOOP_SECONDS + phase)

/**
 * 把频率对齐到循环基频的整数倍。
 *
 * 振荡器只要频率是基频的整数倍，首尾就相位连续；
 * 量化误差不到 0.05Hz，听不出来。
 */
internal fun quantize(freq: Float): Float = round(freq * AUDIO_LOOP_SECONDS) / AUDIO_LOOP_SECONDS

/** 取小数部分。 */
internal fun frac(x: Float): Float = x - floor(x)

/**
 * 随机相位叠加的平滑起伏。
 *
 * 只用一个正弦，调制会像节拍器一样死板；
 * 叠若干个整数倍频的正弦（随机相位）就得到自然的阵风与涌浪，
 * 而且依然是严格周期的。输出归一化到 [-1,1]，免得调用方拿它去算频率时算出负数。
 */
internal class SmoothCycle(rng: Rng, private val harmonics: Int = 10) {

    private val amps = FloatArray(harmonics + 1)
    private val phases = FloatArray(harmonics + 1)
    private val norm: Float

    init {
        var sum = 0f
        for (k in 1..harmonics) {
            amps[k] = 1f / k
            phases[k] = rng.nextFloat() * TAU
            sum += amps[k]
        }
        norm = if (sum > 0f) 1f / sum else 1f
    }

    /** 循环内 [t] 秒处的起伏，范围在 [-1,1]。 */
    fun at(t: Float): Float {
        var sum = 0f
        for (k in 1..harmonics) {
            sum += amps[k] * sin(TAU * k * t / AUDIO_LOOP_SECONDS + phases[k])
        }
        return sum * norm
    }
}

/**
 * 在时间轴上排离散事件（雨滴、爆裂、气泡）。
 *
 * 每个事件占一格、格内随机取点，避免事件挤成一团；
 * 起点与尾巴都离循环边界有一段距离，循环点上只剩连续的底噪，
 * 不会被瞬态切断。
 */
internal fun scheduleEvents(
    n: Int,
    rng: Rng,
    count: Int,
    margin: Int,
    block: (start: Int, rng: Rng, limit: Int) -> Unit,
) {
    if (count <= 0) return
    val usable = n - 2 * margin
    if (usable <= 0) return
    val cell = maxOf(1, usable / count)
    for (i in 0 until count) {
        val start = margin + i * cell + rng.below(cell)
        block(start, rng, n - margin)
    }
}

/**
 * 软限幅。
 *
 * 峰值归一化只能保证不削波，瞬态叠在一起仍然可能顶到 0dBFS。
 * 这里用 tanh 软膝把超出的部分压回去：超过膝点的采样渐近地靠近上限，
 * 不会像硬削波那样糊成方波。
 */
internal fun softLimit(x: Float, knee: Float = 0.8f): Float {
    val a = abs(x)
    if (a <= knee) return x
    val room = 1f - knee
    val limited = knee + room * tanh((a - knee) / room)
    return if (x < 0f) -limited else limited
}
