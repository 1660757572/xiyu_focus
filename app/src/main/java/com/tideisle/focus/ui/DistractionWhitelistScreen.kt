package com.tideisle.focus.ui

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.tideisle.focus.AppContainer
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyLargeTitleScaffold
import kotlinx.coroutines.launch

/**
 * 「不要分心」的白名单。
 *
 * 白名单里的应用不算分心：在这些应用里待多久都只是「暂时离开」，
 * 计时不会因此被判定成离场。
 *
 * @param container 依赖装配，用来读设置并写回。
 * @param onBack 返回键。
 * @param modifier 作用在整页上。
 */
@Composable
fun DistractionWhitelistScreen(
    container: AppContainer,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var whitelist by remember { mutableStateOf(container.currentWhitelist.value) }
    var keyword by remember { mutableStateOf("") }

    // 只列用户能点开的应用：桌面上有的才算一个真的在用的应用。
    val installed = remember {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        context.packageManager
            .queryIntentActivities(launcher, 0)
            .map { info ->
                val pkg = info.activityInfo.packageName
                val label = context.packageManager
                    .getApplicationLabel(info.activityInfo.applicationInfo)
                    .toString()
                pkg to label
            }
            .distinctBy { it.first }
            .sortedBy { it.second }
    }

    val visible = remember(installed, keyword) {
        val key = keyword.trim()
        if (key.isEmpty()) installed else installed.filter { it.second.contains(key, true) }
    }

    MochiLazyLargeTitleScaffold(
        title = "白名单",
        subtitle = "这些应用里的离开不算分心",
        modifier = modifier,
        navigationIcon = { MochiBackButton() },
    ) {
        item(key = "whitelist-search") {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                MochiTextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    placeholder = "搜索应用",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item(key = "whitelist-list") {
            MochiListSection(header = "已安装的应用") {
                visible.forEach { (pkg, label) ->
                    val picked = pkg in whitelist
                    MochiListRow(
                        title = label,
                        subtitle = pkg,
                        // 白名单能同时选多个，所以给复选框而不是单选的对勾，
                        // 未选中时也要看得见框在哪里。
                        trailing = {
                            MochiCheckbox(checked = picked, onCheckedChange = null)
                        },
                        toggleableState = ToggleableState(picked),
                        onClick = {
                            val next = if (picked) whitelist - pkg else whitelist + pkg
                            whitelist = next
                            container.applicationScope.launch {
                                container.settings.setDistractionWhitelist(next.joinToString(","))
                            }
                        },
                    )
                }
            }
        }
    }
}
