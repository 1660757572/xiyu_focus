# 从源图里裁出黄色方块（去掉外圈蓝色背景），并生成各密度的启动图标。
# 用法：& 'D:\Code\xiyu_focus\_vendor\make-icon.ps1'
#
# 产物：
#   ic_launcher.png           方形图标：黄色圆角方块，四角透明
#   ic_launcher_round.png     圆形图标：黄色圆，圆形之外透明
#   ic_launcher_foreground.png 自适应图标前景：动物剪影，落在安全区内
#   ic_launcher_monochrome.png 自适应图标单色层：动物剪影的纯白版本
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$src = 'D:\MinimaxData\.minimax\v2\assets\2026\12\28\21-05-53-681-asset_20261228-210553-681_ee3fe0d94768_3fecb1e7-gpt-image-2-1798462445820.png'
$res = 'D:\Code\xiyu_focus\app\src\main\res'
$work = 'D:\Code\xiyu_focus\_vendor\icon'
New-Item -ItemType Directory -Force -Path $work | Out-Null

# ---- 1. 找黄色方块的边界 ----
$bitmap = [System.Drawing.Bitmap]::FromFile($src)
$minX = $bitmap.Width; $maxX = -1; $minY = $bitmap.Height; $maxY = -1
for ($y = 0; $y -lt $bitmap.Height; $y += 2) {
    for ($x = 0; $x -lt $bitmap.Width; $x += 2) {
        $p = $bitmap.GetPixel($x, $y)
        if ($p.R -gt 210 -and $p.G -gt 150 -and $p.B -lt 130 -and ($p.R - $p.B) -gt 90) {
            if ($x -lt $minX) { $minX = $x }
            if ($x -gt $maxX) { $maxX = $x }
            if ($y -lt $minY) { $minY = $y }
            if ($y -gt $maxY) { $maxY = $y }
        }
    }
}
$bitmap.Dispose()
"黄色区域: x $minX..$maxX  y $minY..$maxY"

# ---- 2. 裁出正方形（取较长边，居中）----
# 黄块边界上可能残留一圈蓝色背景，向内收 18 像素再裁。
$inset = 18
$minX += $inset; $maxX -= $inset; $minY += $inset; $maxY -= $inset
$side = [Math]::Max($maxX - $minX, $maxY - $minY) + 1
$cx = [int](($minX + $maxX) / 2); $cy = [int](($minY + $maxY) / 2)
$sx = [Math]::Max(0, $cx - [int]($side / 2)); $sy = [Math]::Max(0, $cy - [int]($side / 2))

$source = [System.Drawing.Bitmap]::FromFile($src)
$square = New-Object System.Drawing.Bitmap($side, $side)
$g = [System.Drawing.Graphics]::FromImage($square)
$g.InterpolationMode = 'HighQualityBicubic'
$g.DrawImage($source, (New-Object System.Drawing.Rectangle(0, 0, $side, $side)),
    (New-Object System.Drawing.Rectangle($sx, $sy, $side, $side)), [System.Drawing.GraphicsUnit]::Pixel)
$g.Dispose(); $source.Dispose()
$cropped = Join-Path $work 'cropped.png'
$square.Save($cropped, [System.Drawing.Imaging.ImageFormat]::Png)
"已裁剪: $cropped ($side x $side)"

# ---- 3. 把动物从黄底里抠出来 ----
# 黄色背景是接近 #FBCD4E 的纯色，动物本身的颜色与它差得开：
# 判据用红蓝通道的差，奶白的脸（R-B 约 35）与褐色（R-B 约 80）都不会被误判成黄色。
$cut = New-Object System.Drawing.Bitmap($side, $side)
for ($y = 0; $y -lt $side; $y++) {
    for ($x = 0; $x -lt $side; $x++) {
        $p = $square.GetPixel($x, $y)
        $isYellow = ([Math]::Abs($p.R - 251) -le 30) -and ([Math]::Abs($p.G - 205) -le 30) -and
                     ([Math]::Abs($p.B - 78) -le 36) -and (($p.R - $p.B) -ge 120)
        if ($isYellow) {
            $cut.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(0, 0, 0, 0))
        } else {
            $cut.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(255, $p.R, $p.G, $p.B))
        }
    }
}
$cutPath = Join-Path $work 'cutout.png'
$cut.Save($cutPath, [System.Drawing.Imaging.ImageFormat]::Png)
"已抠出动物: $cutPath"

function Save-Bitmap([System.Drawing.Bitmap]$bmp, [string]$path) {
    $dir = Split-Path $path -Parent
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
    $bmp.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
}

