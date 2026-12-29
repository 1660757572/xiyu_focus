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
| `core:audio` | Media3 四层混音、音频焦点、程序化音景合成 |
| `core:sync` | 同步队列、离线操作记录 |
| `feature:focus` | 计时状态机、纯度与离场判定、结算页 |
| `feature:island` | 岛屿 2.5D 绘制、六阶段地貌、潮痕与天气 |
| `feature:sound` | 音景库、混音台、预设 |
| `feature:stats` | 统计图表、任务、岛志、周报 |
| `feature:social` | 自习室、岛屿参观、组队挑战 |

## 三套外观怎么挂

三套都挂在**同一个** `MochiTheme(look = …)` 调用点上（`core/design/TideisleTheme.kt`）。分成三棵子树会让导航状态在换肤时被重建。

统一打开 `MochiGlassDefaults.Regular`（液态玻璃）与 `MochiTopBarStyle.GradientBlur`（渐进式模糊顶栏）。页面代码不按外观分支。

共享顶栏靠 `navId` 配对：两页用同一个 `navId`，顶栏控件连续变形到另一页的样子，而不是淡出再淡入。标识定义在 `core/design/TideisleBarIds.kt`。

## 音频素材

音景不打包二进制素材：10 种程序化纹理合成为 12 秒等功率无缝循环片段写入 cacheDir，再由 Media3 循环播放。

- 采样率 44100Hz，每条层一份素材，同一音景的不同层用不同纹理。
- 铺一层（`setMix`）只记状态，不合成文件；真正要出声（`apply`）才在后台线程合成。
- 进「专注」标签时后台 `prepare()` 预热素材。
- `_vendor/check-audio.ps1` 会校验采样率与循环无缝性，输出 `RESULT=PASS`。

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
| `Tideisle-0.0.1-release.apk` | R8 混淆 + 资源压缩后的签名包 |
| `Tideisle-0.0.1-debug.apk` | 带调试符号的调试包 |
| `Tideisle-0.0.1-source.zip` | 全部源码与构建脚本，不含构建产物和本机路径（`local.properties` 换成 `local.properties.example`） |

`dist/` 不进版本库，安装包走 Release 附件。

## 签名

发布包用仓库内的 `app/keystore/tideisle-release.jks` 签名，别名与口令均为 `tideisle`。

**这是演示用的密钥，口令写在 `app/build.gradle.kts` 里，正式发布前请替换为自有密钥。**
