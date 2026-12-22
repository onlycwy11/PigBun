# 构建「图标包模板 APK」(pack_template) —— 生成后被打包进主 App 的 assets
# 用法：pwsh -NoProfile -File .\build-template.ps1
$ErrorActionPreference = 'Stop'

$root   = Split-Path -Parent $MyInvocation.MyCommand.Path
$tc     = "$root\_toolchain"
$AAPT2  = "$tc\bt\android-14\aapt2.exe"
$ANDROID_JAR = "$tc\plat\android-34-ext12\android.jar"
if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME\bin\javac.exe")) {
    $JBR = $env:JAVA_HOME
} elseif (Test-Path "D:\JetBrains\PyCharm 2025.1.6.2\jbr\bin\javac.exe") {
    $JBR = "D:\JetBrains\PyCharm 2025.1.6.2\jbr"
} else {
    throw "找不到 JDK：请设置环境变量 JAVA_HOME 指向 JDK 17+ 目录"
}
$JAVAC  = "$JBR\bin\javac.exe"
$env:JAVA_HOME = $JBR
$env:PATH = "$JBR\bin;$env:PATH"

$SLOTS = 512
$tpl = "$root\pack_template"
$out = "$root\build\template"
if (Test-Path $out) { Remove-Item $out -Recurse -Force }
New-Item -ItemType Directory -Force -Path $out | Out-Null

# ---------- 1. 生成占位图标资源 ----------
Add-Type -AssemblyName System.Drawing
# nodpi：图标包的事实标准目录，任何桌面按名字取图都不会被密度缩放干扰
$iconDir = "$tpl\res\drawable-nodpi"
if (Test-Path "$tpl\res\drawable-xxxhdpi") { Remove-Item "$tpl\res\drawable-xxxhdpi" -Recurse -Force }
New-Item -ItemType Directory -Force -Path $iconDir | Out-Null

# 1x1 全透明 PNG，作为每个图标槽位的默认内容
$tiny = New-Object System.Drawing.Bitmap 1, 1
$tiny.Save("$out\_tiny.png", [System.Drawing.Imaging.ImageFormat]::Png)
$tiny.Dispose()
for ($i = 0; $i -lt $SLOTS; $i++) {
    $name = "ic_{0:D3}" -f $i
    Copy-Item "$out\_tiny.png" "$iconDir\$name.png" -Force
}

# 图标包自身图标
function New-PackIcon([string]$path, [int]$size) {
    $bmp = New-Object System.Drawing.Bitmap $size, $size
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = 'AntiAlias'
    $g.Clear([System.Drawing.Color]::Transparent)
    $r = [int]($size * 0.22)
    $path2 = New-Object System.Drawing.Drawing2D.GraphicsPath
    $d = $r * 2
    $path2.AddArc(0, 0, $d, $d, 180, 90)
    $path2.AddArc($size - $d - 1, 0, $d, $d, 270, 90)
    $path2.AddArc($size - $d - 1, $size - $d - 1, $d, $d, 0, 90)
    $path2.AddArc(0, $size - $d - 1, $d, $d, 90, 90)
    $path2.CloseFigure()
    $rect = New-Object System.Drawing.Rectangle 0, 0, $size, $size
    $brush = New-Object System.Drawing.Drawing2D.LinearGradientBrush($rect,
        [System.Drawing.Color]::FromArgb(91,108,255), [System.Drawing.Color]::FromArgb(155,124,246), 45.0)
    $g.FillPath($brush, $path2)
    # 四个白色小方块（代表图标网格）
    $w = [int]($size * 0.155); $gap = [int]($size * 0.075)
    $bx = [int](($size - 2 * $w - $gap) / 2); $by = $bx
    $wb = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::White)
    $g.FillRectangle($wb, $bx, $by, $w, $w)
    $g.FillRectangle($wb, $bx + $w + $gap, $by, $w, $w)
    $g.FillRectangle($wb, $bx, $by + $w + $gap, $w, $w)
    $g.FillRectangle($wb, $bx + $w + $gap, $by + $w + $gap, $w, $w)
    $g.Dispose()
    $bmp.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
}
New-PackIcon "$iconDir\icon.png" 192

