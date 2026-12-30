package com.tideisle.feature.sound

import com.tideisle.core.audio.SoundLayerId
import com.tideisle.core.audio.SoundscapeCatalog
import com.tideisle.core.data.model.MixEq
import com.tideisle.core.data.model.SoundPreset

/**
 * 免费预设额度。
 *
 * 额度是产品规则而不是界面细节，所以放在状态文件里让页面和 ViewModel 共用一份。
 */
const val FREE_PRESET_QUOTA: Int = 3

/**
 * 同时最多启用几个氛围。
 *
 * 组合是产品规则：再多下去，合成素材的开销会拖垮开机速度。
 */
const val MAX_ACTIVE_AMBIENCES: Int = 5

/**
 * 氛围库里的一条氛围。
 *
 * 只保留界面要显示的字段：天气要跟岛屿同步，解锁与推荐是行内标记，
 * 混音需要的层结构由 ViewModel 单独持有，不在列表里重复传。
 */
data class SoundscapeItemUi(
    val id: String,
    val title: String,
    val category: String,
    val weather: String,
    val description: String,
    val offline: Boolean,
    val unlocked: Boolean,
    val recommended: Boolean,
    /** 是否已经在当前组合里。 */
    val active: Boolean = false,
)

/**
 * 氛围库页面的整体状态。
 *
 * @property items 当前分类下的氛围。
 * @property category 当前选中的分类。
 * @property selectedId 当前的主氛围，岛屿天气跟着它变。
 * @property activeIds 当前组合里的氛围，最多 [MAX_ACTIVE_AMBIENCES] 条。
 * @property presets 用户保存的混音预设。
 * @property freePresetQuota 免费预设额度。
 */
data class SoundLibraryUiState(
    val items: List<SoundscapeItemUi> = emptyList(),
    val category: String = SoundscapeCatalog.CATEGORY_ALL,
    val selectedId: String = "",
    val activeIds: List<String> = emptyList(),
    val presets: List<SoundPreset> = emptyList(),
    val freePresetQuota: Int = FREE_PRESET_QUOTA,
    val maxActive: Int = MAX_ACTIVE_AMBIENCES,
)

/**
 * 混音台里的一条氛围。
 *
 * @property id 氛围标识。
 * @property title 氛围名称。
 * @property description 一句话说明。
 * @property volume 这条氛围自己的总音量，压在它每一层上。
 * @property layers 这条氛围的层。
 */
data class MixerAmbienceUi(
    val id: String,
    val title: String,
    val description: String,
    val volume: Float,
    val layers: List<MixerLayerUi> = emptyList(),
)

/**
 * 混音台里的一层。
 *
 * @property soundscapeId 所属氛围。层名在不同氛围里会重复，回调时用它做 key。
 * @property layerId 层标识，回调时用它做 key。
 * @property label 层名（底层 / 中景 / 事件 / 旋律）。
 * @property volume 该层当前音量，0f 到 1f。
 * @property enabled 该层是否参与播放。
 * @property defaultVolume 该层的默认音量，用来提示用户偏离了多少。
 */
data class MixerLayerUi(
    val soundscapeId: String,
    val layerId: SoundLayerId,
    val label: String,
    val volume: Float,
    val enabled: Boolean,
    val defaultVolume: Float,
)

/**
 * 混音台页面的整体状态。
 *
 * @property ambiences 当前组合里的氛围，每条带自己的音量与层。
 * @property eq 均衡与混响设置。
 * @property presetName 预设名称输入框的内容。
 * @property savedPresets 已保存的预设列表。
 * @property freePresetQuota 免费预设额度。
 * @property playing 是否正在试听。
 */
data class MixerUiState(
    val ambiences: List<MixerAmbienceUi> = emptyList(),
    val eq: MixEq = MixEq.Flat,
    val presetName: String = "",
    val savedPresets: List<SoundPreset> = emptyList(),
    val freePresetQuota: Int = FREE_PRESET_QUOTA,
    val playing: Boolean = false,
    val maxActive: Int = MAX_ACTIVE_AMBIENCES,
)
