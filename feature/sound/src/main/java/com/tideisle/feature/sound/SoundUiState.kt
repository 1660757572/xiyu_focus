package com.tideisle.feature.sound

import com.tideisle.core.audio.SoundLayerId
import com.tideisle.core.audio.Soundscape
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
 * 音景库里的一条音景。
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
)

/**
 * 音景库页面的整体状态。
 *
 * @property items 当前分类下的音景。
 * @property category 当前选中的分类。
 * @property selectedId 当前选中的音景，岛屿天气跟着它变。
 * @property presets 用户保存的混音预设。
 * @property freePresetQuota 免费预设额度。
 */
data class SoundLibraryUiState(
    val items: List<SoundscapeItemUi> = emptyList(),
    val category: String = SoundscapeCatalog.CATEGORY_ALL,
    val selectedId: String = "",
    val presets: List<SoundPreset> = emptyList(),
    val freePresetQuota: Int = FREE_PRESET_QUOTA,
)

/**
 * 混音台里的一层。
 *
 * @property layerId 层标识，回调时用它做 key。
 * @property label 层名（底层 / 中景 / 事件 / 旋律）。
 * @property volume 该层当前音量，0f 到 1f。
 * @property enabled 该层是否参与播放。
 * @property defaultVolume 该层的默认音量，用来提示用户偏离了多少。
 */
data class MixerLayerUi(
    val layerId: SoundLayerId,
    val label: String,
    val volume: Float,
    val enabled: Boolean,
    val defaultVolume: Float,
)

/**
 * 混音台页面的整体状态。
 *
 * @property soundscape 正在编辑的音景。
 * @property layers 四层结构与它们的音量、开关。
 * @property eq 均衡与混响设置。
 * @property presetName 预设名称输入框的内容。
 * @property savedPresets 已保存的预设列表。
 * @property freePresetQuota 免费预设额度。
 * @property playing 是否正在试听。
 */
data class MixerUiState(
    val soundscape: Soundscape? = null,
    val layers: List<MixerLayerUi> = emptyList(),
    val eq: MixEq = MixEq.Flat,
    val presetName: String = "",
    val savedPresets: List<SoundPreset> = emptyList(),
    val freePresetQuota: Int = FREE_PRESET_QUOTA,
    val playing: Boolean = false,
)