# iconback / iconmask / iconupon：为未单独指定的 App 提供统一底板
$size = 192
$bd = New-Object System.Drawing.Bitmap $size, $size
$g = [System.Drawing.Graphics]::FromImage($bd)
$g.SmoothingMode = 'AntiAlias'
$g.Clear([System.Drawing.Color]::Transparent)
$white = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::White)
$g.FillEllipse($white, 0, 0, $size - 1, $size - 1)
$g.Dispose()
$bd.Save("$iconDir\iconback.png", [System.Drawing.Imaging.ImageFormat]::Png); $bd.Dispose()

$mk = New-Object System.Drawing.Bitmap $size, $size
$g = [System.Drawing.Graphics]::FromImage($mk)
$g.SmoothingMode = 'AntiAlias'
$g.Clear([System.Drawing.Color]::Transparent)
$black = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::Black)
$g.FillEllipse($black, 0, 0, $size - 1, $size - 1)
$g.Dispose()
$mk.Save("$iconDir\iconmask.png", [System.Drawing.Imaging.ImageFormat]::Png); $mk.Dispose()

Copy-Item "$out\_tiny.png" "$iconDir\iconupon.png" -Force

# 图标包显示名占位符：总长固定 60 字节（15 + 45），App 生成时按字节原位替换
$placeholder = "我的图标包" + ("_" * 45)
$stringsXml = @"
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">$placeholder</string>
</resources>
"@
[System.IO.File]::WriteAllText("$tpl\res\values\strings.xml", $stringsXml, (New-Object System.Text.UTF8Encoding($false)))
Write-Host "资源准备完成：$SLOTS 个槽位；占位名 $(([System.Text.Encoding]::UTF8.GetBytes($placeholder)).Length) 字节"

# ---------- 2. aapt2 编译资源 ----------
& $AAPT2 compile --dir "$tpl\res" -o "$out\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile 失败" }

# ---------- 3. aapt2 链接 ----------
New-Item -ItemType Directory -Force -Path "$out\gen" | Out-Null
& $AAPT2 link -o "$out\base.apk" -I $ANDROID_JAR --manifest "$tpl\AndroidManifest.xml" `
    -R "$out\res.zip" -A "$tpl\assets" --java "$out\gen" `
    --min-sdk-version 24 --target-sdk-version 34 --auto-add-overlay
if ($LASTEXITCODE -ne 0) { throw "aapt2 link 失败" }
Write-Host "aapt2 link 完成"

# ---------- 4. 编译模板里的 Activity ----------
& $JAVAC -source 8 -target 8 -nowarn -bootclasspath $ANDROID_JAR -d "$out\classes" `
    (Get-ChildItem "$tpl\java" -Recurse -Filter *.java | ForEach-Object { $_.FullName })
if ($LASTEXITCODE -ne 0) { throw "javac 失败" }

# ---------- 5. d8 生成 dex ----------
& "$tc\bt37\android-37.0\d8.bat" --release --min-api 24 --lib $ANDROID_JAR --output "$out" `
    (Get-ChildItem "$out\classes" -Recurse -Filter *.class | ForEach-Object { $_.FullName })
if ($LASTEXITCODE -ne 0) { throw "d8 失败" }

# ---------- 6. 把 classes.dex 塞进 apk ----------
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
Copy-Item "$out\base.apk" "$out\tmp.apk" -Force
$zip = [System.IO.Compression.ZipFile]::Open("$out\base.apk", 'Update')
$dexEntry = $zip.CreateEntry("classes.dex", [System.IO.Compression.CompressionLevel]::Optimal)
$in = [System.IO.File]::OpenRead("$out\classes.dex")
$st = $dexEntry.Open()
$in.CopyTo($st); $st.Dispose(); $in.Dispose()
$zip.Dispose()
Remove-Item "$out\tmp.apk" -Force

$final = "$root\app\assets\iconpack_template.apk"
New-Item -ItemType Directory -Force -Path "$root\app\assets" | Out-Null
Copy-Item "$out\base.apk" $final -Force
Write-Host ("模板 APK 生成成功: $final  ({0:N0} KB)" -f ((Get-Item $final).Length / 1KB))

# ---------- 7. 校验字符串占位符是否保留 ----------
& $AAPT2 dump strings $final | Select-String -Pattern "图标包" | Select-Object -First 3
