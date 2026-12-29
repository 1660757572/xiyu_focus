$ErrorActionPreference = 'Stop'

# 从解压的 mochi 源码建立「包名 -> 顶层公开符号」映射，
# 再扫描本工程所有 import ui.feice.mochi.*，找出包路径或符号名写错的。
$srcRoot = 'D:\Code\xiyu_focus\_vendor\src'
$map = @{}

foreach ($f in (Get-ChildItem -Path $srcRoot -Recurse -Filter *.kt -File)) {
    $text = Get-Content $f.FullName -Raw
    $pkg = $null
    if ($text -match '(?m)^\s*package\s+([A-Za-z0-9_.]+)') { $pkg = $Matches[1] }
    if (-not $pkg) { continue }
    if (-not $map.ContainsKey($pkg)) { $map[$pkg] = New-Object System.Collections.Generic.HashSet[string] }

    # 顶层声明：行首无缩进的 public/internal/private fun|val|var|class|object|interface|enum class|annotation class|typealias
    foreach ($line in ($text -split "`r?`n")) {
        if ($line -match '^(?:@\w+(?:\([^)]*\))?\s*)*(?:public |internal |private |expect |actual |sealed |data |value |enum |annotation |inline |value |open |abstract |external )*(?:fun|val|var|class|object|interface|typealias)\s+(?:<[^>]*>\s*)?(?:[\w.<>,\s?]*\.)?([A-Za-z_][A-Za-z0-9_]*)') {
            [void]$map[$pkg].Add($Matches[1])
        }
    }
}

$projRoots = @('D:\Code\xiyu_focus\app', 'D:\Code\xiyu_focus\core', 'D:\Code\xiyu_focus\feature')
$problems = @()
foreach ($root in $projRoots) {
    foreach ($f in (Get-ChildItem -Path $root -Recurse -Filter *.kt -File)) {
        foreach ($imp in (Select-String -Path $f.FullName -Pattern '^import\s+(ui\.feice\.mochi\.[A-Za-z0-9_.]+)' | ForEach-Object { $_.Matches[0].Groups[1].Value })) {
            $parts = $imp.Split('.')
            $sym = $parts[-1]
            $pkg = ($parts[0..($parts.Length - 2)]) -join '.'
            $rel = $f.FullName.Replace('D:\Code\xiyu_focus\', '')
            if (-not $map.ContainsKey($pkg)) {
                $problems += [pscustomobject]@{ Kind = 'PKG'; Import = $imp; File = $rel }
            } elseif (-not $map[$pkg].Contains($sym)) {
                $problems += [pscustomobject]@{ Kind = 'SYM'; Import = $imp; File = $rel }
            }
        }
    }
}

if ($problems.Count -eq 0) {
    Write-Output 'ALL_MOCHI_IMPORTS_OK'
} else {
    $problems | Sort-Object Import, File | ForEach-Object {
        '{0}  {1}  <-  {2}' -f $_.Kind, $_.Import, $_.File
    }
    Write-Output ("PROBLEM_COUNT=" + $problems.Count)
}
