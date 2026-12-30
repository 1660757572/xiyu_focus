package com.tideisle.core.audio

import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * 一次合成用到的参数。
 *
 * 同一条氛围的不同层必须听起来不一样，所以参数不写死：
 * 从 seed 与 variant 派生出抖动，频带中心、事件密度、载波频率都会跟着变。
 */
internal class RenderParams(seed: Int, variant: Int) {

    /** 素材内容用的随机源。 */
    val rng = Rng(mix(seed, variant, 0x2C1B3C6D))

    private val paramRng = Rng(mix(seed, variant, 0x51ED2701))

    /** 频带中心抖动，0.93 到 1.07。 */
    val bandJitter = paramRng.range(0.93f, 1.07f)

    /** 事件密度抖动，0.8 到 1.25。 */
    val density = paramRng.range(0.8f, 1.25f)

    /** 载波频率抖动，0.95 到 1.05。 */
    val pitchJitter = paramRng.range(0.95f, 1.05f)

    /** 相位抖动。 */
    val phase = paramRng.nextFloat() * TAU

    private companion object {
        /** 把 seed 与 variant 揉成一个稳定的整数。 */
        fun mix(seed: Int, variant: Int, salt: Int): Int {
            var h = seed * 0x9E3779B1.toInt()
            h = h xor (variant * 0x85EBCA6B.toInt())
            h = h xor salt
            h = h xor (h ushr 16)
            h *= 0x7FEB352D.toInt()
            h = h xor (h ushr 15)
            return if (h == 0) 1 else h
        }
    }
}

/**
 * 氛围纹理的合成配方。
 *
 * 每种纹理都是三样东西的组合：
 * 底噪决定"是什么"（频谱形状），调制决定"怎么变化"（包络），
 * 离散事件决定"有什么细节"（雨滴、爆裂、气泡）。
 *
 * 底噪用双二阶滤波器塑形，调制用循环内整数周期的正弦，
 * 事件显式排在时间轴上，起点离循环边界有余量、尾巴在边界前收干净。
 */
internal object Textures {

    /** 按纹理合成一段长度为 [n] 的浮点素材。 */
    fun build(texture: SyntheticTexture, params: RenderParams, n: Int): FloatArray = when (texture) {
        SyntheticTexture.WhiteNoise -> whiteNoise(params, n)
        SyntheticTexture.PinkNoise -> pinkNoise(params, n)
        SyntheticTexture.BrownNoise -> brownNoise(params, n)
        SyntheticTexture.Rain -> rain(params, n)
        SyntheticTexture.RainDrizzle -> rainDrizzle(params, n)
        SyntheticTexture.RainDownpour -> rainDownpour(params, n)
        SyntheticTexture.Thunder -> thunder(params, n)
        SyntheticTexture.Waves -> waves(params, n)
        SyntheticTexture.SurfBreak -> surfBreak(params, n)
        SyntheticTexture.Wind -> wind(params, n)
        SyntheticTexture.WindGust -> windGust(params, n)
        SyntheticTexture.Fire -> fire(params, n)
        SyntheticTexture.FireCrackle -> fireCrackle(params, n)
        SyntheticTexture.Stream -> stream(params, n)
        SyntheticTexture.StreamSplash -> streamSplash(params, n)
        SyntheticTexture.Insects -> insects(params, n)
        SyntheticTexture.Frogs -> frogs(params, n)
        SyntheticTexture.RoomTone -> roomTone(params, n)
        SyntheticTexture.PaperRustle -> paperRustle(params, n)
        SyntheticTexture.BreathCue -> breathCue(params, n)
    }

    // ---- 纯噪声类：干净、不加事件 ----

    /**
     * 白噪：平坦频谱。
     *
     * 噪声本身是随机的，首尾两个采样互不相干；再过一级全通，
     * 把序列变成以循环长度为周期的环（全通的幅度响应是平的，频谱不受影响），
     * 循环点两侧也是连续的相邻采样。
     */
    private fun whiteNoise(params: RenderParams, n: Int): FloatArray {
        val noise = noiseBuffer(params, n)
        return filterPeriodic(noise) { Biquad().apply { allpass(0.62f) } }
    }

