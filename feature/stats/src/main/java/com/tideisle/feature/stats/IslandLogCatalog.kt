package com.tideisle.feature.stats

/**
 * 一条成就的定义。
 *
 * @property key 稳定的英文标识，用来和数据库里的成就记录对应，不能用中文。
 * @property title 成就的中文名。
 * @property description 一句话说明与解锁条件。
 * @property category 所属分类。
 */
data class IslandLogDefinition(
    val key: String,
    val title: String,
    val description: String,
    val category: String,
)

/** 成就的四个分类。 */
object IslandLogCategory {
    /** 累计时长。 */
    const val Milestone: String = "里程碑"

    /** 连续天数与固定时段。 */
    const val Rhythm: String = "节律"

    /** 物种与岛屿阶段。 */
    const val Ecology: String = "生态"

    /** 参观与共专注。 */
    const val Social: String = "社交"
}

/**
 * 岛志清单，对应方案文档 附录 D 表42。
 *
 * 清单写死在代码里：成就是产品定义的一部分，不随数据变化，
 * 存档里只记录「哪一条在什么时候解锁」。
 */
object IslandLogCatalog {

    /** 全部成就条目，顺序按分类分组。 */
    val all: List<IslandLogDefinition> = listOf(
        IslandLogDefinition(
            key = "first_reef",
            title = "第一块礁石",
            description = "潮水退下去，第一块礁石露出水面。解锁条件：完成首次专注",
            category = IslandLogCategory.Milestone,
        ),
        IslandLogDefinition(
            key = "one_hour_land",
            title = "一小时陆地",
            description = "专注堆出的陆地已经有一小时那么宽。解锁条件：单日累计 60 分钟",
            category = IslandLogCategory.Milestone,
        ),
        IslandLogDefinition(
            key = "three_hour_coast",
            title = "三小时海岸",
            description = "海岸线被专注一寸寸推远。解锁条件：单周累计 180 分钟",
            category = IslandLogCategory.Milestone,
        ),
        IslandLogDefinition(
            key = "hundred_hour_resident",
            title = "百小时居民",
            description = "你已经算这座岛上的老居民了。解锁条件：累计 6000 分钟",
            category = IslandLogCategory.Milestone,
        ),
        IslandLogDefinition(
            key = "three_day_tide",
            title = "三日不退潮",
            description = "潮水连着三天没有退下去。解锁条件：连续 3 天有效专注",
            category = IslandLogCategory.Rhythm,
        ),
        IslandLogDefinition(
            key = "seven_day_beacon",
            title = "七日光塔",
            description = "灯塔连着亮了七天。解锁条件：连续 7 天",
            category = IslandLogCategory.Rhythm,
        ),
        IslandLogDefinition(
            key = "thirty_day_beacon",
            title = "三十日灯塔",
            description = "灯塔一个月没有熄过。解锁条件：连续 30 天",
            category = IslandLogCategory.Rhythm,
        ),
        IslandLogDefinition(
            key = "early_bird",
            title = "早起的人",
            description = "潮水还没退，人先醒了。解锁条件：连续 5 天在 9 点前开始",
            category = IslandLogCategory.Rhythm,
        ),
        IslandLogDefinition(
            key = "night_sailor",
            title = "夜航者",
            description = "夜里也有你的船。解锁条件：累计 20 次在 22 点后专注",
            category = IslandLogCategory.Rhythm,
        ),
        IslandLogDefinition(
            key = "first_firefly",
            title = "第一只萤火",
            description = "第一只萤火虫在草丛里亮了起来。解锁条件：解锁萤火虫",
            category = IslandLogCategory.Ecology,
        ),
        IslandLogDefinition(
            key = "hermit_crab_home",
            title = "寄居蟹的家",
            description = "一只寄居蟹搬进了空着的贝壳。解锁条件：解锁寄居蟹",
            category = IslandLogCategory.Ecology,
        ),
        IslandLogDefinition(
            key = "birds_return",
            title = "鸟群归来",
            description = "鸟群跟着潮水一起回来了。解锁条件：完成一次 60 分钟深度专注",
            category = IslandLogCategory.Ecology,
        ),
        IslandLogDefinition(
            key = "otter_floating",
            title = "海獭漂着",
            description = "海獭浮在岸边打盹。解锁条件：连续 30 天",
            category = IslandLogCategory.Ecology,
        ),
        IslandLogDefinition(
            key = "rain_and_island",
            title = "雨与岛",
            description = "雨天的岛也有它自己的声音。解锁条件：雨天完成 10 次专注",
            category = IslandLogCategory.Ecology,
        ),
        IslandLogDefinition(
            key = "migratory_birds",
            title = "候鸟过境",
            description = "候鸟路过这座岛，落脚一会儿。解锁条件：在候鸟期完成 5 次专注",
            category = IslandLogCategory.Ecology,
        ),
        IslandLogDefinition(
            key = "first_visit",
            title = "初次来访",
            description = "第一次踏上别人的岛。解锁条件：参观好友岛屿",
            category = IslandLogCategory.Social,
        ),
        IslandLogDefinition(
            key = "five_study_room",
            title = "五人自习室",
            description = "五个人一起安静地待着。解锁条件：与 5 人同室完成专注",
            category = IslandLogCategory.Social,
        ),
        IslandLogDefinition(
            key = "team_seven_days",
            title = "组队七日",
            description = "队伍的七天目标达成了。解锁条件：组队挑战达成",
            category = IslandLogCategory.Social,
        ),
        IslandLogDefinition(
            key = "share_island_letter",
            title = "分享一封岛信",
            description = "你已经寄出十封岛信。解锁条件：生成并分享 10 张岛屿卡",
            category = IslandLogCategory.Social,
        ),
        IslandLogDefinition(
            key = "first_album",
            title = "一卷相册",
            description = "第一本年度相册合上了。解锁条件：生成首份年度相册",
            category = IslandLogCategory.Social,
        ),
    )

