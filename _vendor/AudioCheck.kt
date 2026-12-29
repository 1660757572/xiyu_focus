package audiocheck

import com.tideisle.core.audio.SoundscapeCatalog
import com.tideisle.core.audio.SyntheticAudio
import com.tideisle.core.audio.SyntheticTexture
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * core:audio soundscape material check (offline).
 *
 * 1. spectral centroid + 8-band energy share of every texture;
 * 2. pairwise band-distance between textures (must exceed the threshold);
 * 3. loop seam: the wrap-around step must not exceed the material's own neighbour step;
 * 4. layers of the same soundscape must not share the same material.
 *
 * Output is ASCII on purpose: the script may run under Windows PowerShell with a
 * legacy console codepage, and mojibake would make the numbers unreadable.
 */
private const val FRAME = 8192

private const val BAND_COUNT = 8

private val BAND_EDGES = doubleArrayOf(
    0.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0,
)

private val BAND_LABELS = arrayOf(
    "0-125", "125-250", "250-500", "500-1k", "1k-2k", "2k-4k", "4k-8k", "8k-16k",
)

private class TextureStats(
    val name: String,
    val centroid: Double,
    val bands: DoubleArray,
    val peak: Int,
    val boundaryDiff: Int,
    val localMaxDiff: Int,
    val globalMaxDiff: Int,
)

fun main(args: Array<String>) {
    val seed = args.getOrNull(0)?.toIntOrNull() ?: 20261228
    val minDistance = args.getOrNull(1)?.toDoubleOrNull() ?: 0.05

    println("audio texture check  seed=$seed  minDistance=$minDistance")
    println()

    val stats = SyntheticTexture.entries.map { analyze(it, seed) }

    println(
        "texture".padEnd(17) + "centroidHz".padStart(11) + "band energy share".padStart(48) +
            "peak".padStart(8) + "seamDiff".padStart(9) + "nbrMax".padStart(9) + "globMax".padStart(9),
    )
    println(" ".repeat(29) + BAND_LABELS.joinToString(" ") { it.padStart(5) }.padStart(48))
    for (s in stats) {
        val bandText = s.bands.joinToString(" ") { String.format("%.3f", it) }
        println(
            s.name.padEnd(17) +
                String.format("%.0f", s.centroid).padStart(11) + "  " +
                bandText.padStart(48) + "  " +
                s.peak.toString().padStart(8) + "  " +
                s.boundaryDiff.toString().padStart(9) + "  " +
                s.localMaxDiff.toString().padStart(9) + "  " +
                s.globalMaxDiff.toString().padStart(9),
        )
    }
    println()

    var failed = false

    // 1. loop seam
    val badSeams = stats.filter { it.boundaryDiff > it.localMaxDiff }
    if (badSeams.isEmpty()) {
        println("loop seam     : PASS for all textures (seam diff <= neighbour max)")
    } else {
        failed = true
        for (s in badSeams) {
            println("loop seam     : FAIL ${s.name} seam=${s.boundaryDiff} nbrMax=${s.localMaxDiff}")
        }
    }

    // 2. pairwise texture distance.
    // 用多个种子各跑一遍：同一段纹理换个种子，底噪实现会变，
    // 低频重的素材（棕噪、雷声）频带占比差别不小，只测一个种子不算数。
    var minPair = Double.MAX_VALUE
    var minPairName = ""
    val probeSeeds = listOf(seed, seed + 7919, seed + 104729)
    for (probe in probeSeeds) {
        val probeStats = SyntheticTexture.entries.map { analyze(it, probe) }
        for (i in probeStats.indices) {
            for (j in i + 1 until probeStats.size) {
                val d = distance(probeStats[i].bands, probeStats[j].bands)
                if (d < minPair) {
                    minPair = d
                    minPairName = "${probeStats[i].name} vs ${probeStats[j].name} (seed $probe)"
                }
            }
        }
    }
    if (minPair > minDistance) {
        println("texture pairs : PASS min=$minPair ($minPairName) > $minDistance")
    } else {
        failed = true
        println("texture pairs : FAIL min=$minPair ($minPairName) <= $minDistance")
    }

    // 3. layers inside one soundscape
    println("scene layers  :")
    for (scene in SoundscapeCatalog.all) {
        if (scene.layers.size < 2) {
            println("  ${scene.id}: single layer, nothing to compare")
            continue
        }
        val layerStats = scene.layers.map { spec ->
            val layerSeed = scene.id.hashCode() * 31 + spec.layerId.ordinal * 7 + spec.variant * 101
            analyze(spec.texture, layerSeed, spec.variant)
        }
        var minLayer = Double.MAX_VALUE
        var minLayerName = ""
        for (i in layerStats.indices) {
            for (j in i + 1 until layerStats.size) {
                val d = distance(layerStats[i].bands, layerStats[j].bands)
                if (d < minLayer) {
                    minLayer = d
                    minLayerName = "${layerStats[i].name} vs ${layerStats[j].name}"
                }
            }
        }
        val ok = minLayer > minDistance
        if (!ok) failed = true
        println("  ${scene.id}: min=$minLayer ($minLayerName) " + if (ok) "PASS" else "FAIL")
    }
    println()

    if (failed) {
        println("RESULT=FAIL")
        kotlin.system.exitProcess(1)
    }
    println("RESULT=PASS")
}