    /**
     * 粉噪：每倍频程等能量。
     *
     * Kellet 的近似在 100Hz 附近偏胖，垫一个负增益把它压平，
     * "每倍频程等能量"才说得过去。
     */
    private fun pinkNoise(params: RenderParams, n: Int): FloatArray {
        val noise = noiseBuffer(params, n)
        val pink = filterPeriodic(noise) { PinkFilter() }
        return filterPeriodic(pink) {
            Biquad().apply { peaking(95f, 0.8f, -6f) }
        }
    }

    /** 棕噪：低频为主，-6dB/oct。 */
    private fun brownNoise(params: RenderParams, n: Int): FloatArray {
        val noise = noiseBuffer(params, n)
        return filterPeriodic(noise) { BrownFilter() }
    }

    // ---- 雨 ----

    /**
     * 细雨：宽带雨幕 + 稀疏雨滴 + 屋檐下的低频闷响。
     *
     * 雨幕的"沙沙"在 2k-8k，原来的一阶低通把这段一起削掉了，
     * 所以只留低频闷响，听着就是一团糊。
     */
    private fun rain(params: RenderParams, n: Int): FloatArray {
        val out = FloatArray(n)
        val curtain = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { highpass(430f * params.bandJitter, 0.7071f) }
        }
        val hiss = filterPeriodic(curtain) {
            Biquad().apply { peaking(3300f * params.bandJitter, 1.2f, 5f) }
        }
        // 雨幕在 8kHz 以上是往下滑的，不是一路亮到 22kHz；
        // 这里给一个很缓的滚降，别让雨声听着像一段白噪。
        val rolled = filterPeriodic(hiss) {
            Biquad().apply { lowpass(7000f, 0.7f) }
        }
        val rumble = filterPeriodic(noiseBuffer(params, n)) {
            OnePoleLp().apply { setCutoff(175f) }
        }
        for (i in 0 until n) {
            out[i] = rolled[i] * 1.15f + rumble[i] * 2.4f
        }
        scheduleEvents(n, params.rng, (44 * params.density).toInt(), n / 8) { start, rng, limit ->
            addResonantClick(
                out, start, limit, rng,
                freq = rng.range(1500f, 5200f),
                q = rng.range(9f, 20f),
                decayMs = rng.range(8f, 26f),
                amp = rng.range(0.25f, 0.6f),
            )
        }
        return out
    }

    /**
     * 细雨的事件层：稀疏的雨滴加一层很薄的雨帘。
     *
     * 和雨幕层分成两段素材，是为了让同一条氛围的层与层之间听得出来差别。
     */
    private fun rainDrizzle(params: RenderParams, n: Int): FloatArray {
        val out = FloatArray(n)
        val curtain = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { highpass(1100f * params.bandJitter, 0.7071f) }
        }
        val rolled = filterPeriodic(curtain) {
            Biquad().apply { lowpass(8000f, 0.7f) }
        }
        // 雨帘压得很轻，这一层靠的是雨滴本身
        for (i in 0 until n) {
            out[i] = rolled[i] * 0.09f
        }
        scheduleEvents(n, params.rng, (24 * params.density).toInt(), n / 8) { start, rng, limit ->
            addResonantClick(
                out, start, limit, rng,
                freq = rng.range(1900f, 6100f),
                q = rng.range(13f, 26f),
                decayMs = rng.range(12f, 38f),
                amp = rng.range(0.7f, 1.3f),
            )
        }
        return out
    }

    /** 暴雨：雨幕更宽更亮，低频轰鸣更重，雨点更密。 */
    private fun rainDownpour(params: RenderParams, n: Int): FloatArray {
        val out = FloatArray(n)
        val sheet = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { highpass(240f * params.bandJitter, 0.7071f) }
        }
        val rolled = filterPeriodic(sheet) {
            Biquad().apply { lowpass(7500f, 0.7f) }
        }
        val bright = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { peaking(5200f * params.bandJitter, 0.9f, 4f) }
        }
        val brightRolled = filterPeriodic(bright) {
            Biquad().apply { lowpass(9000f, 0.7f) }
        }
        val rumble = filterPeriodic(noiseBuffer(params, n)) {
            OnePoleLp().apply { setCutoff(210f) }
        }
        for (i in 0 until n) {
            out[i] = rolled[i] * 0.95f + brightRolled[i] * 0.4f + rumble[i] * 3.4f
        }
        scheduleEvents(n, params.rng, (120 * params.density).toInt(), n / 10) { start, rng, limit ->
            addResonantClick(
                out, start, limit, rng,
                freq = rng.range(900f, 4600f),
                q = rng.range(7f, 18f),
                decayMs = rng.range(6f, 22f),
                amp = rng.range(0.2f, 0.5f),
            )
        }
        return out
    }

    /**
     * 远雷：低频隆隆加一次宽频的破裂。
     *
     * 每一响雷都是一件排在时间轴上的事件：起点离边界有一段距离，
     * 尾巴在边界前收干净，循环点上不会把雷声截断。
     */
    private fun thunder(params: RenderParams, n: Int): FloatArray {
        val out = FloatArray(n)
        val rumble = filterPeriodic(noiseBuffer(params, n)) {
            OnePoleLp().apply { setCutoff(140f) }
        }
        val crack = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { bandpass(260f, 1.2f) }
        }
        // 远处的雷不全是低频，中频那一段滚动才是"雷"和"棕噪"的区别
        val mid = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { bandpass(430f, 0.8f) }
        }
        // 远处一直有一点低频在滚，不是每一秒才响一次雷
        for (i in 0 until n) {
            out[i] = rumble[i] * 0.9f + mid[i] * 0.25f
        }
        scheduleEvents(n, params.rng, 3, AUDIO_LOOP_SAMPLES / 5) { start, rng, limit ->
            val durMs = min(rng.range(2600f, 4200f), roomMs(start, limit))
            val len = min(limit - start, (AUDIO_SAMPLE_RATE * durMs / 1000f).toInt())
            val attack = (AUDIO_SAMPLE_RATE * 0.18f).toInt()
            for (i in 0 until len) {
                val x = i.toFloat() / len
                // 隆隆声不是一条平滑的衰减线，中间会有两三次起伏
                val bumps = 1f + 0.55f * sin(TAU * 3f * x + params.phase) * exp(-x * 2.2f)
                val env = if (i < attack) {
                    i.toFloat() / attack
                } else {
                    exp(-(i - attack).toFloat() / AUDIO_SAMPLE_RATE * 1.6f)
                }
                val body = rumble[(start + i) % n] * env * bumps
                val roll = mid[(start + i) % n] * env * bumps
                val snap = if (i < 900) crack[(start + i) % n] * (1f - i / 900f) * 0.8f else 0f
                out[start + i] += body * 3.2f + roll * 2.4f + snap
            }
        }
        return out
    }

    // ---- 水体 ----

    /**
     * 潮汐：周期性涌浪 + 泡沫碎响 + 远处的低频海面声。
     *
     * 浪的涨落用 12 秒里整数个周期的包络驱动，泡沫比浪头晚半拍到达；
     * 远处的海面声是一直在的低频，与近处的浪分开。
     */
    private fun waves(params: RenderParams, n: Int): FloatArray {
        val out = FloatArray(n)
        val body = filterPeriodic(noiseBuffer(params, n)) {
            OnePoleLp().apply { setCutoff(230f) }
        }
        val foam = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { bandpass(2600f * params.bandJitter, 0.8f) }
        }
        val far = filterPeriodic(noiseBuffer(params, n)) {
            OnePoleLp().apply { setCutoff(120f) }
        }
        for (i in 0 until n) {
            val t = i.toFloat() / AUDIO_SAMPLE_RATE
            val swell = swellEnvelope(t, 3, params.phase)
            val foamEnv = swellEnvelope(t, 6, params.phase + 0.9f)
            out[i] = body[i] * (0.35f + 1.5f * swell) + foam[i] * 0.55f * foamEnv + far[i] * 2.2f
        }
        return out
    }

    /**
     * 礁石拍岸：碎浪打上来的那一下。
     *
     * 和涌浪底噪分开：这里是事件，带通中心随浪头由低扫到高再落回来。
     */
    private fun surfBreak(params: RenderParams, n: Int): FloatArray {
        val out = FloatArray(n)
        val foam = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { highpass(2200f * params.bandJitter, 0.7071f) }
        }
        val thud = filterPeriodic(noiseBuffer(params, n)) {
            OnePoleLp().apply { setCutoff(180f) }
        }
        // 碎浪之间海面并没有安静下来，留一层很轻的底
        for (i in 0 until n) {
            out[i] = foam[i] * 0.08f + thud[i] * 0.5f
        }
        scheduleEvents(n, params.rng, 3, AUDIO_LOOP_SAMPLES / 4) { start, rng, limit ->
            val durMs = min(rng.range(1600f, 2600f), roomMs(start, limit))
            val len = min(limit - start, (AUDIO_SAMPLE_RATE * durMs / 1000f).toInt())
            val sweep = Biquad()
            val local = Rng(rng.nextInt())
            for (i in 0 until len) {
                val x = i.toFloat() / len
                // 中心频率先上滑再回落，模拟浪头卷上来再塌下去
                val center = 380f + 2700f * sin(PI_F * x).pow(0.7f)
                if (i % 64 == 0) sweep.bandpass(center, 0.9f)
                val env = sin(PI_F * x).pow(0.6f)
                val surge = sweep.process(local.nextFloat() * 2f - 1f, i)
                val splash = foam[(start + i) % n] * 0.35f
                val weight = thud[(start + i) % n] * 1.6f
                out[start + i] += (surge * 1.6f + splash) * env + weight * env * 0.5f
            }
        }
        return out
    }

    /**
     * 溪流：1k-4k 的带通水声 + 频率上滑的气泡。
     *
     * 水声分两段：700Hz 附近是水的厚度，2kHz 附近是飞溅的细碎。
     */
    private fun stream(params: RenderParams, n: Int): FloatArray {
        val out = FloatArray(n)
        val water = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { bandpass(2200f * params.bandJitter, 0.6f) }
        }
        val body = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { bandpass(700f, 0.7f) }
        }
        val sparkle = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { highpass(5200f * params.bandJitter, 0.7071f) }
        }
        for (i in 0 until n) {
            out[i] = water[i] * 1.7f + body[i] * 1.1f + sparkle[i] * 0.16f
        }
        scheduleEvents(n, params.rng, (26 * params.density).toInt(), n / 8) { start, rng, limit ->
            addBubble(out, start, limit, rng, rng.range(520f, 1500f), rng.range(0.3f, 0.7f))
        }
        return out
    }

    /** 石间水花：几声溅水，宽带而亮，和溪流底噪分得开。 */
    private fun streamSplash(params: RenderParams, n: Int): FloatArray {
        val out = FloatArray(n)
        val bed = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { bandpass(1800f * params.bandJitter, 0.6f) }
        }
        for (i in 0 until n) {
            out[i] = bed[i] * 0.22f
        }
        scheduleEvents(n, params.rng, 11, AUDIO_LOOP_SAMPLES / 4) { start, rng, limit ->
            val durMs = rng.range(180f, 420f)
            val len = min(limit - start, (AUDIO_SAMPLE_RATE * durMs / 1000f).toInt())
            val sweep = Biquad()
            val local = Rng(rng.nextInt())
            for (i in 0 until len) {
                val x = i.toFloat() / len
                if (i % 64 == 0) sweep.bandpass(900f + 3200f * x, 0.9f)
                val env = (1f - exp(-x * 14f)) * exp(-x * 3.4f)
                out[start + i] += sweep.process(local.nextFloat() * 2f - 1f, i) * env * 1.5f
            }
        }
        return out
    }

    // ---- 风 ----

    /**
     * 林风：带通噪声，阵风时截止频率缓慢移动，偶尔出现口哨共振。
     *
     * 风的"呜"来自管腔共振，频率窄；风的主体则是被吹动的树叶沙沙声，
     * 两者要分开做，混在一起就成了普通噪声。
     */
    private fun wind(params: RenderParams, n: Int): FloatArray {
        val out = FloatArray(n)
        val gust = SmoothCycle(params.rng, 9)
        val band = filterPeriodic(noiseBuffer(params, n)) {
            SweepingBiquad { b, i ->
                val t = i.toFloat() / AUDIO_SAMPLE_RATE
                // 中心频率必须夹在正数范围里：负频率会让带通系数失去稳定性，
                // 整段素材塌成一个几赫兹的慢振荡。
                val center = (320f + 900f * (0.5f + 0.5f * gust.at(t)))
                    .coerceIn(240f, 1400f)
                b.bandpass(center * params.bandJitter, 0.7f)
            }
        }
        val low = filterPeriodic(noiseBuffer(params, n)) {
            OnePoleLp().apply { setCutoff(150f) }
        }
        for (i in 0 until n) {
            val t = i.toFloat() / AUDIO_SAMPLE_RATE
            val strength = 0.45f + 0.55f * (0.5f + 0.5f * gust.at(t))
            out[i] = band[i] * 2.2f * strength + low[i] * 2.6f
        }
        scheduleEvents(n, params.rng, 3, AUDIO_LOOP_SAMPLES / 5) { start, rng, limit ->
            addWhistle(out, start, limit, rng, rng.range(900f, 2300f), rng.range(0.35f, 0.8f))
        }
        return out
    }

    /** 阵风与叶响：一阵风推过树冠，缝隙里带口哨。 */
    private fun windGust(params: RenderParams, n: Int): FloatArray {
        val out = FloatArray(n)
        val leaves = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { highpass(2600f * params.bandJitter, 0.7071f) }
        }
        val leavesRolled = filterPeriodic(leaves) {
            Biquad().apply { lowpass(9000f, 0.7f) }
        }
        val body = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { bandpass(520f, 0.8f) }
        }
        // 阵风之间林子里的风没有停
        for (i in 0 until n) {
            out[i] = leavesRolled[i] * 0.05f + body[i] * 0.22f
        }
        scheduleEvents(n, params.rng, 4, AUDIO_LOOP_SAMPLES / 5) { start, rng, limit ->
            val durMs = min(rng.range(1600f, 2600f), roomMs(start, limit))
            val len = min(limit - start, (AUDIO_SAMPLE_RATE * durMs / 1000f).toInt())
            for (i in 0 until len) {
                val x = i.toFloat() / len
                val env = sin(PI_F * x).pow(0.8f)
                out[start + i] += (body[(start + i) % n] * 1.8f + leavesRolled[(start + i) % n] * 1.1f) * env
            }
        }
        scheduleEvents(n, params.rng, 2, AUDIO_LOOP_SAMPLES / 4) { start, rng, limit ->
            addWhistle(out, start, limit, rng, rng.range(1100f, 2500f), rng.range(0.3f, 0.6f))
        }
        return out
    }

    // ---- 火 ----

    /**
     * 篝火：低频火声 + 带共振的爆裂 + 嘶嘶的高频。
     *
     * 爆裂是瞬态，靠"短噪声激励打进高 Q 带通"合成，
     * 这样每一声都有金属般的共振，而不是咔哒的白噪。
     */
    private fun fire(params: RenderParams, n: Int): FloatArray {
        val out = FloatArray(n)
        val roar = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { lowpass(520f * params.bandJitter, 0.7f) }
        }
        val hiss = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { highpass(3600f * params.bandJitter, 0.7071f) }
        }
        val hissRolled = filterPeriodic(hiss) {
            Biquad().apply { lowpass(9000f, 0.7f) }
        }
        for (i in 0 until n) {
            val t = i.toFloat() / AUDIO_SAMPLE_RATE
            val flicker = 0.75f + 0.25f * cycleLfo(t, 7, params.phase)
            out[i] = roar[i] * 2.2f * flicker + hissRolled[i] * 0.22f
        }
        scheduleEvents(n, params.rng, (70 * params.density).toInt(), n / 10) { start, rng, limit ->
            addResonantClick(
                out, start, limit, rng,
                freq = rng.range(700f, 4200f),
                q = rng.range(6f, 16f),
                decayMs = rng.range(4f, 18f),
                amp = rng.range(0.35f, 0.9f),
            )
        }
        return out
    }

    /** 柴火爆裂：密集的亮点，几乎没有低频，好和火焰底噪分开。 */
    private fun fireCrackle(params: RenderParams, n: Int): FloatArray {
        val out = FloatArray(n)
        val hiss = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { highpass(2600f * params.bandJitter, 0.7071f) }
        }
        val hissRolled = filterPeriodic(hiss) {
            Biquad().apply { lowpass(9500f, 0.7f) }
        }
        for (i in 0 until n) {
            out[i] = hissRolled[i] * 0.14f
        }
        scheduleEvents(n, params.rng, (105 * params.density).toInt(), n / 10) { start, rng, limit ->
            addResonantClick(
                out, start, limit, rng,
                freq = rng.range(1100f, 6200f),
                q = rng.range(8f, 22f),
                decayMs = rng.range(3f, 14f),
                amp = rng.range(0.4f, 1f),
            )
        }
        return out
    }

    // ---- 林野 ----

    /**
     * 夏夜虫鸣：4k-5k 的载波脉冲串，底下垫一层夜风。
     *
     * 蝉鸣是"载波 + 脉冲串"：载波频率决定音色，
     * 脉冲重复率决定是哪种虫。三只虫各用一组参数，叠起来才像一片夏夜。
     */
    private fun insects(params: RenderParams, n: Int): FloatArray {
        val out = FloatArray(n)
        val air = filterPeriodic(noiseBuffer(params, n)) {
            OnePoleLp().apply { setCutoff(320f) }
        }
        for (i in 0 until n) {
            out[i] = air[i] * 0.5f
        }
        for (v in 0 until 3) {
            val carrier = quantize(4300f + v * 380f + params.pitchJitter * (v * 90f))
            val rate = quantize(5.6f + v * 1.7f)
            val offset = params.phase + v * 2.1f
            val amp = 0.34f / (v + 1f)
            for (i in 0 until n) {
                val t = i.toFloat() / AUDIO_SAMPLE_RATE
                val u = frac(rate * t + offset / TAU)
                // 高斯形状的脉冲串：蝉鸣是"呜——呜——"地成串
                val d = u - 0.35f
                val pulse = exp(-(d * d) / (2f * 0.055f * 0.055f))
                val tremolo = 0.65f + 0.35f * cycleLfo(t, (rate * 2f).toInt(), offset)
                out[i] += sin(TAU * carrier * t + offset) * pulse * tremolo * amp
            }
        }
        return out
    }

    /** 远处的蛙声：低频脉冲串，成组地叫。 */
    private fun frogs(params: RenderParams, n: Int): FloatArray {
        val out = FloatArray(n)
        val air = filterPeriodic(noiseBuffer(params, n)) {
            OnePoleLp().apply { setCutoff(320f) }
        }
        // 蛙声之间夏夜并没有安静，只是底噪压得很低
        for (i in 0 until n) {
            out[i] = air[i] * 0.35f
        }
        scheduleEvents(n, params.rng, 5, AUDIO_LOOP_SAMPLES / 4) { start, rng, limit ->
            val groupMs = rng.range(420f, 900f)
            val len = min(limit - start, (AUDIO_SAMPLE_RATE * groupMs / 1000f).toInt())
            val croak = quantize(rng.range(78f, 132f))
            val pulseRate = quantize(rng.range(22f, 38f))
            val band = Biquad()
            // 蛙鸣的共振腔在几百赫兹，比雷声高，比风声低
            band.bandpass(rng.range(460f, 760f), 1.6f)
            val soft = Biquad()
            soft.lowpass(1800f, 0.7f)
            for (i in 0 until len) {
                val t = i.toFloat() / AUDIO_SAMPLE_RATE
                val u = frac(pulseRate * t)
                val pulse = if (u < 0.45f) 1f - u / 0.45f else 0f
                val group = sin(PI_F * i.toFloat() / len).pow(0.7f)
                val voice = sin(TAU * croak * t) * pulse * group
                out[start + i] += soft.process(band.process(voice, i), i) * 1.6f
            }
        }
        return out
    }

    // ---- 室内 ----

    /**
     * 室内：极低的房间底噪 + 空调的嗡鸣。
     *
     * 空调声有两条腿：50/60Hz 的电机嗡声，和风扇带出的一层很轻的中频气流。
     */
    private fun roomTone(params: RenderParams, n: Int): FloatArray {
        val out = FloatArray(n)
        val deep = filterPeriodic(noiseBuffer(params, n)) {
            OnePoleLp().apply { setCutoff(95f) }
        }
        val fan = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { bandpass(620f * params.bandJitter, 0.7f) }
        }
        val hum = quantize(60f)
        for (i in 0 until n) {
            val t = i.toFloat() / AUDIO_SAMPLE_RATE
            val humAmp = 0.05f * (0.8f + 0.2f * cycleLfo(t, 2, params.phase))
            // 风扇的中频要听得见，不然室内底噪和棕噪听不出两样
            out[i] = deep[i] * 1.6f + fan[i] * 0.55f +
                sin(TAU * hum * t) * humAmp +
                sin(TAU * hum * 2f * t) * humAmp * 0.45f
        }
        return out
    }

    /** 翻书与纸张摩擦：短促的沙沙声，底下垫一层很轻的房间底噪。 */
    private fun paperRustle(params: RenderParams, n: Int): FloatArray {
        val out = FloatArray(n)
        val room = filterPeriodic(noiseBuffer(params, n)) {
            OnePoleLp().apply { setCutoff(110f) }
        }
        for (i in 0 until n) {
            out[i] = room[i] * 1.4f
        }
        scheduleEvents(n, params.rng, 9, AUDIO_LOOP_SAMPLES / 4) { start, rng, limit ->
            val durMs = rng.range(160f, 380f)
            val len = min(limit - start, (AUDIO_SAMPLE_RATE * durMs / 1000f).toInt())
            val sweep = Biquad()
            val local = Rng(rng.nextInt())
            for (i in 0 until len) {
                val x = i.toFloat() / len
                if (i % 64 == 0) sweep.bandpass(1600f + 4200f * sin(PI_F * x), 0.8f)
                val env = sin(PI_F * x).pow(0.9f)
                out[start + i] += sweep.process(local.nextFloat() * 2f - 1f, i) * env * 1.1f
            }
        }
        return out
    }

    // ---- 特殊 ----

    /**
     * 呼吸引导：一次吸气、一次呼气，都是软噪声的起伏。
     *
     * 两段都排在时间轴中段，起点与终点都离循环边界有一段距离，
     * 循环点上不会把呼吸截断。
     */
    private fun breathCue(params: RenderParams, n: Int): FloatArray {
        val out = FloatArray(n)
        val air = filterPeriodic(noiseBuffer(params, n)) {
            Biquad().apply { bandpass(650f * params.bandJitter, 0.45f) }
        }
        // 呼吸之间也有一点空气声，循环点才不会是一片死寂
        for (i in 0 until n) {
            out[i] = air[i] * 0.04f
        }
        val inhaleStart = (AUDIO_SAMPLE_RATE * 1.1f).toInt()
        val inhaleLen = (AUDIO_SAMPLE_RATE * 2.6f).toInt()
        val exhaleStart = (AUDIO_SAMPLE_RATE * 6.4f).toInt()
        val exhaleLen = (AUDIO_SAMPLE_RATE * 4.8f).toInt()
        for (i in 0 until n) {
            var v = 0f
            if (i in inhaleStart until inhaleStart + inhaleLen) {
                val x = (i - inhaleStart).toFloat() / inhaleLen
                v += air[i] * sin(PI_F * x).pow(0.8f) * 1.2f
            }
            if (i in exhaleStart until exhaleStart + exhaleLen) {
                val x = (i - exhaleStart).toFloat() / exhaleLen
                v += air[i] * sin(PI_F * x).pow(1.3f) * 0.95f
            }
            out[i] = v
        }
        return out
    }

    // ---- 零件 ----

    /** 一段白噪声。 */
    private fun noiseBuffer(params: RenderParams, n: Int): FloatArray {
        val out = FloatArray(n)
        val rng = params.rng
        for (i in 0 until n) {
            out[i] = rng.nextFloat() * 2f - 1f
        }
        return out
    }

    /**
     * 事件还能占用多少时间（毫秒）。
     *
     * 事件必须落在循环尾部之前收干净：按可用时间裁时长，
     * 免得尾巴被硬生生切断，那一下就是一个咔哒声。
     */
    private fun roomMs(start: Int, limit: Int): Float =
        (limit - start).coerceAtLeast(0) / (AUDIO_SAMPLE_RATE / 1000f)

    /**
     * 一个带共振的瞬态。
     *
     * 短促的噪声激励打进带通滤波器，出来的就是"叮"的一下：
     * 雨滴打在窗上、柴火爆裂都是这个做法。
     */
    private fun addResonantClick(
        out: FloatArray,
        start: Int,
        limit: Int,
        rng: Rng,
        freq: Float,
        q: Float,
        decayMs: Float,
        amp: Float,
    ) {
        val len = min(limit - start, (AUDIO_SAMPLE_RATE * decayMs / 1000f).toInt() + 16)
        if (len <= 0) return
        val band = Biquad()
        band.bandpass(freq, q)
        for (i in 0 until len) {
            // 前 8 个采样当激励，之后靠滤波器自己 ringing
            val drive = if (i < 8) (rng.nextFloat() * 2f - 1f) * 4f else 0f
            val env = exp(-i.toFloat() / AUDIO_SAMPLE_RATE / (decayMs / 1000f))
            out[start + i] += band.process(drive, i) * env * amp
        }
    }

    /** 气泡：频率上滑的短促正弦，听起来是"咕噜"一声。 */
    private fun addBubble(out: FloatArray, start: Int, limit: Int, rng: Rng, f0: Float, amp: Float) {
        val durMs = rng.range(26f, 66f)
        val len = min(limit - start, (AUDIO_SAMPLE_RATE * durMs / 1000f).toInt())
        if (len <= 0) return
        val f1 = f0 * rng.range(1.35f, 1.9f)
        var phase = 0f
        for (i in 0 until len) {
            val x = i.toFloat() / len
            val f = f0 + (f1 - f0) * x
            phase += TAU * f / AUDIO_SAMPLE_RATE
            val env = (1f - exp(-x * 12f)) * exp(-x * 3.5f)
            out[start + i] += sin(phase) * env * amp
        }
    }

    /** 口哨共振：窄峰正弦，带一点颤音，音量缓慢起落。 */
    private fun addWhistle(out: FloatArray, start: Int, limit: Int, rng: Rng, freq: Float, durSec: Float) {
        val len = min(limit - start, (AUDIO_SAMPLE_RATE * durSec).toInt())
        if (len <= 0) return
        val vib = rng.range(3f, 7f)
        var phase = 0f
        for (i in 0 until len) {
            val x = i.toFloat() / len
            val f = freq * (1f + 0.012f * sin(TAU * vib * i.toFloat() / AUDIO_SAMPLE_RATE))
            phase += TAU * f / AUDIO_SAMPLE_RATE
            val env = sin(PI_F * x).pow(1.4f)
            out[start + i] += sin(phase) * env * 0.22f
        }
    }

    /**
     * 涌浪包络：起得慢、退得快，每 12 秒正好整数个周期。
     */
    private fun swellEnvelope(t: Float, cycles: Int, phase: Float): Float {
        val x = 0.5f + 0.5f * sin(TAU * cycles * t / AUDIO_LOOP_SECONDS + phase)
        return x.pow(1.7f)
    }
}
