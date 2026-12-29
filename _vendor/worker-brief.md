# 汐屿 Android 端开发规范（给各模块开发者）

## 0. 项目概况

- 工程根目录：`D:\Code\xiyu_focus`
- 包名根：`com.tideisle`
- 模块：`app`、`core:design`、`core:data`、`core:audio`、`core:sync`、`feature:focus`、`feature:island`、`feature:sound`、`feature:stats`、`feature:social`
- 语言 Kotlin 2.4.20，AGP 9.5.1，Compose 1.13.0-beta01，JDK 21 target
- UI 组件库**只允许** `io.github.feice11:mochi-compose:0.8.5` 及其子模块（icons / ios / nothing）
- **禁止**引入 `androidx.compose.material3`、Material Icons、Coil 等其他 UI 库

## 1. Mochi API 参考

`D:\Code\xiyu_focus\_vendor\mochi-api-full.txt` —— mochi-compose 0.8.5 的**全部公开 API 完整签名**（按源文件分节）。
写任何组件调用前先在这里查确切签名，不要凭记忆猜参数名。

另有设计规范原文：`D:\Code\xiyu_focus\_vendor\docs\*.md`（wide-screens / looks / theme / design-principles / application-integration 等）。

## 2. 硬性 UI 规范（违反会被 lint 判红）

1. **只用 Mochi 组件**。文字用 `ui.feice.mochi.basic.Text`，不要用 material3 的 `Text`。
2. **图标**用 `ui.feice.mochi.icons.MochiLucideIcon("name", contentDescription = "…")`。
   名称见 lucide.dev。图标必须给 `contentDescription`（旁边已有文字时传 `null`）。
3. **圆角**只能用 `MochiRoundedRectangle`、`MochiCapsule`、`MochiConcentric`（见 `ui.feice.mochi.shape`），
   禁用 `RoundedCornerShape`。
4. **阴影**只能用 `MochiTheme.shadows` + `drawMochiShadow`，禁用 `Modifier.shadow` / `shadowElevation`。
5. **文字样式**只能取 `MochiTheme.textStyles.*`，不要自己写 `fontSize`。
   `TextStyle.emphasized()` / `.prominent()` 由 Mochi 提供。
6. **间距**用 `MochiDefaults.PageHorizontalPadding`（16dp）、`MochiDefaults.SectionSpacing`（28dp）、
   `MochiDefaults.StageSpacing`（36dp）。不要自造一套。
7. **卡片层级最多一层**。`MochiListCard` 不要套 `MochiListCard`。
   英雄区块、指标读数、空状态直接放页面上，不要再包一层卡片。
8. **按钮选择**：
   - 单个页面内的主操作（播放/暂停）→ `MochiHeroIconButton`（64dp）
   - 通用图标动作（关闭、添加、分享、删除）→ `MochiIconButton`
   - 有文字的动作 → `MochiButton`（不要加前置图标）
   - 成对语义操作 → `MochiButtonGroup`
9. **触控目标不小于 44dp**（Mochi 默认 48dp）。
10. **文案**：不把标题与计数用「·」粘在一起（计数放 `value`，解释放 `subtitle`）。
    不用 emoji 装饰，不用渐变背景，不用「不是 X，而是 Y」句式。
11. **无障碍**：图标有 `contentDescription`；控件有真实 `enabled` 状态；尊重系统的「减弱动态效果」。
12. 不要在页面里按外观（主题）分支，也不要给组件传外观专属颜色。颜色由 `MochiTheme` 统一接管。

## 3. 页面骨架

```kotlin
MochiLazyLargeTitleScaffold(title = "标题", subtitle = "…", navigationIcon = { … }, actions = { … }) {
    item { … }   // LazyListScope
}
```
- 一级页（带分组标题的设置页）用 `MochiLazyCompactTitleScaffold`。
- 没有分组标题的滚动页用 `MochiLazyLargeTitleScaffold`。
- 两者都已处理安全区，不要再叠 `safeDrawingPadding()` 或 `innerPadding`。
- 内容宽度上限 640dp 由骨架自动处理，不要自己限宽。

