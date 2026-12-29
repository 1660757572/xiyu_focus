param(
    [string]$Jdk = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot',
    [int]$Seed = 20261228,
    [double]$MinDistance = 0.05
)

# core:audio 程序化音景素材的离线检查。
#
# 把 core:audio 里不依赖 Android 的源文件（Dsp / Textures / SyntheticAudio / Soundscape）
# 连同 _vendor\AudioCheck.kt 一起编译，再跑分析：
#   1. 每种纹理的频谱重心与 8 个频带的能量占比；
#   2. 任意两种纹理的频带分布欧氏距离是否都大于阈值；
#   3. 循环首尾是否连续（边界跳变 <= 素材自身的相邻差值）；
#   4. 同一条音景的不同层，素材是不是真的不一样。
#
# 用工程里现成的 JDK 与 Gradle 缓存里的 Kotlin 编译器，不需要联网、不碰 Gradle 构建。
# 用法：
#   powershell -ExecutionPolicy Bypass -File D:\Code\xiyu_focus\_vendor\check-audio.ps1

$ErrorActionPreference = 'Stop'

# 子进程（kotlinc / java）按 UTF-8 输出，这里把控制台编码也设成 UTF-8，
# 否则 Windows PowerShell 会用系统 ANSI 码页解码，输出全是乱码。
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch { }

$root = 'D:\Code\xiyu_focus'
$moduleDir = Join-Path $root 'core\audio\src\main\java\com\tideisle\core\audio'
$checker = Join-Path $root '_vendor\AudioCheck.kt'
$work = Join-Path $root '_vendor\build\audio-check'
$outDir = Join-Path $work 'classes'

$java = Join-Path $Jdk 'bin\java.exe'
if (-not (Test-Path $java)) { throw "找不到 java.exe：$java" }

# 从工程的版本目录里读 Kotlin 版本，保证检查用的编译器跟工程一致
$catalog = Get-Content (Join-Path $root 'gradle\libs.versions.toml') -Raw
if ($catalog -notmatch '(?m)^kotlin\s*=\s*"([^"]+)"') { throw '读不到 gradle/libs.versions.toml 里的 kotlin 版本' }
$kotlinVersion = $Matches[1]
Write-Output "Kotlin 版本：$kotlinVersion"

# 在 Gradle 缓存里按 group/artifact 找 jar，版本用通配符匹配目录名
function Find-GradleJar([string]$group, [string]$artifact, [string]$versionGlob = '*') {
    $base = Join-Path $env:USERPROFILE ".gradle\caches\modules-2\files-2.1\$group\$artifact"
    Get-ChildItem -Path $base -Recurse -Filter '*.jar' -File -ErrorAction SilentlyContinue |
        Where-Object { $_.Directory.Parent.Name -like $versionGlob } |
        Sort-Object FullName -Descending |
        Select-Object -First 1 -ExpandProperty FullName
}

$compilerJar = Find-GradleJar 'org.jetbrains.kotlin' 'kotlin-compiler-embeddable' $kotlinVersion
$stdlibJar = Find-GradleJar 'org.jetbrains.kotlin' 'kotlin-stdlib' $kotlinVersion
$scriptJar = Find-GradleJar 'org.jetbrains.kotlin' 'kotlin-script-runtime' $kotlinVersion
$coroutinesJar = Find-GradleJar 'org.jetbrains.kotlinx' 'kotlinx-coroutines-core-jvm'
$annotationsJar = Find-GradleJar 'org.jetbrains' 'annotations'

if (-not $compilerJar) { throw "Gradle 缓存里找不到 kotlin-compiler-embeddable-$kotlinVersion.jar" }
if (-not $stdlibJar) { throw "Gradle 缓存里找不到 kotlin-stdlib-$kotlinVersion.jar" }

if (-not (Test-Path $outDir)) { New-Item -ItemType Directory -Force -Path $outDir | Out-Null }

$sources = @(
    (Join-Path $moduleDir 'Dsp.kt'),
    (Join-Path $moduleDir 'Textures.kt'),
    (Join-Path $moduleDir 'SyntheticAudio.kt'),
    (Join-Path $moduleDir 'Soundscape.kt'),
    $checker
)

$compilerCp = (@($compilerJar, $stdlibJar, $scriptJar, $coroutinesJar, $annotationsJar) | Where-Object { $_ }) -join ';'
Write-Output '编译中……'
& $java -cp $compilerCp org.jetbrains.kotlin.cli.jvm.K2JVMCompiler `
    -no-stdlib -no-reflect -classpath $stdlibJar -d $outDir @sources
if ($LASTEXITCODE -ne 0) { throw "kotlinc 失败，退出码 $LASTEXITCODE" }

Write-Output '分析中……'
& $java -cp "$outDir;$stdlibJar" audiocheck.AudioCheckKt $Seed $MinDistance
exit $LASTEXITCODE