# 把剪影重新涂成一种颜色：单色层要用纯白，动物剪影层保持原色。
function New-Solid([System.Drawing.Bitmap]$src, [System.Drawing.Color]$color) {
    $bmp = [System.Drawing.Bitmap]::new($src.Width, $src.Height)
    for ($y = 0; $y -lt $src.Height; $y++) {
        for ($x = 0; $x -lt $src.Width; $x++) {
            $p = $src.GetPixel($x, $y)
            if ($p.A -eq 0) {
                $bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(0, 0, 0, 0))
            } else {
                $bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(255, $color.R, $color.G, $color.B))
            }
        }
    }
    , $bmp
}

$cutWhite = New-Solid $cut ([System.Drawing.Color]::White)
$whitePath = Join-Path $work 'cutout-white.png'
$cutWhite.Save($whitePath, [System.Drawing.Imaging.ImageFormat]::Png)
# 注意：剪影图到所有密度都用完才释放，提前释放会让后面的绘制失败。

# ---- 4. 各密度图标 ----
$densities = @{
    'mdpi' = 48; 'hdpi' = 72; 'xhdpi' = 96; 'xxhdpi' = 144; 'xxxhdpi' = 192
}
$bg = [System.Drawing.Color]::FromArgb(255, 251, 205, 78)

foreach ($d in $densities.GetEnumerator()) {
    $px = $d.Value
    $dir = Join-Path $res ("mipmap-" + $d.Key)

    # 方形图标：黄色圆角方块，四角留空。
    $icon = New-Object System.Drawing.Bitmap($px, $px)
    $g2 = [System.Drawing.Graphics]::FromImage($icon)
    $g2.InterpolationMode = 'HighQualityBicubic'
    $g2.Clear([System.Drawing.Color]::Transparent)
    $r = [int]($px * 0.22)
    $path = New-Object System.Drawing.Drawing2D.GraphicsPath
    $path.AddArc(0, 0, $r, $r, 180, 90)
    $path.AddArc($px - $r, 0, $r, $r, 270, 90)
    $path.AddArc($px - $r, $px - $r, $r, $r, 0, 90)
    $path.AddArc(0, $px - $r, $r, $r, 90, 90)
    $path.CloseFigure()
    $g2.SetClip($path)
    $g2.FillRectangle((New-Object System.Drawing.SolidBrush($bg)), 0, 0, $px, $px)
    $g2.DrawImage($cut, 0, 0, $px, $px)
    $g2.ResetClip()
    $g2.Dispose()
    Save-Bitmap $icon (Join-Path $dir 'ic_launcher.png')
    $icon.Dispose()

    # 圆形图标：黄色圆，圆外留空。
    $round = New-Object System.Drawing.Bitmap($px, $px)
    $g3 = [System.Drawing.Graphics]::FromImage($round)
    $g3.InterpolationMode = 'HighQualityBicubic'
    $g3.Clear([System.Drawing.Color]::Transparent)
    $diam = [int]($px * 0.94)
    $off = [int](($px - $diam) / 2)
    $circle = New-Object System.Drawing.Drawing2D.GraphicsPath
    $circle.AddEllipse($off, $off, $diam, $diam)
    $g3.SetClip($circle)
    $g3.FillRectangle((New-Object System.Drawing.SolidBrush($bg)), 0, 0, $px, $px)
    $g3.DrawImage($cut, 0, 0, $px, $px)
    $g3.ResetClip()
    $g3.Dispose()
    Save-Bitmap $round (Join-Path $dir 'ic_launcher_round.png')
    $round.Dispose()

    # 自适应图标前景：整块黄色方块（系统启动画面只取前景层，
    # 前景里没有黄底的话启动画面就只剩一只动物）。
    $fg = New-Object System.Drawing.Bitmap($px, $px)
    $g4 = [System.Drawing.Graphics]::FromImage($fg)
    $g4.InterpolationMode = 'HighQualityBicubic'
    $g4.Clear([System.Drawing.Color]::Transparent)
    $inner = [int]($px * 72.0 / 108.0)
    $offFg = [int](($px - $inner) / 2)
    $g4.DrawImage($square, $offFg, $offFg, $inner, $inner)
    $g4.Dispose()
    Save-Bitmap $fg (Join-Path $dir 'ic_launcher_foreground.png')
    $fg.Dispose()

    # 自适应图标单色层：动物剪影的纯白版本，落在安全区（108 画布的中间 66）内。
    $mono = New-Object System.Drawing.Bitmap($px, $px)
    $g5 = [System.Drawing.Graphics]::FromImage($mono)
    $g5.InterpolationMode = 'HighQualityBicubic'
    $g5.Clear([System.Drawing.Color]::Transparent)
    $safe = [int]($px * 66.0 / 108.0)
    $offSafe = [int](($px - $safe) / 2)
    $g5.DrawImage($cutWhite, $offSafe, $offSafe, $safe, $safe)
    $g5.Dispose()
    Save-Bitmap $mono (Join-Path $dir 'ic_launcher_monochrome.png')
    $mono.Dispose()
}
$cut.Dispose(); $cutWhite.Dispose(); $square.Dispose()
"图标已生成到 $res"
