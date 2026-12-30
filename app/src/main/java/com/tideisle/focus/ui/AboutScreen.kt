package com.tideisle.focus.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.tideisle.focus.BuildConfig
import com.tideisle.focus.R
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiHeroIconButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyLargeTitleScaffold
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/** 图标底色，与自适应图标里的底色一致，接缝处看不出来。 */
private val IconBackground: Color = Color(0xFFFBCD4E)

/** 源码仓库地址，「仓库」那一颗按钮跳这里。 */
private const val RepoUrl: String = "https://github.com/1660757572/xiyu_focus"

/** 打开仓库页面。设备上没有能打开链接的应用时静默跳过，不能因此崩掉。 */
private fun openRepo(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, RepoUrl.toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/** 关于页里能展开看全文的条目。 */
private enum class AboutTopic(val title: String) {
    Privacy("用户隐私与协议"),
    Licenses("开源许可"),
    ThirdParty("第三方开源许可"),
    Disclaimer("免责声明"),
    Developer("开发人员"),
}

/**
 * 「关于」二级页。
 *
 * 版式照着成熟应用的关于页来：图标与版本号居中，
 * 一排圆形入口点开就能看全文，下面一张卡片列出其余条目。
 *
 * @param onBack 返回键。
 * @param modifier 作用在整页上。
 */
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheet = rememberMochiSheetState()
    var topic by remember { mutableStateOf<AboutTopic?>(null) }
    // 「仓库」那颗按钮要跳到浏览器里，得拿得到上下文。
    val context = LocalContext.current

    MochiLazyLargeTitleScaffold(
        title = "关于",
        modifier = modifier,
        navigationIcon = { MochiBackButton() },
    ) {
        item(key = "about-header") {
            AboutHeader()
        }
        item(key = "about-actions") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AboutAction(
                    icon = "shield",
                    label = "隐私",
                    onClick = { topic = AboutTopic.Privacy },
                )
                AboutAction(
                    icon = "logo-github",
                    label = "仓库",
                    onClick = { openRepo(context) },
                )
                AboutAction(
                    icon = "info",
                    label = "声明",
                    onClick = { topic = AboutTopic.Disclaimer },
                )
            }
        }
        item(key = "about-list") {
            MochiListSection {
                MochiListRow(
                    title = "开发人员",
                    subtitle = "版本与构建信息",
                    value = BuildConfig.VERSION_NAME,
                    onClick = { topic = AboutTopic.Developer },
                    chevron = true,
                )
                MochiListRow(
                    title = "用户隐私与协议",
                    subtitle = "数据都留在本机，不上传",
                    onClick = { topic = AboutTopic.Privacy },
                    chevron = true,
                )
                MochiListRow(
                    title = "开源许可",
                    subtitle = "本应用用到的开源组件",
                    onClick = { topic = AboutTopic.Licenses },
                    chevron = true,
                )
                MochiListRow(
                    title = "第三方开源许可",
                    subtitle = "素材与字体等第三方内容",
                    onClick = { topic = AboutTopic.ThirdParty },
                    chevron = true,
                )
                MochiListRow(
                    title = "免责声明",
                    onClick = { topic = AboutTopic.Disclaimer },
                    chevron = true,
                )
            }
        }
    }

    val current = topic
    // 面板的内容跟着条目走，面板本身由库的状态控制开关。
    LaunchedEffect(current) {
        if (current != null) sheet.show() else sheet.hide()
    }
    if (current != null) {
        MochiSheet(state = sheet, onDismiss = { topic = null }) {
            MochiSheetHeader(
                title = current.title,
                actions = {
                    MochiBarButton(text = "完成", onClick = {
                        topic = null
                        sheet.hide()
                    })
                },
            )
            MochiSheetContent {
                Text(
                    text = aboutBody(current),
                    style = MochiTheme.textStyles.bodyMedium,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * 关于页顶部的图标、名称与版本号。
 */
@Composable
private fun AboutHeader() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = MochiDefaults.SectionSpacing),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(MochiTheme.shapes.extraLarge)
                .background(IconBackground),
            contentAlignment = Alignment.Center,
        ) {
            // 自适应图标的前景是 108 画布里中间 72 的那块，原样铺进来会显小。
            // 放大到 1.5 倍正好让黄底填满方块，动物回到启动图标里的大小。
            Image(
                painter = painterResource(R.mipmap.ic_launcher_foreground),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .scale(1.5f),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text("汐屿 Tideisle", style = MochiTheme.textStyles.titleLarge)
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .clip(MochiTheme.shapes.full)
                .background(MochiDefaults.fill())
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Text(
                text = BuildConfig.VERSION_NAME,
                style = MochiTheme.textStyles.footnote,
                color = MochiTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "独自沉浸式专注",
            style = MochiTheme.textStyles.bodyMedium,
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 一枚圆形入口。
 */
@Composable
private fun AboutAction(
    icon: String,
    label: String,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        MochiHeroIconButton(
            onClick = onClick,
            style = MochiButtonStyle.Filled,
            size = 44.dp,
        ) {
            MochiLucideIcon(
                name = icon,
                contentDescription = label,
                size = 20.dp,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MochiTheme.textStyles.footnote,
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 每个条目展开后要显示的正文。 */
private fun aboutBody(topic: AboutTopic): String = when (topic) {
    AboutTopic.Privacy ->
        "汐屿不收集任何个人信息，也不联网上传。专注记录、任务与岛屿状态都保存在本机，" +
            "卸载应用即一并删除。应用只申请四项系统权限：使用情况访问、通知、后台运行与精确闹钟，" +
            "每一项的用途都写在「权限」页里，缺少哪一项都不影响其余功能。"

    AboutTopic.Licenses ->
        "本应用基于以下开源组件构建：\n" +
            "· Jetpack Compose 与 AndroidX（Apache License 2.0）\n" +
            "· Media3 ExoPlayer（Apache License 2.0）\n" +
            "· Room 与 DataStore（Apache License 2.0）\n" +
            "· mochi-compose 组件库（MIT License）\n" +
            "· Lucide 图标（ISC License）"

    AboutTopic.ThirdParty ->
        "应用内的全部声音素材都由程序实时合成，没有打包任何录音文件，" +
            "因此不涉及第三方音频授权。图标基于 Lucide 图标集绘制。"

    AboutTopic.Disclaimer ->
        "本应用按「现状」提供，不对使用结果作任何明示或暗示的保证。" +
            "专注时长与生长值仅供自我参考，不构成任何健康建议。" +
            "请合理安排休息，长时间专注后记得起身活动。"

    AboutTopic.Developer ->
        "汐屿 Tideisle 是一款独自沉浸式的专注应用。\n" +
            "版本 ${BuildConfig.VERSION_NAME}\n" +
            "构建 ${BuildConfig.BUILD_TYPE}\n" +
            "所有数据保存在本机，不联网上传。"
}
