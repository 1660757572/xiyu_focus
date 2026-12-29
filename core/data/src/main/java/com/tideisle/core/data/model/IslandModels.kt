package com.tideisle.core.data.model

/**
 * 岛屿阶段，也就是屿龄（方案文档 表7）。
 *
 * 阶段只升不降，潮痕与旱季只改外观。
 *
 * @property label 阶段名。
 * @property threshold 进入这一阶段所需的累计生长值。
 * @property groundSlotCount 可见地块数。
 * @property speciesSlots 物种槽位数。
 * @property decorationSlots 装饰槽位数。
 */
enum class IslandStage(
    val label: String,
    val threshold: Int,
    val groundSlotCount: Int,
    val speciesSlots: Int,
    val decorationSlots: Int,
) {
    /** 礁核：一块露出水面的礁石、一盏小灯。 */
    ReefCore("礁核", 0, 1, 0, 2),

    /** 沙洲：沙地、潮池、第一丛草。 */
    Sandbar("沙洲", 120, 3, 1, 4),

    /** 潮生绿洲：灌木、林带、溪流入海。 */
    GreenOasis("潮生绿洲", 600, 5, 2, 6),

    /** 灯岛：灯塔、木栈道、夜间灯带。 */
    LanternIsle("灯岛", 1800, 7, 3, 8),

    /** 群岛：副岛、渡口、盘旋的鸟群。 */
    Archipelago("群岛", 4200, 10, 4, 12),

    /** 浮屿群：漂浮的小岛群、星带或极光。 */
    FloatingIsles("浮屿群", 9000, 14, 6, 16),
    ;

    /** 下一阶段；已经是最后阶段时为 null。 */
    val next: IslandStage? get() = entries.getOrNull(ordinal + 1)

    /** 距离下一阶段还差多少生长值。已经是最后阶段时为 0。 */
    val remainingToNext: Int get() = next?.let { (it.threshold - threshold).coerceAtLeast(0) } ?: 0

    /** 当前阶段内的进度，0f 到 1f。 */
    fun progressWithin(gpTotal: Int): Float {
        val target = next ?: return 1f
        val span = (target.threshold - threshold).coerceAtLeast(1)
        return ((gpTotal - threshold).toFloat() / span).coerceIn(0f, 1f)
    }

    companion object {
        /** 浮屿群阶段的完全体阈值，附录 B 表40。 */
        const val FLOATING_FULL_THRESHOLD: Int = 15000

        /** 按累计生长值判定阶段。阈值固定，不做动态调整。 */
        fun of(gpTotal: Int): IslandStage =
            entries.last { gpTotal >= it.threshold }
    }
}

/**
 * 岛屿天气（表7 的默认天气 + 3.5 节）。
 *
 * 没有网络或没有天气数据时，按季节与时段推断。
 */
enum class WeatherKind(val label: String) {
    Clear("晴"),
    Cloudy("多云"),
    Overcast("阴"),
    Rain("雨"),
    Snow("雪"),
    Wind("风"),
    Fog("雾"),
    ;

    companion object {
        /** 从持久化值还原。 */
        fun fromStorage(raw: String?): WeatherKind = entries.firstOrNull { it.name == raw } ?: Clear
    }
}

/**
 * 季节（3.5 节）：按真实月份切换植被色调与地面细节。
 */
enum class SeasonKind(val label: String) {
    Spring("春"),
    Summer("夏"),
    Autumn("秋"),
    Winter("冬"),
    ;

    companion object {
        /** 按月份推断季节。 */
        fun ofMonth(month: Int): SeasonKind = when (month) {
            3, 4, 5 -> Spring
            6, 7, 8 -> Summer
            9, 10, 11 -> Autumn
            else -> Winter
        }

        /** 从持久化值还原。 */
        fun fromStorage(raw: String?): SeasonKind = entries.firstOrNull { it.name == raw } ?: Spring
    }
}

/**
 * 潮痕等级（表9）。
 *
 * 潮痕是可见但不刺眼的变化，不弹窗、不推送、不写「你失败了」。
 */
enum class TideMarkLevel(val label: String) {
    /** 无潮痕。 */
    None("无"),

    /** 一级：主动放弃留下。 */
    Light("浅痕"),

    /** 二级：中断留下。 */
    Deep("深痕"),
    ;

    companion object {
        /** 从持久化值还原。 */
        fun fromStorage(raw: String?): TideMarkLevel = entries.firstOrNull { it.name == raw } ?: None
    }
}

/**
 * 岛屿状态（表27 的 island）。
 *
 * 岛屿状态由生长事件重放得出，这里存的是快照。
 */
data class IslandState(
    val userId: String,
    val stage: IslandStage,
    val gpTotal: Int,
    val weather: WeatherKind,
    val season: SeasonKind,
    val tideMark: TideMarkLevel,
    val tideMarkAt: Long,
    val shells: Int,
    val streakDays: Int,
    val drought: Boolean,
    val updatedAt: Long,
) {
    /** 距离下一阶段还差多少生长值。 */
    val toNextStage: Int get() = (stage.next?.threshold ?: IslandStage.FLOATING_FULL_THRESHOLD) - gpTotal

    /** 当前阶段内的进度，0f 到 1f。 */
    val stageProgress: Float
        get() {
            val next = stage.next ?: return 1f
            val span = (next.threshold - stage.threshold).coerceAtLeast(1)
            return ((gpTotal - stage.threshold).toFloat() / span).coerceIn(0f, 1f)
        }
}

/**
 * 岛屿上的一个装饰或物种放置（表27 的 island_item）。
 *
 * 装饰按类别放置在固定槽位上，不做自由摆放。
 */
data class IslandItem(
    val id: String,
    val userId: String,
    val slot: Int,
    val itemId: String,
    val placedAt: Long,
)
