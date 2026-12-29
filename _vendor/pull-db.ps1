# 把应用数据库原样拉到本机，再用宿主机的 sqlite3 查。
# 用法：& 'D:\Code\xiyu_focus\_vendor\pull-db.ps1'
$ErrorActionPreference = 'Stop'

$sdk = 'C:\Users\xiaof\AppData\Local\Android\Sdk'
$adb = "$sdk\platform-tools\adb.exe"
$sqlite = "$sdk\platform-tools\sqlite3.exe"
$pkg = 'com.tideisle.focus.debug'
$out = 'D:\Code\xiyu_focus\_shot\db'
New-Item -ItemType Directory -Force -Path $out | Out-Null

function Pull-File {
    param([string]$Remote, [string]$Local)
    $psi = [System.Diagnostics.ProcessStartInfo]::new()
    $psi.FileName = $adb
    $psi.UseShellExecute = $false
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    foreach ($a in @('exec-out', 'run-as', $pkg, 'cat', $Remote)) { $psi.ArgumentList.Add($a) }
    $p = [System.Diagnostics.Process]::Start($psi)
    $fs = [System.IO.File]::Create($Local)
    $p.StandardOutput.BaseStream.CopyTo($fs)
    $fs.Dispose()
    $p.WaitForExit()
}

Pull-File 'databases/tideisle.db' "$out\tideisle.db"
Pull-File 'databases/tideisle.db-wal' "$out\tideisle.db-wal"
Pull-File 'databases/tideisle.db-shm' "$out\tideisle.db-shm"

Get-ChildItem $out | Select-Object Name, Length
