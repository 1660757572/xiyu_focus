package com.tideisle.feature.island

import com.tideisle.core.data.model.IslandStage
import com.tideisle.core.data.model.SeasonKind
import com.tideisle.core.data.model.TideMarkLevel
import com.tideisle.core.data.model.WeatherKind

/**
 * 岛屿画面的一份快照。
 *
 * 岛屿是唯一的长期资产：按累计生长值分六个阶段，每个阶段改变可见地貌、
 * 可用物种槽位与环境声层，让用户在不看数字的情况下也能判断自己处在哪一段。
 *
 * @property stage 当前阶段。
 * @property stageProgress 当前阶段内的进度，0f 到 1f。
 * @property weather 当前天气。
 * @property season 当前季节。
 * @property hour 本地小时，0 到 23。6 时至 18 时为白天。
 * @property tideMark 潮痕等级。
 * @property drought 是否处于旱季外观。
 * @property streakDays 连续专注天数。
 */
data class IslandScene(
    val stage: IslandStage = IslandStage.ReefCore,
    val stageProgress: Float = 0f,
    val weather: WeatherKind = WeatherKind.Clear,
    val season: SeasonKind = SeasonKind.Summer,
    val hour: Int = 12,
    val tideMark: TideMarkLevel = TideMarkLevel.None,
    val drought: Boolean = false,
    val streakDays: Int = 0,
) {
    /** 是否是夜间。夜间整体亮度下降，避免在暗环境里刺眼。 */
    val isNight: Boolean get() = hour !in 6..17

    /** 是否有雨。 */
    val isRaining: Boolean get() = weather == WeatherKind.Rain || weather == WeatherKind.Overcast
}
