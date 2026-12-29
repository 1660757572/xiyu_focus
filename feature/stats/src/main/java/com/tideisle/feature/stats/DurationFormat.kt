package com.tideisle.feature.stats

/**
 * 时长被拆成的两段：数字与单位。
 *
 * 统计页首屏的四个数字用大字号，单位用小字号，两者拼起来才是完整时长。
 * 这样「2 小时 30 分钟」不会因为整串都是大字号而挤爆半屏宽的格子。
 */
internal data class DurationParts(val number: Long, val unit: String)

/**
 * 把秒数拆成数字与单位。
 *
 * 口径与 [formatDuration] 一致：不足 1 分钟按 0 分钟算。
 */
internal fun splitDuration(seconds: Int): DurationParts {
    if (seconds < 60) return DurationParts(0L, "分钟")
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    return when {
        hours > 0 && minutes > 0 -> DurationParts(hours.toLong(), "小时 $minutes 分钟")
        hours > 0 -> DurationParts(hours.toLong(), "小时")
        else -> DurationParts(minutes.toLong(), "分钟")
    }
}

/**
 * 统一的时长文案。
 *
 * 不足 1 分钟显示「0 分钟」，否则显示「X 小时 Y 分钟」或「Y 分钟」。
 */
internal fun formatDuration(seconds: Int): String {
    val parts = splitDuration(seconds)
    return "${parts.number} ${parts.unit}"
}

/**
 * 把「2026-12-28」缩成横轴用的「12/28」。
 */
internal fun shortDate(date: String): String {
    val parts = date.split('-')
    if (parts.size < 3) return date
    return "${parts[1]}/${parts[2]}"
}

/**
 * 把小时说成「晚上 21 点」这样的说法。
 */
internal fun formatHourLabel(hour: Int): String {
    val period = when (hour) {
        in 0..4 -> "凌晨"
        in 5..10 -> "早上"
        in 11..12 -> "上午"
        in 13..13 -> "中午"
        in 14..17 -> "下午"
        else -> "晚上"
    }
    return "$period $hour 点"
}