private fun analyze(texture: SyntheticTexture, seed: Int, variant: Int = 0): TextureStats {
    val samples = SyntheticAudio.render(texture, seed, variant)
    val power = averagePowerSpectrum(samples, SyntheticAudio.SAMPLE_RATE)
    val bands = bandEnergies(power, SyntheticAudio.SAMPLE_RATE)
    val seam = seamStats(samples)
    var peak = 0
    for (s in samples) peak = maxOf(peak, abs(s.toInt()))
    return TextureStats(
        name = texture.name,
        centroid = centroid(power, SyntheticAudio.SAMPLE_RATE),
        bands = bands,
        peak = peak,
        boundaryDiff = seam.first,
        localMaxDiff = seam.second,
        globalMaxDiff = seam.third,
    )
}

private fun distance(a: DoubleArray, b: DoubleArray): Double {
    var sum = 0.0
    for (i in a.indices) {
        val d = a[i] - b[i]
        sum += d * d
    }
    return sqrt(sum)
}

/**
 * 平均功率谱。
 *
 * 取几帧而不是整段，是因为整段的谱会被事件密度拉偏；
 * 用 Hann 窗是为了减少帧边界带来的谱泄漏。
 */
private fun averagePowerSpectrum(samples: ShortArray, sampleRate: Int): DoubleArray {
    val frames = 9
    val acc = DoubleArray(FRAME / 2 + 1)
    val re = DoubleArray(FRAME)
    val im = DoubleArray(FRAME)
    val usable = samples.size - FRAME
    for (f in 0 until frames) {
        val offset = usable * f / (frames - 1)
        for (i in 0 until FRAME) {
            val w = 0.5 - 0.5 * cos(2.0 * PI * i / (FRAME - 1))
            re[i] = samples[offset + i] / 32768.0 * w
            im[i] = 0.0
        }
        fft(re, im)
        for (k in acc.indices) {
            acc[k] += re[k] * re[k] + im[k] * im[k]
        }
    }
    for (k in acc.indices) acc[k] /= frames
    return acc
}

private fun bandEnergies(power: DoubleArray, sampleRate: Int): DoubleArray {
    val bands = DoubleArray(BAND_COUNT)
    val n = power.size
    for (k in 1 until n) {
        val f = k.toDouble() * sampleRate / (2.0 * (n - 1))
        for (b in 0 until BAND_COUNT) {
            if (f >= BAND_EDGES[b] && f < BAND_EDGES[b + 1]) {
                bands[b] += power[k]
                break
            }
        }
    }
    val sum = bands.sum()
    if (sum > 0.0) {
        for (b in bands.indices) bands[b] /= sum
    }
    return bands
}

private fun centroid(power: DoubleArray, sampleRate: Int): Double {
    var num = 0.0
    var den = 0.0
    for (k in 1 until power.size) {
        val f = k.toDouble() * sampleRate / (2.0 * (power.size - 1))
        num += f * power[k]
        den += power[k]
    }
    return if (den > 0.0) num / den else 0.0
}

/**
 * 循环接缝的三个数：
 * 边界跳变（最后一个采样接第一个采样）、边界邻域内的最大相邻差值、全局最大相邻差值。
 */
private fun seamStats(samples: ShortArray): Triple<Int, Int, Int> {
    val n = samples.size
    val boundary = abs(samples[0].toInt() - samples[n - 1].toInt())
    var globalMax = 0
    for (i in 0 until n - 1) {
        val d = abs(samples[i + 1].toInt() - samples[i].toInt())
        if (d > globalMax) globalMax = d
    }
    val window = 4096
    var localMax = 0
    for (i in 0 until window) {
        val left = abs(samples[i + 1].toInt() - samples[i].toInt())
        val right = abs(samples[n - 1 - i].toInt() - samples[n - 2 - i].toInt())
        if (left > localMax) localMax = left
        if (right > localMax) localMax = right
    }
    return Triple(boundary, localMax, globalMax)
}

/** 原地基 2 FFT。 */
private fun fft(re: DoubleArray, im: DoubleArray) {
    val n = re.size
    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while ((j and bit) != 0) {
            j = j xor bit
            bit = bit shr 1
        }
        j = j xor bit
        if (i < j) {
            var t = re[i]; re[i] = re[j]; re[j] = t
            t = im[i]; im[i] = im[j]; im[j] = t
        }
    }
    var len = 2
    while (len <= n) {
        val ang = -2.0 * PI / len
        val wRe = cos(ang)
        val wIm = sin(ang)
        var i = 0
        while (i < n) {
            var curRe = 1.0
            var curIm = 0.0
            for (k in 0 until len / 2) {
                val a = i + k
                val b = i + k + len / 2
                val vRe = re[b] * curRe - im[b] * curIm
                val vIm = re[b] * curIm + im[b] * curRe
                val uRe = re[a]
                val uIm = im[a]
                re[a] = uRe + vRe
                im[a] = uIm + vIm
                re[b] = uRe - vRe
                im[b] = uIm - vIm
                val nextRe = curRe * wRe - curIm * wIm
                curIm = curRe * wIm + curIm * wRe
                curRe = nextRe
            }
            i += len
        }
        len = len shl 1
    }
}