    /**
     * 成就的图标。
     *
     * 图标跟着条目走，同一条成就解锁前后用同一个图标，
     * 未解锁只靠整行的透明度区分。
     */
    fun iconOf(key: String): String = when (key) {
        "first_reef" -> "shell"
        "one_hour_land" -> "sun"
        "three_hour_coast" -> "compass"
        "hundred_hour_resident" -> "anchor"
        "three_day_tide" -> "droplets"
        "seven_day_beacon" -> "lightbulb"
        "thirty_day_beacon" -> "flag"
        "early_bird" -> "sunrise"
        "night_sailor" -> "moon"
        "first_firefly" -> "sparkles"
        "hermit_crab_home" -> "shell"
        "birds_return" -> "bird"
        "otter_floating" -> "fish"
        "rain_and_island" -> "cloud-rain"
        "migratory_birds" -> "feather"
        "first_visit" -> "users"
        "five_study_room" -> "book-open"
        "team_seven_days" -> "award"
        "share_island_letter" -> "share-2"
        "first_album" -> "image"
        else -> "star"
    }

    /**
     * 成就的分类。
     *
     * 条目本身不带分类，分类写在清单里，这里按标识查回来。
     */
    fun categoryOf(key: String): String =
        all.firstOrNull { it.key == key }?.category ?: IslandLogCategory.Milestone

    /**
     * 把清单和已解锁的记录合成岛志条目。
     *
     * @param unlocked 成就标识到解锁时间的映射。
     */
    fun toEntries(unlocked: Map<String, Long>): List<IslandLogEntry> = all.map { definition ->
        val at = unlocked[definition.key]
        IslandLogEntry(
            key = definition.key,
            title = definition.title,
            description = definition.description,
            unlockedAt = at ?: 0L,
            unlocked = at != null,
        )
    }
}
