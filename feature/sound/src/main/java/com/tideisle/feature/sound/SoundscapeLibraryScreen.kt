package com.tideisle.feature.sound

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tideisle.core.audio.Soundscape
import com.tideisle.core.audio.SoundscapeCatalog
import ui.feice.mochi.basic.MochiButtonDefaults
import com.tideisle.core.design.TideisleBarIds
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListStatusChip
import ui.feice.mochi.navigation.MochiLazyLargeTitleScaffold

/**
 * 氛围库页面。
 *
 * 氛围是汐屿的声音皮肤：每条氛围对应一种岛屿天气，
 * 所以列表右侧直接显示天气，用户选之前就知道岛会变成什么样。
 *
 * 点一行是把它加进（或移出）当前组合：最多同时 [MAX_ACTIVE_AMBIENCES] 条，
 * 图书馆压着小雨、鸟鸣配溪流都是这样拼出来的。
 *
 * @param state 页面状态，由 ViewModel 持有。
 * @param onCategoryChange 切换分类。
 * @param onToggle 把一条氛围加进或移出当前组合。
 * @param onPreview 单独试听一条氛围。
 * @param onOpenMixer 打开混音台。
 * @param onDeletePreset 删除一个已保存的预设。
 */
@Composable
fun SoundscapeLibraryScreen(
    state: SoundLibraryUiState,
    onCategoryChange: (String) -> Unit,
    onToggle: (Soundscape) -> Unit,
    onPreview: (Soundscape) -> Unit,
    onOpenMixer: () -> Unit,
    onDeletePreset: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    MochiLazyLargeTitleScaffold(
        title = "氛围",
        subtitle = "已选 ${state.activeIds.size}/${state.maxActive} 条",
        modifier = modifier,
        navigationIcon = { MochiBackButton() },
        actions = {
            // 从「专注」页推开过来时，顶栏的氛围库图标会原地变成这里的混音台入口。
            MochiBarIconButton(
                onClick = onOpenMixer,
                navId = TideisleBarIds.PRIMARY,
                contentKey = "mixer",
            ) {
                MochiLucideIcon(name = "sliders-horizontal", contentDescription = "混音台")
            }
        },
    ) {
        // 分类用横向可滑动的胶囊条，不用标签页：品类多而且互不排斥。
        item(key = "category") {
            MochiChipGroup(contentPadding = PaddingValues(0.dp)) {
                SoundscapeCatalog.categories.forEach { category ->
                    MochiChip(
                        label = category,
                        selected = category == state.category,
                        onClick = { onCategoryChange(category) },
                    )
                }
            }
        }

        if (state.items.isEmpty()) {
            item(key = "empty") {
                MochiEmptyState(
                    title = "这个分类下还没有氛围",
                    message = "换一个分类看看，或者稍后再来。",
                    icon = { MochiLucideIcon("audio-lines", contentDescription = null) },
                )
            }
        } else {
            item(key = "soundscapes") {
                MochiListCard {
                    state.items.forEach { item ->
                        // 页面只拿到 id，氛围对象从目录里换回来，回调仍然是完整的氛围。
                        val scene = SoundscapeCatalog.byId(item.id)
                        MochiListRow(
                            title = item.title,
                            subtitle = item.description,
                            value = item.weather,
                            onClick = { if (scene != null) onToggle(scene) },
                            checked = item.active,
                            status = {
                                if (item.recommended) {
                                    MochiListStatusChip(
                                        text = "推荐",
                                        icon = { tint ->
                                            MochiLucideIcon(
                                                name = "sparkles",
                                                tint = tint,
                                                contentDescription = null,
                                            )
                                        },
                                    )
                                }
                            },
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (item.offline) {
                                        // 内置素材不占流量，给个图标说明它随包安装。
                                        MochiLucideIcon(
                                            name = "download",
                                            contentDescription = "已内置",
                                        )
                                    }
                                    MochiIconButton(
                                        onClick = { if (scene != null) onPreview(scene) },
                                        size = MochiButtonDefaults.IconSizeSmall,
                                    ) {
                                        MochiLucideIcon(
                                            name = "play",
                                            contentDescription = "试听",
                                        )
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }

        if (state.presets.isNotEmpty()) {
            item(key = "presets") {
                MochiListCard {
                    state.presets.forEach { preset ->
                        MochiListRow(
                            title = preset.name,
                            value = "${preset.layers.size} 层",
                            trailing = {
                                MochiIconButton(
                                    onClick = { onDeletePreset(preset.id) },
                                    size = MochiButtonDefaults.IconSizeSmall,
                                ) {
                                    MochiLucideIcon(
                                        name = "trash",
                                        contentDescription = "删除",
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
