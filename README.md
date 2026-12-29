# 汐屿 Tideisle

> 专注、正念、白噪音，通过专注时间，建立小岛

安卓专注应用。岛屿会随专注时长长大，音景在专注时持续播放，生长值按纯度与连续性结算。

界面**只使用** [`mochi-compose`](https://github.com/feice11/mochi-compose) 0.8.5（`mochi-icons` / `mochi-ios` / `mochi-nothing`），未引入 Material3、Material Icons、Coil 或任何其它 UI 库。

## 构建

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot'
.\gradlew.bat :app:assembleDebug     # 调试包
.\gradlew.bat :app:assembleRelease   # 签名发布包
.\gradlew.bat :app:lintDebug         # 静态检查
```

- 工具链：AGP 9.5.1（内置 Kotlin）、Kotlin 2.4.20、Compose 1.13.0-beta01、Room 2.8.5、KSP 2.3.12、Gradle 9.8.2。
- `compileSdk = 37` + `compileSdkMinor = 1`（Compose 1.13 的 AAR 元数据要求）。
- `gradle.properties` 里 `kotlin.incremental.useClasspathSnapshot=false`：Android SDK 在 C 盘、工程在 D 盘时，Kotlin 的 classpath 快照会报「this and base files have different roots」。

## 模块

| 模块 | 职责 |
|---|---|
| `app` | 导航壳、四标签、运行时换肤、大屏双栏、依赖装配 |
| `core:design` | 三套外观（Mochi / iOS / Nothing）、汐屿色板、共享顶栏标识 |
| `core:data` | Room 9 张表、生长值与阶段规则、DataStore 设置、会话草稿 |
| `core:audio` | Media3 四层混音、音频焦点、程序化音景合成 |
| `core:sync` | 同步队列、离线操作记录 |
| `feature:focus` | 计时状态机、纯度与离场判定、结算页 |
| `feature:island` | 岛屿 2.5D 绘制、六阶段地貌、潮痕与天气 |
| `feature:sound` | 音景库、混音台、预设 |
| `feature:stats` | 统计图表、任务、岛志、周报 |
| `feature:social` | 自习室、岛屿参观、组队挑战 |

## 三套外观

三套都挂在**同一个** `MochiTheme(look = …)` 调用点上（`core/design/TideisleTheme.kt`）——
分成三棵子树会让导航状态在换肤时被重建。

- **汐屿（Mochi）**：主色换成深海青 `#1F4B4A`，其余保持 Mochi 的白卡片列表。
- **iOS**：用 `mochi-ios` 的系统颜色与液态玻璃。
- **Nothing**：黑白灰配红色强调，用 `mochi-nothing` 的原生配色。

三套统一打开 `MochiGlassDefaults.Regular`（液态玻璃）与 `MochiTopBarStyle.GradientBlur`
（渐进式模糊顶栏：模糊自上而下逐渐减弱，没有硬边界）。页面代码不按外观分支。

## 共享顶栏

mochi-compose 的共享顶栏靠 `navId` 配对：两页用同一个 `navId`，
顶栏控件会连续变形到另一页的样子，而不是淡出再淡入。标识定义在
`core/design/TideisleBarIds.kt`，按语义取名、不带路由前缀。

已接的配对：

- 专注 → 专注进行 → 结算：圆形按钮 ↔ 「结束」↔「完成」
- 专注 → 音景库 → 混音台：音景库图标 ↔ 混音台图标 ↔「试听」
- 数据 → 周报：周报图标 ↔「导出」（导出的入口只有顶栏这一处，正文不再摆通栏按钮）
- 子页统一用 `MochiBackButton` 返回，它自动登记为保留标识 `mochi.back`。

## 大屏适配

- 宽度分类用 `MochiDefaults.widthClass()`：`<600dp` 底栏、`600–840dp` 侧边导航栏、`≥840dp` 侧边导航栏 + 双栏。
- `≥840dp`（Expanded）时「岛」页改为双栏：左侧岛屿常驻，右侧专注设置，不把手机布局拉伸。
- `AndroidManifest.xml` 声明 `configChanges`，窗口尺寸变化不重建 Activity，页面与滚动位置不丢。
- 根部提供 `LocalMochiReflowSpec = MochiMotionTokens.Page`，换位动画与库内目录页、标签页切换用同一条曲线。

## 音频

音景不打包二进制素材：10 种程序化纹理合成为 12 秒等功率无缝循环片段写入 cacheDir，
再由 Media3 循环播放。安装包不因音频变大。

- 采样率 44100Hz，每条层一份素材（`音景_层_v变体`），同一条音景的不同层用不同纹理，
  不会互相覆盖成同一段声音。
- **素材延迟合成**：铺一层（`setMix`）只记状态，不合成文件；
  真正要出声（`apply`）才在后台线程合成。
  合成一段要几秒，进应用就把整段算出来会拖慢首帧。
- **进专注页预热**：进「专注」标签时后台 `prepare()` 把当前音景的素材先备好，
  用户按下开始就立刻出声，不必等合成。
- 应用自己不会响：「进入应用即播放」默认关，「专注时播放」默认开，
  两个开关都在「我的 → 音景」里。

## 本轮新增

- **引导改四步**：介绍 app → 默认时长滚轮 → 默认音景试听 → 默认强度与提醒，
  结束时把时长、强度、音景与通知开关写回设置。
- **时长用滚轮**：`MochiWheelPicker`，1–120 分钟；「我的 → 专注」里可改默认时长与默认强度。
- **外观二级页**（我的 → 外观）：三套配色、液态玻璃（无/标准/厚实/蓝染）、
  顶栏样式（无效果/均匀磨砂/渐进式模糊/纯色渐隐/半透明渐隐）、
  颜色来源（品牌色/壁纸取色）与对比度、深浅色与纯黑深色、列表样式。
  单选行画对勾，不只给读屏状态。
- **权限二级页**（我的 → 权限）：使用情况访问、通知、后台运行、精确闹钟，
  每项写清用途，并给到系统对应页面的入口。
- **不要分心**：专注时跑到别的应用就提醒，离开超过宽限期发通知，
  超过允许次数直接作废这一轮并把原因写进结算页；白名单页可放行指定应用。
- **字号与高对比度**：字号档位真的改文字缩放（`LocalDensity`），
  高对比度接到外观配色上；账号相关设置已删除。

## 专注流程

- 岛页和专注页共用同一个开始入口 `startFocusSession()`：按一次开始才真正开一轮计时，
  不会推到一个没有会话的运行页。已经在计时时只回到运行页，不重开一轮。
- 结算是这一轮的终点：顶栏「完成」和系统返回键都回到标签页，不再退回已经结束的运行页。
- 同一次会话只结算一次。结算后计时状态机复位，运行页不会留着上一次的倒计时。
- 进程被杀或设备重启后，下一次打开会按时间戳恢复会话，已经到点的直接补结算给用户看。
- 设置的落盘走应用级作用域：界面作用域会随页面销毁把还没写完的写入一起取消掉，
  引导完成、外观切换这些都不能用它。

## 离场与保活

- 应用前后台切换接进计时状态机：离开超过 10 秒记一次离场，60 秒以上判中断。
- 熄屏期间不算离场；来电、闹钟、别的应用放声音抢走音频焦点时，这段时间算被中断，不算离开。
- 有会话在跑就拉起前台服务（`FocusService`），通知常驻，暂停与结束两个动作直接作用在计时状态机上。
- 计时基准是「开始时刻 + 目标时长」：离开的这段时间一直在走，
  中断后选「继续」不会把这段时间白送回来；进程恢复后也从原处接着走。
- 「不要分心」的判定与提醒在 app 层（`DistractionMonitor`）：
  查前台应用要用使用情况访问权限，发通知要通知权限。
  查前台时从上次看到的事件往后查——只查最近几秒的话，离开超过几秒就查不到任何事件，
  「已经离开很久」反而永远判定不出来。

## 结算规则

生长值 = 专注分钟 × 纯度系数 × 连续性加成 × 模式系数 + 任务奖励。

- 纯度系数：≥95% → 1.15；80–95% → 1.00；<80% → 0.85；中断 → 0.80。
- 连续加成：每天 +2%，上限 20%。
- 每日上限 480 生长值。
- 阶段阈值：0 / 120 / 600 / 1800 / 4200 / 9000。
- 离场判定：<10s 不记；10–60s 记一次；>60s 判中断；累计 >90s 或 ≥4 次按 0.8 结算。
- 熄屏与来电不计离场。

## 设计规范自检

`:app:lintDebug` 跑的是 mochi-compose 自带的设计规则（`MochiFullWidthButton`、
`MochiTooManyCards`、`MochiInlineMotion`、`MochiNestedCard`、`MochiCircularCorner` 等），
当前 **0 error、0 hint**，剩下 4 条 warning 都是「依赖有新版本」的提示。

工程里守住的规矩：

- 正文按钮按内容宽度排布，不铺满整行；只有导出这类动作留在顶栏。
- 一屏最多 4 张卡片：设置页只给「外观 / 通知 / 专注 / 无障碍」套卡片，
  社交开关和账号入口直接放在背景上。
- 页面动效统一取 `MochiMotionTokens` 档位：窗口换位用 `Page`，卡片收起用库内默认 `Settle`。
- 圆角只用 `MochiTheme.shapes` 与 `MochiRoundedRectangle`，阴影只用 `MochiTheme.shadows`；
  工程代码零 `RoundedCornerShape`、零 `Modifier.shadow`。
- 全工程零 `material3` / `material` / `Material Icons` / `coil` 引用。

## 渲染开销

- 岛屿画布是慢速画面，每 50 毫秒重画一次（约每秒二十帧），
  不走每帧都重画的无限动画：整屏渐变每帧重画既费电，
  在没有硬件加速的设备上还会把 CPU 吃满。
- 换肤动画由 `MochiTheme(look = …)` 自带的转场盒负责，
  外面不再套一层 `MochiThemeRevealHost`——多套一层只会多出一整屏的离屏图层。

## 交付物

`pack.ps1` 把成果收进 `dist/`：

- `Tideisle-0.0.1-release.apk`：R8 混淆 + 资源压缩后的签名包。
- `Tideisle-0.0.1-debug.apk`：带调试符号的调试包。
- `Tideisle-0.0.1-source.zip`：全部源码与构建脚本，不含构建产物和本机路径
  （`local.properties` 换成 `local.properties.example`）。

```powershell
& 'D:\Code\xiyu_focus\pack.ps1'
```

## 签名

发布包用仓库内的 `app/keystore/tideisle-release.jks` 签名，别名与口令均为 `tideisle`。
这是演示用的密钥，正式发布前请替换为自有密钥。
