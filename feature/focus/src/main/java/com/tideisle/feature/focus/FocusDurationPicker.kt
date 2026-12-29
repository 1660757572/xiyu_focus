package com.tideisle.feature.focus

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.picker.MochiWheelPicker

/**
 * 滚轮上的时长档位，单位分钟。
 *
 * 档位从 1 分钟排到 120 分钟。步进器一次只走 5 分钟，想从 5 分钟拉到两小时要按很久，
 * 滚轮一推就能跨过大段距离；档位本身保持稀疏，滚过头时也能看清落点。
 */
val FocusDurationMinutes: ImmutableList<Int> = persistentListOf(
    1, 3, 5, 10, 15, 20, 25, 30, 45, 60, 90, 120,
)

/** 滚轮上显示的档位文字。 */
private val FocusDurationLabels: ImmutableList<String> = FocusDurationMinutes.map { it.toString() }.toImmutableList()

/**
 * 滚轮占的宽度。
 *
 * 数字最长三位，加上单位与滚轮自己的内边距，窄一点会把「120」裁掉。
 */
private val FocusDurationWheelWidth = 116.dp

/**
 * 把分钟数对齐到滚轮上的档位。
 *
 * 取不小于它的最近一档；已经超过最大档时落在最后一档。这样即使上层传进来的
 * 时长不在档位里（比如 7 分钟），滚轮也有一个能停住的位置。
 *
 * @param minutes 分钟数。
 * @return 档位下标。
 */
fun focusDurationIndex(minutes: Int): Int {
    val index = FocusDurationMinutes.indexOfFirst { it >= minutes }
    return if (index >= 0) index else FocusDurationMinutes.lastIndex
}

/**
 * 时长滚轮。
 *
 * 选中项的分钟数由 [onMinutesChange] 抛给上层，秒数的换算（分钟乘 60）交给调用方，
 * 这样设置页的默认时长（分钟）和专注页的目标时长（秒）都能用同一个滚轮。
 *
 * @param minutes 当前分钟数。
 * @param onMinutesChange 滚轮停下后调用，参数是新的分钟数。
 * @param modifier 作用在滚轮上。
 */
@Composable
fun FocusDurationWheel(
    minutes: Int,
    onMinutesChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    MochiWheelPicker(
        items = FocusDurationLabels,
        selectedIndex = focusDurationIndex(minutes),
        onSelectedIndexChange = { onMinutesChange(FocusDurationMinutes[it]) },
        modifier = modifier.width(FocusDurationWheelWidth),
        visibleCount = 3,
        label = "分钟",
    )
}