## 4. 列表

```kotlin
MochiListCard {
    MochiListRow("标题", subtitle = "…", value = "…", onClick = { … }, chevron = true)
}
```
`MochiListRow` 默认 `leadingStyle = MochiListLeadingStyle.Symbol`；只有顶层系统目录才用
`MochiListIconTile` + `MochiListLeadingStyle.Tile`。行内不要自己挂 `clickable(indication=…)`，
用 `MochiListRow` 自带的 `onClick` / `selected` / `toggleableState`。

## 5. 可用的领域模型（core:data，均为纯 Kotlin，可直接用）

- `com.tideisle.core.data.model.FocusMode`（Pomodoro/Forward/Deep/Task/Together，含 `label`、`modeCoefficient`）
- `com.tideisle.core.data.model.SessionStatus`（Completed/Abandoned/Interrupted/Recovered）
- `com.tideisle.core.data.model.FocusIntensity`（Gentle/Standard/Strict/Extreme）
- `com.tideisle.core.data.model.FocusSession`（`isEffective`、`completion`、`focusMinutes`）
- `com.tideisle.core.data.model.GrowthEvent`
- `com.tideisle.core.data.model.IslandStage`（礁核…浮屿群，含 `threshold`、`next`、`progressWithin(gp)`）
- `com.tideisle.core.data.model.IslandState`（`stageProgress`、`toNextStage`）
- `com.tideisle.core.data.model.WeatherKind`、`SeasonKind`、`TideMarkLevel`
- `com.tideisle.core.data.model.FocusTask`、`TaskPriority`、`TaskStatus`
- `com.tideisle.core.data.model.DailyStat`、`Achievement`、`SoundPreset`、`SoundLayerConfig`、`MixEq`
- `com.tideisle.core.data.model.GrowthRules`（`settle(...)`、`purityCoefficient`、`streakBonus`）
- `com.tideisle.core.data.model.ShellRules`
- `com.tideisle.core.data.util.TideisleClock`（`today()`、`localDate()`、`shiftDate()`、`startOfLocalDay()`、`currentHour()`）

## 6. 可用的设计层（core:design）

- `com.tideisle.core.design.TideisleColors`（品牌色与岛态色）
- `com.tideisle.core.design.TideisleTheme`（枚举 Mochi/Ios/Nothing，含 `look`、`displayName`、`description`）
- 根主题在 app 模块装配：`TideisleTheme(theme = …) { … }`

## 7. 仓库层（core:data）

- `FocusRepository(sessionDao, dailyStatDao)`：`append`、`appendGrowth`、`observeSessions`、
  `observeRecentSessions`、`observeGpTotal`、`observeGrowthEvents`、`observeDailyStats`、`observeToday`、
  `recentDailyStats`、`streakDays`
- `IslandRepository(islandDao)`：`observeIsland`、`findIsland`、`save`、`applyGrowth`、`place`、`observeItems`
- `TaskRepository(taskDao)`：`observeTasks`、`openTasks`、`find`、`save`、`delete`、`accumulate`
- `SoundPresetRepository(presetDao)`：`observePresets`、`countPresets`、`save`、`delete`
- `AchievementRepository(achievementDao)`：`observeAchievements`、`find`、`unlock`
- `TideisleSettings(context)`：设置项的 Flow 与 setter（见源码）

## 8. 音频层（core:audio）

- `com.tideisle.core.audio.Soundscape`、`SoundscapeCatalog`：音景目录与层结构
- `com.tideisle.core.audio.MixState`、`AudioLayer`：混音状态
- `com.tideisle.core.audio.AudioMixer`：Media3 多播放器叠加混音

## 9. 验收

- 必须能 `:feature:xxx:assembleDebug` 通过（编译期零错误）。
- 代码注释用中文，解释「为什么」，不复述代码在做什么。
- 不要写测试文件。
- 不要修改其它模块的文件（各写各的文件）。
- 完成后在回复里列出：新增文件清单、对外暴露的入口函数、已知未实现项。
