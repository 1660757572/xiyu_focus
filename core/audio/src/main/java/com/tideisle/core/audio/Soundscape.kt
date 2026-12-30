package com.tideisle.core.audio

/**
 * 氛围的四层结构（方案文档 表16）。
 *
 * 分层的目的是解决单条素材循环三小时的机械感，同时给用户可操作的创作空间。
 */
enum class SoundLayerId(val label: String, val defaultVolume: Float) {
    /** 底层（bed）：持续纹理，如雨幕、海浪、林间底噪。 */
    Bed("底层", 0.70f),

    /** 中景（texture）：1 至 3 条叠加纹理，如远处车流、屋内风扇。 */
    Texture("中景", 0.45f),

    /** 事件层（event）：离散声音，如雨滴打在窗上、鸟鸣、柴火爆裂。 */
    Event("事件", 0.55f),

    /** 旋律层（melody）：可选的低频铺底或极简旋律，默认关闭。 */
    Melody("旋律", 0f),
    ;

    companion object {
        /** 按标识还原，非法值回落到底层。 */
        fun fromStorage(raw: String?): SoundLayerId = entries.firstOrNull { it.name == raw } ?: Bed
    }
}

/**
 * 程序化素材的纹理类型。
 *
 * 汐屿的氛围素材全部由算法合成：先按录制规范生成足够长的母带，
 * 再切成 8 至 30 秒的循环片段，循环点相位对齐、事件不落在边界上。
 * 这样做既满足无缝循环与低底噪的要求，也不必把几十兆的音频打进安装包。
 *
 * 每种纹理都有自己的频谱形状与事件类型：白噪平坦、粉噪每倍频程等能量、
 * 棕噪低频为主；雨、浪、风、火、溪流各有自己的底噪加事件。
 * 纹理的枚举顺序不重要，素材由纹理加随机源决定。
 */
enum class SyntheticTexture {
    /** 白噪：平坦频谱。 */
    WhiteNoise,

    /** 粉噪：每倍频程等能量。 */
    PinkNoise,

    /** 棕噪：低频为主。 */
    BrownNoise,

    /** 雨幕：宽带雨声加低频轰鸣。 */
    Rain,

    /** 海浪：缓慢起伏的涌浪加碎沫。 */
    Waves,

    /** 风：带通噪声加缓慢移动的截止频率。 */
    Wind,

    /** 火：低频火声加随机爆裂。 */
    Fire,

    /** 溪流：带通水声加气泡。 */
    Stream,

    /** 虫鸣：夜间高频脉冲串。 */
    Insects,

    /** 室内：极低的房间底噪加空调嗡鸣。 */
    RoomTone,

    /** 细雨的事件层：稀疏的雨滴加一层薄雨帘。 */
    RainDrizzle,

    /** 暴雨：更宽的雨幕、更重的低频轰鸣、更密的雨点。 */
    RainDownpour,

    /** 远雷：低频隆隆加一次宽频破裂。 */
    Thunder,

    /** 礁石拍岸：碎浪打上来的那一下。 */
    SurfBreak,

    /** 阵风与叶响：风推过树冠，缝隙里带口哨。 */
    WindGust,

    /** 柴火爆裂：密集而明亮，几乎没有低频。 */
    FireCrackle,

    /** 石间水花：几声溅水。 */
    StreamSplash,

    /** 远处的蛙声：低频脉冲串，成组地叫。 */
    Frogs,

    /** 翻书与纸张摩擦。 */
    PaperRustle,

    /** 呼吸引导：一次吸气、一次呼气。 */
    BreathCue,
}

/**
 * 一条氛围的一个层的构成。
 *
 * @property layerId 层标识。
 * @property texture 该层使用的合成纹理。
 * @property gain 该层在氛围内的相对增益。
 * @property enabled 默认是否开启。旋律层默认关闭。
 * @property variant 同一条氛围里不同层的区分标记。
 *
 * variant 参与合成的随机源与参数：同一层用同一个 variant，素材永远一致；
 * 不同层用不同 variant，两层才不会是同一段录音被叠了两遍。
 */
