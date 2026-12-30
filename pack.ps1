# 打包交付物：把源码与两种签名包放进 dist/。
# 用法：& 'D:\Code\xiyu_focus\pack.ps1'
$ErrorActionPreference = 'Stop'

# 版本号跟着 app/build.gradle.kts 走，产物文件名也用它。
$Version = '0.0.2'

$root = 'D:\Code\xiyu_focus'
$dist = Join-Path $root 'dist'
New-Item -ItemType Directory -Force -Path $dist | Out-Null

# 1. 复制两种包并改成可读的文件名
$release = Join-Path $root 'app\build\outputs\apk\release\app-release.apk'
$debug = Join-Path $root 'app\build\outputs\apk\debug\app-debug.apk'

Copy-Item $release (Join-Path $dist "Tideisle-$Version-release.apk") -Force
Copy-Item $debug (Join-Path $dist "Tideisle-$Version-debug.apk") -Force

# 2. 打源码包：只收源码与构建脚本，不收构建产物、依赖解包和截图
$stage = Join-Path $dist '_src'
if (Test-Path $stage) { Remove-Item $stage -Recurse -Force }
New-Item -ItemType Directory -Force -Path $stage | Out-Null

$items = @(
    'app', 'core', 'feature',
    'build.gradle.kts', 'settings.gradle.kts', 'gradle.properties', 'local.properties',
    'gradle', 'gradlew', 'gradlew.bat', 'README.md', 'BUILD.md', 'LICENSE', 'pack.ps1', 'publish-release.ps1'
)
foreach ($item in $items) {
    $src = Join-Path $root $item
    if (Test-Path $src) { Copy-Item $src $stage -Recurse -Force }
}

# 去掉构建产物与本地配置
Get-ChildItem $stage -Recurse -Directory -Filter 'build' | Remove-Item -Recurse -Force
Get-ChildItem $stage -Recurse -Directory -Filter '.gradle' | Remove-Item -Recurse -Force
$local = Join-Path $stage 'local.properties'
if (Test-Path $local) {
    # 本机路径不能随包分发，换成一份示例让接手的人改一行就能构建。
    "sdk.dir=C\:\\Users\\<你的用户名>\\AppData\\Local\\Android\\Sdk" |
        Set-Content -Path (Join-Path $stage 'local.properties.example') -Encoding utf8
    Remove-Item $local -Force
}

$zip = Join-Path $dist "Tideisle-$Version-source.zip"
if (Test-Path $zip) { Remove-Item $zip -Force }
Add-Type -AssemblyName System.IO.Compression.FileSystem
[System.IO.Compression.ZipFile]::CreateFromDirectory(
    $stage,
    $zip,
    [System.IO.Compression.CompressionLevel]::Optimal,
    $false
)
Remove-Item $stage -Recurse -Force

Get-ChildItem $dist | Select-Object Name, Length
