# 发布 GitHub Release。
#
# 凭据不在脚本里：走 git credential helper（Windows 凭据管理器）取，
# 令牌只留在本进程变量中，不打印、不进命令行、不落盘。
#
# 用法：
#   & 'D:\Code\xiyu_focus\publish-release.ps1' -Tag 'v0.0.1' -Version '0.0.1'

[CmdletBinding()]
param(
    [string]$Tag = 'v0.0.1',
    [string]$Version = '0.0.1',
    [string]$Repo = '1660757572/xiyu_focus'
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$dist = Join-Path $root 'dist'

function Get-GitHubCredential {
    # git credential fill 从 stdin 读协议串；PowerShell 直接管道喂不进去，
    # 改成把请求写进临时文件再重定向标准输入。
    $req = Join-Path $env:TEMP 'tideisle-credreq.txt'
    $out = Join-Path $env:TEMP 'tideisle-credout.txt'
    $err = Join-Path $env:TEMP 'tideisle-crederr.txt'
    [System.IO.File]::WriteAllText($req, "protocol=https`nhost=github.com`n`n")
    $p = Start-Process -FilePath 'git' -ArgumentList 'credential', 'fill' -NoNewWindow -Wait -PassThru `
        -RedirectStandardInput $req -RedirectStandardOutput $out -RedirectStandardError $err -WorkingDirectory $root
    if ($p.ExitCode -ne 0) {
        throw "git credential fill 失败：$(Get-Content $err -Raw)"
    }
    $lines = Get-Content $out
    $token = (($lines | Where-Object { $_ -like 'password=*' }) -replace '^password=', '')
    if (-not $token) { throw '凭据管理器里没有 github.com 的令牌' }
    return $token
}

$token = Get-GitHubCredential
$auth = @{
    'User-Agent'           = 'tideisle-publish'
    'Authorization'        = "Bearer $token"
    'Accept'               = 'application/vnd.github+json'
    'X-GitHub-Api-Version' = '2022-11-28'
}

# 附件：安装包与源码包。dist/ 不进版本库，Release 是它们唯一的分发渠道。
$assets = @(
    "Tideisle-$Version-release.apk",
    "Tideisle-$Version-debug.apk",
    "Tideisle-$Version-source.zip"
)
foreach ($a in $assets) {
    $f = Join-Path $dist $a
    if (-not (Test-Path $f)) { throw "附件不存在：$f，先跑 pack.ps1" }
}

$notes = @"
汐屿 Tideisle $Version

独自沉浸式的专注应用：专注多久，海面上那块礁石就长多少。

这一版
- 「我的」页把外观、无障碍、通知与实时活动、权限、关于收进二级页
- 引导页照 iPhone 激活页重排，第一屏到第四屏图标会自己变换过去
- 专注进行页整块居中，暂停提示、纯度与离场都待在计时下面
- 实时活动通知常驻：专注在跑时显示这一轮的计时，没有专注时显示氛围控制
- 白噪音接进安卓媒体通道，锁屏、耳机与通知栏都能暂停
- 氛围最多同时响 5 条，每条各有自己的总音量，层与层分开调
- 修掉专注结束时闪退：实时活动的前台通知改成自己管

附件
- Tideisle-$Version-release.apk ：签名发布包，最低系统 Android 7.0（API 24）
- Tideisle-$Version-debug.apk ：带调试符号的调试包
- Tideisle-$Version-source.zip ：全部源码与构建脚本

界面完全基于 mochi-compose 0.8.5 构建，演示签名，正式发布前会换成自有密钥。
"@

# 同名 tag 已存在就复用那个 Release，不重复创建。
$release = $null
$existing = @(Invoke-RestMethod -Uri "https://api.github.com/repos/$Repo/releases" -Headers $auth)
$release = $existing | Where-Object { $_.tag_name -eq $Tag } | Select-Object -First 1

if (-not $release) {
    $payload = @{
        tag_name         = $Tag
        target_commitish = 'main'
        name             = "汐屿 Tideisle $Version"
        body             = $notes
        draft            = $false
        prerelease       = $false
    } | ConvertTo-Json -Depth 4

    $release = Invoke-RestMethod -Method Post `
        -Uri "https://api.github.com/repos/$Repo/releases" `
        -Headers $auth `
        -Body ([System.Text.Encoding]::UTF8.GetBytes($payload)) `
        -ContentType 'application/json; charset=utf-8'
    Write-Output "已创建 Release $($release.tag_name) id=$($release.id)"
} else {
    Write-Output "复用已有 Release $($release.tag_name) id=$($release.id)"
    # 附件要上传到 uploads.github.com，api.github.com 那个路径会返回 404。
    $release = Invoke-RestMethod -Uri "https://api.github.com/repos/$Repo/releases/$($release.id)" -Headers $auth
}

# upload_url 形如 https://uploads.github.com/repos/{owner}/{repo}/releases/{id}/assets{?name,label}
$uploadBase = $release.upload_url -replace '\{.*\}$', ''

$existingNames = @($release.assets | ForEach-Object { $_.name })

foreach ($a in $assets) {
    if ($existingNames -contains $a) {
        Write-Output "已存在，跳过 $a"
        continue
    }
    $f = Join-Path $dist $a
    $uri = "$uploadBase`?name=$([uri]::EscapeDataString($a))"
    $resp = Invoke-RestMethod -Method Post -Uri $uri -Headers $auth -InFile $f -ContentType 'application/octet-stream'
    Write-Output ("已上传 {0}  {1} 字节  {2}" -f $resp.name, $resp.size, $resp.browser_download_url)
}

Write-Output "Release 页面：$($release.html_url)"
