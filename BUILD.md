# 构建与打包

这份文档讲怎么把汐屿编译成安装包。app 本身的功能与用法见 [README.md](README.md)。

## 工具链

| 组件 | 版本 |
|---|---|
| Gradle | 9.8.2 |
| Android Gradle Plugin | 9.5.1（内置 Kotlin 插件） |
| Kotlin | 2.4.20 |
| Compose | 1.13.0-beta01 |
| Room | 2.8.5 |
| KSP | 2.3.12 |
| JDK | 21 |

AGP 9 自带 Kotlin 支持，`settings.gradle.kts` 里**不要**再声明 `org.jetbrains.kotlin.android` 插件。

`compileSdk = 37` 配 `compileSdkMinor = 1`：Compose 1.13 的 AAR 元数据要求这个组合。

`gradle.properties` 里的 `kotlin.incremental.useClasspathSnapshot=false` 不是可选项。Android SDK 在 C 盘、工程在 D 盘时，Kotlin 的 classpath 快照会报「this and base files have different roots」。

## 编译

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot'
.\gradlew.bat :app:assembleDebug     # 调试包
.\gradlew.bat :app:assembleRelease   # 签名发布包
.\gradlew.bat :app:lintDebug         # 静态检查
```

两个 Gradle 构建不要并行跑。R8 会同时写 `classes.dex`，撞上文件锁会报「另一个程序正在使用此文件」。需要连续构建时先 `.\gradlew.bat --stop`。

## 静态检查

`:app:lintDebug` 会跑 mochi-compose 自带的设计规则：`MochiFullWidthButton`、`MochiTooManyCards`、`MochiNestedCard`、`MochiInlineMotion`、`MochiCircularCorner` 等。

`abortOnError = false`，所以构建不会因为规则失败而中断，**要人工读** `app/build/reports/lint-results-debug.txt`。当前状态是 0 error、0 hint，4 条 warning 全是「依赖有新版本」。

工程里守住的规矩：

- 正文按钮按内容宽度排布，不铺满整行；只有导出这类动作留在顶栏。
- 一屏最多 4 张卡片。
- 页面动效统一取 `MochiMotionTokens` 档位，不在应用层直接写 spring 或 tween。
- 圆角只用 `MochiTheme.shapes` 与 `MochiRoundedRectangle`，阴影只用 `MochiTheme.shadows`；工程代码零 `RoundedCornerShape`、零 `Modifier.shadow`。
- 全工程零 `material3` / `material` / `Material Icons` / `coil` 引用，`_vendor/check-imports.ps1` 会在输出 `ALL_MOCHI_IMPORTS_OK`。

## 模块

| 模块 | 职责 |
|---|---|
| `app` | 导航壳、四标签、运行时换肤、大屏双栏、依赖装配 |
| `core:design` | 三套外观、汐屿色板、共享顶栏标识 |
| `core:data` | Room 9 张表、生长值与阶段规则、DataStore 设置、会话草稿 |
| `core:audio` | Media3 四层混音、音频焦点、程序化氛围合成 |
| `core:sync` | 同步队列、离线操作记录 |
| `feature:focus` | 计时状态机、纯度与离场判定、结算页 |
| `feature:island` | 岛屿 2.5D 绘制、六阶段地貌、潮痕与天气 |
| `feature:sound` | 氛围库、混音台、预设 |
| `feature:stats` | 统计图表、任务、岛志、周报 |

## 三套外观怎么挂

三套都挂在**同一个** `MochiTheme(look = …)` 调用点上（`core/design/TideisleTheme.kt`）。分成三棵子树会让导航状态在换肤时被重建。

统一打开 `MochiGlassDefaults.Regular`（液态玻璃）与 `MochiTopBarStyle.GradientBlur`（渐进式模糊顶栏）。页面代码不按外观分支。

共享顶栏靠 `navId` 配对：两页用同一个 `navId`，顶栏控件连续变形到另一页的样子，而不是淡出再淡入。标识定义在 `core/design/TideisleBarIds.kt`。

## 音频素材

氛围不打包二进制素材：10 种程序化纹理合成为 12 秒等功率无缝循环片段写入 cacheDir，再由 Media3 循环播放。

- 采样率 44100Hz，每条层一份素材，同一氛围的不同层用不同纹理。
- 铺一层（`setMix`）只记状态，不合成文件；真正要出声（`apply`）才在后台线程合成。
- 进「专注」标签时后台 `prepare()` 预热素材。
- 一次最多启用 5 条氛围，每条氛围三到四层：层数再多，开机合成会拖慢启动。
- 每条氛围有自己的总音量（`MixState.ambienceVolumes`），压在它每一层上；层音量再乘这一条。
- `_vendor/check-audio.ps1` 会校验采样率与循环无缝性，输出 `RESULT=PASS`。

## 实时活动与媒体通道

`app/focus/LiveActivityService.kt` 是一个 `MediaSessionService`：

- 会话上挂的播放器放的是无声素材（`AudioMixer.silenceAsset()`），只为让系统肯接管播放控制；真正发声的是混音引擎里的层。
- 播放器的开关跟着氛围走：用户在媒体卡片上按暂停，混音引擎跟着停（`Player.Listener.onPlayWhenReadyChanged`）。
- **通知与前台状态自己管**（重写 `onUpdateNotification`）：库里的默认实现要求有控制器连着会话才发通知，我们没有控制器，通知就永远发不出去，
  服务会被系统判定为「十秒内没进前台」而直接杀掉应用（`ForegroundServiceDidNotStartInTimeException`）。通知渠道也要自己建，否则系统不认这张通知。
- 通知整张自己画：专注在跑时显示计时（倒计时用 `setChronometerCountDown`，正计时往上加），没有专注时显示氛围控制；暂停时计时器不走。
- 常驻通知用 `setShowNotificationForIdlePlayer(ALWAYS)`，服务在两样都没有可展示内容时自己停下。

## 计时

- 计时以「开始时刻加目标时长」为准，不靠内存里的逐秒累加。
- 暂停的那段时间单独记着，恢复时接回基准；进程被杀后恢复时用草稿里记的单调时钟接着算，重启过（开机计数变了）才退回系统时间。
- 应用在后台时心跳十秒一格，回到前台先按准的算一次（`FocusEngine.refresh`），页面不会停在离开前的那一秒。
- 主动放弃会立刻清掉草稿：重开应用时这一轮已经结束，不会被当成「还在跑」接着走。


## 渲染开销

- 岛屿画布每 50 毫秒重画一次（约每秒二十帧），不走每帧都重画的无限动画。
- 换肤动画由 `MochiTheme(look = …)` 自带的转场盒负责，外面不再套一层 `MochiThemeRevealHost`。

## 打包

```powershell
& 'D:\Code\xiyu_focus\pack.ps1'
```

产物收进 `dist/`：

| 文件 | 说明 |
|---|---|
| `Tideisle-0.0.2-release.apk` | R8 混淆 + 资源压缩后的签名包 |
| `Tideisle-0.0.2-debug.apk` | 带调试符号的调试包 |
| `Tideisle-0.0.2-source.zip` | 全部源码与构建脚本，不含构建产物和本机路径（`local.properties` 换成 `local.properties.example`） |

`dist/` 不进版本库，安装包走 Release 附件。

## 发版

```powershell
git add -A
git commit -m '…'
git push origin main
& 'D:\Code\xiyu_focus\publish-release.ps1' -Tag 'v0.0.2' -Version '0.0.2'
```

`publish-release.ps1` 走 GitHub API 建 Release 并上传 `dist/` 里的三个附件。凭据不在脚本里：它通过 `git credential fill` 从 Windows 凭据管理器取令牌，令牌只留在进程变量中，不打印、不进命令行、不落盘。同名 tag 的 Release 已存在就复用，不重复创建。

## 签名

发布包用仓库内的 `app/keystore/tideisle-release.jks` 签名，别名与口令均为 `tideisle`。

**这是演示用的密钥，口令写在 `app/build.gradle.kts` 里，正式发布前请替换为自有密钥。**