data class SoundLayerSpec(
    val layerId: SoundLayerId,
    val texture: SyntheticTexture,
    val gain: Float = 1f,
    val enabled: Boolean = true,
    val variant: Int = 0,
)

/**
 * 一条氛围（方案文档 附录 C 表41）。
 *
 * 每条氛围对应一种岛屿天气，切换时岛屿同步变化——声音不是贴在界面上的皮肤。
 *
 * @property id 氛围标识。
 * @property title 名称。
 * @property category 品类：雨 / 水体 / 火 / 风 / 林野 / 室内 / 纯噪 / 特殊。
 * @property description 一句话说明。
 * @property weather 对应的岛屿天气。
 * @property layers 层构成。
 * @property offline 是否随安装包内置。
 */
data class Soundscape(
    val id: String,
    val title: String,
    val category: String,
    val description: String,
    val weather: String,
    val layers: List<SoundLayerSpec>,
    val offline: Boolean = false,
)

/**
 * 氛围目录（附录 C 表41）。
 *
 * 首发 8 条覆盖最常见的场景；这里列出方案里的 10 条。
 */
object SoundscapeCatalog {

    /** 全部分类。 */
    const val CATEGORY_ALL: String = "全部"

    /** 所有品类。 */
    val categories: List<String> = listOf(
        CATEGORY_ALL, "雨", "水体", "火", "风", "林野", "室内", "纯噪", "特殊",
    )

    /** 氛围清单。 */
    val all: List<Soundscape> = listOf(
        Soundscape(
            id = "S01",
            title = "细雨",
            category = "雨",
            description = "雨幕底噪，屋檐滴水",
            weather = "薄雾",
            layers = listOf(
                SoundLayerSpec(SoundLayerId.Bed, SyntheticTexture.Rain, 1f, variant = 0),
                SoundLayerSpec(SoundLayerId.Texture, SyntheticTexture.PinkNoise, 0.3f, variant = 1),
                SoundLayerSpec(SoundLayerId.Event, SyntheticTexture.RainDrizzle, 0.55f, variant = 2),
            ),
            offline = true,
        ),
        Soundscape(
            id = "S02",
            title = "暴雨",
            category = "雨",
            description = "雨幕、远雷与窗面水声",
            weather = "阴雨",
            layers = listOf(
                SoundLayerSpec(SoundLayerId.Bed, SyntheticTexture.RainDownpour, 1.2f, variant = 0),
                SoundLayerSpec(SoundLayerId.Texture, SyntheticTexture.BrownNoise, 0.45f, variant = 1),
                SoundLayerSpec(SoundLayerId.Event, SyntheticTexture.Thunder, 0.8f, variant = 2),
            ),
        ),
        Soundscape(
            id = "S03",
            title = "潮汐",
            category = "水体",
            description = "浪涌底噪，礁石拍岸",
            weather = "晴，海面有浪",
            layers = listOf(
                SoundLayerSpec(SoundLayerId.Bed, SyntheticTexture.Waves, 1f, variant = 0),
                SoundLayerSpec(SoundLayerId.Event, SyntheticTexture.SurfBreak, 0.5f, variant = 1),
            ),
        ),
        Soundscape(
            id = "S04",
            title = "溪流",
            category = "水体",
            description = "溪水与石间水花",
            weather = "溪流入海",
            layers = listOf(
                SoundLayerSpec(SoundLayerId.Bed, SyntheticTexture.Stream, 1f, variant = 0),
                SoundLayerSpec(SoundLayerId.Texture, SyntheticTexture.PinkNoise, 0.25f, variant = 1),
                SoundLayerSpec(SoundLayerId.Event, SyntheticTexture.StreamSplash, 0.45f, variant = 2),
            ),
        ),
        Soundscape(
            id = "S05",
            title = "篝火",
            category = "火",
            description = "火焰底噪与柴火爆裂",
            weather = "夜，灯黄",
            layers = listOf(
                SoundLayerSpec(SoundLayerId.Bed, SyntheticTexture.Fire, 1f, variant = 0),
                SoundLayerSpec(SoundLayerId.Event, SyntheticTexture.FireCrackle, 0.7f, variant = 1),
            ),
        ),
        Soundscape(
            id = "S06",
            title = "林风",
            category = "风",
            description = "林间底噪与叶响",
            weather = "多云有风",
            layers = listOf(
                SoundLayerSpec(SoundLayerId.Bed, SyntheticTexture.Wind, 1f, variant = 0),
                SoundLayerSpec(SoundLayerId.Event, SyntheticTexture.WindGust, 0.4f, variant = 1),
            ),
        ),
        Soundscape(
            id = "S07",
            title = "夏夜虫鸣",
            category = "林野",
            description = "虫鸣铺底，远处蛙声",
            weather = "夏夜",
            layers = listOf(
                SoundLayerSpec(SoundLayerId.Bed, SyntheticTexture.Insects, 1f, variant = 0),
                SoundLayerSpec(SoundLayerId.Texture, SyntheticTexture.Frogs, 0.5f, variant = 1),
            ),
        ),
        Soundscape(
            id = "S08",
            title = "图书馆",
            category = "室内",
            description = "室内底噪，翻书与轻咳",
            weather = "室内光线",
            layers = listOf(
                SoundLayerSpec(SoundLayerId.Bed, SyntheticTexture.RoomTone, 1f, variant = 0),
                SoundLayerSpec(SoundLayerId.Texture, SyntheticTexture.PaperRustle, 0.25f, variant = 1),
            ),
        ),
        Soundscape(
            id = "S09",
            title = "棕噪",
            category = "纯噪",
            description = "纯噪声，没有事件层",
            weather = "无变化",
            layers = listOf(
                SoundLayerSpec(SoundLayerId.Bed, SyntheticTexture.BrownNoise, 1f, variant = 0),
            ),
            offline = true,
        ),
        Soundscape(
            id = "S10",
            title = "呼吸引导",
            category = "特殊",
            description = "低频铺底，4-7-8 节奏提示",
            weather = "无变化",
            layers = listOf(
                SoundLayerSpec(SoundLayerId.Bed, SyntheticTexture.BrownNoise, 0.8f, variant = 0),
                SoundLayerSpec(SoundLayerId.Event, SyntheticTexture.BreathCue, 0.3f, variant = 1),
            ),
        ),
    )

