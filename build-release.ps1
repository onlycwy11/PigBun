# 出包助手：改版本号 → （可选）重建模板 → 构建 APK → 校验 → 拷到交付目录
#
# 用法示例（在 D:\Python\IconPackStudio 目录下开 PowerShell，直接跑这个脚本即可）：
#   .\build-release.ps1 -Version 1.0.11
#   .\build-release.ps1 -Version 1.0.11 -WithTemplate   # 改过说明页/模板时
#   .\build-release.ps1 -Version 1.1.0 -VersionCode 200  # 手动指定 versionCode
#   .\build-release.ps1 -Version 1.0.11 -SkipBuild      # 只看计划，不动文件
# 兼容 Windows 自带 PowerShell 5.1 与 PowerShell 7（脚本为 UTF-8 带 BOM）
param(
    [Parameter(Mandatory = $true)][string]$Version,
    [int]$VersionCode = 0,
    [switch]$WithTemplate,
    [switch]$SkipBuild,
    [switch]$NoCopy
)

$ErrorActionPreference = 'Stop'
Set-Location (Split-Path -Parent $MyInvocation.MyCommand.Path)
$root = Get-Location
$manifest = Join-Path $root 'app\AndroidManifest.xml'
$deliverDir = 'D:\Doubao\deliverables'

if ($Version -notmatch '^\d+\.\d+\.\d+$') {
    throw "版本号要写成 主.次.修订，例如 1.0.11（当前输入：$Version）"
}

# ---- 读当前 versionCode ----
$xml = [System.IO.File]::ReadAllText($manifest, [System.Text.Encoding]::UTF8)
$curVc = [int]([regex]::Match($xml, 'android:versionCode="(\d+)"')).Groups[1].Value
$curVn = ([regex]::Match($xml, 'android:versionName="([^"]+)"')).Groups[1].Value

# 不给就自动 +1：Android 只要求单调递增，这样永远不会出现「装不上 / 降级」
$newVc = if ($VersionCode -gt 0) { $VersionCode } else { $curVc + 1 }
if ($newVc -lt $curVc) {
    throw "versionCode 不能小于当前值 $curVc（你给的是 $newVc）。要同版本重出就传 $curVc，要发新版就不传，脚本自动 +1。"
}
if ($newVc -eq $curVc) {
    Write-Host "[注意] 与已出包版本号相同（vc=$curVc），属同版本重出：同签名可以直接覆盖安装，不影响升级。"
}

Write-Host "当前版本：$curVn / vc=$curVc"
Write-Host "本次版本：$Version / vc=$newVc"

if ($SkipBuild) {
    Write-Host "[DryRun] 只打印计划，未修改任何文件。"
    $plan = '改 Manifest → '
    if ($WithTemplate) { $plan += '重建模板 → ' }
    $plan += "build-app.ps1 → 校验 → 拷到 $deliverDir"
    Write-Host "[DryRun] 会执行：$plan"
    return
}

# ---- 1. 写版本号 ----
$xml = $xml.Replace("android:versionCode=`"$curVc`"", "android:versionCode=`"$newVc`"")
$xml = $xml.Replace("android:versionName=`"$curVn`"", "android:versionName=`"$Version`"")
[System.IO.File]::WriteAllText($manifest, $xml, (New-Object System.Text.UTF8Encoding($false)))
Write-Host "已写入 AndroidManifest.xml"

# ---- 2. 改过说明页 / 图标包模板就先重建模板 ----
if ($WithTemplate) {
    Write-Host "`n=== 重建模板 APK ==="
    & (Join-Path $root 'build-template.ps1')
    if ($LASTEXITCODE -ne 0) { throw "模板构建失败" }
}

# ---- 3. 构建主 App ----
Write-Host "`n=== 构建主 App ==="
& (Join-Path $root 'build-app.ps1')
if ($LASTEXITCODE -ne 0) { throw "构建失败" }

$apk = Join-Path $root "dist\PigBun-$Version.apk"
if (-not (Test-Path $apk)) { throw "没找到产物 $apk" }

# ---- 4. 校验版本号与签名 ----
$env:JAVA_HOME = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { 'D:\JetBrains\PyCharm 2025.1.6.2\jbr' }
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
$badging = & (Join-Path $root '_toolchain\bt\android-14\aapt2.exe') dump badging $apk 2>&1 | Select-String 'package:' | ForEach-Object { $_.Line }
Write-Host "`n$badging"
$certs = & (Join-Path $root '_toolchain\bt\android-14\apksigner.bat') verify --print-certs $apk 2>&1 | Select-String 'DN:|SHA-256' | ForEach-Object { $_.Line.Trim() }
$certs | ForEach-Object { Write-Host $_ }

# ---- 5. 拷到交付目录 ----
$sha = (Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash.ToLower()
$size = (Get-Item -LiteralPath $apk).Length
if (-not $NoCopy) {
    if (-not (Test-Path $deliverDir)) { New-Item -ItemType Directory -Force -Path $deliverDir | Out-Null }
    Copy-Item -LiteralPath $apk -Destination (Join-Path $deliverDir "PigBun-$Version.apk") -Force
    Write-Host "`n已拷到 $(Join-Path $deliverDir ("PigBun-$Version.apk"))"
}

Write-Host ""
Write-Host "===== 发布用信息 ====="
Write-Host "版本      : $Version (vc=$newVc)"
Write-Host "APK       : $apk"
Write-Host "大小      : $size 字节"
Write-Host "SHA-256   : $sha"