    /** 默认氛围。 */
    val default: Soundscape = all.first { it.id == "S01" }

    /** 按标识查找。 */
    fun byId(id: String?): Soundscape? = all.firstOrNull { it.id == id }

    /** 按品类筛选。 */
    fun byCategory(category: String): List<Soundscape> =
        if (category == CATEGORY_ALL) all else all.filter { it.category == category }

    /**
     * 氛围推荐：用规则排序，不用模型。
     *
     * 先按时段与天气过滤，再按用户近 30 天使用频次降权，最后按岛屿阶段加权。
     */
    fun recommend(
        hour: Int,
        weather: String,
        usageFrequency: Map<String, Int> = emptyMap(),
        stageIndex: Int = 0,
        limit: Int = 4,
    ): List<Soundscape> {
        val timeBoost = when (hour) {
            in 5..8 -> setOf("林野", "水体") // 清晨偏鸟鸣与溪流
            in 9..16 -> setOf("风", "室内") // 午后偏林风与远处人声
            else -> setOf("火", "纯噪", "特殊") // 夜间偏低频与篝火
        }
        val weatherBoost = when (weather) {
            "雨", "阴雨" -> setOf("雨")
            "薄雾", "多云有风" -> setOf("风", "林野")
            "夜，灯黄" -> setOf("火")
            else -> emptySet()
        }
        return all
            .map { scene ->
                var score = 0.0
                if (scene.category in timeBoost) score += 2.0
                if (scene.category in weatherBoost) score += 2.5
                score += usageFrequency[scene.id]?.let { -it * 0.3 } ?: 0.0
                if (scene.weather == weather) score += 1.5
                if (stageIndex >= 4 && scene.category == "特殊") score += 0.5
                scene to score
            }
            .sortedWith(compareByDescending<Pair<Soundscape, Double>> { it.second }.thenBy { it.first.id })
            .take(limit)
            .map { it.first }
    }
}
