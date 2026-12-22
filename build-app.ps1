# 构建主 App：aapt2 → javac → d8 → 打包 → zipalign → apksigner
# 用法：pwsh -NoProfile -File .\build-app.ps1
# 依赖：JDK 17+（JAVA_HOME）、_toolchain 下的 build-tools / android.jar（见 README）
$ErrorActionPreference = 'Stop'

# ---------- 0. 路径与工具链 ----------
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$tc = "$root\_toolchain"
$BT = "$tc\bt\android-14"
$AAPT2 = "$BT\aapt2.exe"
$ANDROID_JAR = "$tc\plat\android-34-ext12\android.jar"
$APKSIG = "$tc\libs\apksig.jar"

# JDK：优先 JAVA_HOME，其次老机器上的 PyCharm 自带 JBR
if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME\bin\javac.exe")) {
    $JBR = $env:JAVA_HOME
} elseif (Test-Path "D:\JetBrains\PyCharm 2025.1.6.2\jbr\bin\javac.exe") {
    $JBR = "D:\JetBrains\PyCharm 2025.1.6.2\jbr"
} else {
    throw "找不到 JDK：请设置环境变量 JAVA_HOME 指向 JDK 17+ 目录"
}
$JAVAC = "$JBR\bin\javac.exe"
$KEYTOOL = "$JBR\bin\keytool.exe"
$env:JAVA_HOME = $JBR
$env:PATH = "$JBR\bin;$env:PATH"

foreach ($need in @($AAPT2, $ANDROID_JAR, $APKSIG, "$BT\zipalign.exe", "$BT\apksigner.bat", "$tc\bt37\android-37.0\d8.bat")) {
    if (-not (Test-Path $need)) { throw "缺少工具链文件：$need（见 README「从源码构建」）" }
}

$app = "$root\app"
$out = "$root\build\app"
$dist = "$root\dist"
if (Test-Path $out) { Remove-Item $out -Recurse -Force }
New-Item -ItemType Directory -Force -Path $out, "$out\gen", "$out\classes", "$out\dex", $dist | Out-Null

# ---------- 1. 签名密钥（只生成一次，绝不入库） ----------
$ks = "$root\signing.p12"
$passFile = "$root\signing-pass.txt"

# 口令来源：环境变量 PIGBUN_KEYPASS > 本地 signing-pass.txt > 首次生成时随机创建
$ksPass = $env:PIGBUN_KEYPASS
if (-not $ksPass -and (Test-Path $passFile)) {
    $ksPass = (Get-Content $passFile -Raw).Trim()
}
if (-not $ksPass) {
    if (Test-Path $ks) {
        throw "已有 signing.p12 但找不到口令：请设置 `$env:PIGBUN_KEYPASS，或把口令写进 signing-pass.txt"
    }
    $bytes = New-Object byte[] 24
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    $ksPass = ([Convert]::ToBase64String($bytes) -replace '[^A-Za-z0-9]', '').Substring(0, 20)
    Set-Content -Path $passFile -Value $ksPass -Encoding ASCII -NoNewline
    Write-Host "已生成本地签名口令 signing-pass.txt（不要提交到仓库）"
}

if (-not (Test-Path $ks)) {
    & $KEYTOOL -genkeypair -keystore $ks -storetype PKCS12 -storepass $ksPass -keypass $ksPass `
        -alias iconpack -keyalg RSA -keysize 2048 -validity 12000 `
        -dname "CN=PigBun, O=Personal, C=CN" 2>&1 | Out-String
    if ($LASTEXITCODE -ne 0) { throw "keytool 生成密钥失败" }
    Write-Host "已生成签名密钥 signing.p12（自签，仅供本地/开源分发自用）"
}

# 导出 PKCS#8 私钥 + X.509 证书给 App 运行时使用（安卓的 BC provider 不支持 PKCS12 取私钥）
if (-not (Test-Path "$tc\out\ExportKey.class")) {
    & $JAVAC -d "$tc\out" "$tc\ExportKey.java"
    if ($LASTEXITCODE -ne 0) { throw "ExportKey 编译失败" }
}
& "$JBR\bin\java.exe" -cp "$tc\out" ExportKey $ks "$app\assets\signing_key.der" "$app\assets\signing_cert.der" $ksPass | Out-Null
if ($LASTEXITCODE -ne 0) { throw "密钥导出失败" }
if (Test-Path "$app\assets\signing.p12") { Remove-Item "$app\assets\signing.p12" -Force }

# ---------- 2. 应用图标 ----------
$mip = "$app\res\mipmap-xxxhdpi"
if (-not (Test-Path "$mip\ic_launcher.png")) {
    New-Item -ItemType Directory -Force -Path $mip | Out-Null
    Copy-Item "$root\pack_template\res\drawable-nodpi\icon.png" "$mip\ic_launcher.png" -Force
}

# ---------- 3. 编资源 ----------
& $AAPT2 compile --dir "$app\res" -o "$out\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile 失败" }

& $AAPT2 link -o "$out\base.apk" -I $ANDROID_JAR --manifest "$app\AndroidManifest.xml" `
    -R "$out\res.zip" -A "$app\assets" --java "$out\gen" `
    --min-sdk-version 26 --target-sdk-version 34 --auto-add-overlay --debug-mode
if ($LASTEXITCODE -ne 0) { throw "aapt2 link 失败" }
Write-Host "资源编译完成"

# ---------- 4. 编译 Java ----------
$sources = @()
$sources += (Get-ChildItem "$app\java" -Recurse -Filter *.java | ForEach-Object { $_.FullName })
$sources += (Get-ChildItem "$out\gen" -Recurse -Filter *.java | ForEach-Object { $_.FullName })
& $JAVAC -encoding UTF-8 -source 8 -target 8 -nowarn -bootclasspath $ANDROID_JAR -cp $APKSIG `
    -d "$out\classes" $sources
if ($LASTEXITCODE -ne 0) { throw "javac 失败" }
Write-Host "Java 编译完成"

# ---------- 5. d8 ----------
# 类多起来以后逐条传路径会超过 Windows 命令行 8191 字符上限，先打成一个 jar 再喂给 d8
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$jarPath = "$out\classes.jar"
if (Test-Path $jarPath) { Remove-Item $jarPath -Force }
$classesRoot = (Resolve-Path "$out\classes").Path
$jar = [System.IO.Compression.ZipFile]::Open($jarPath, 'Create')
foreach ($f in Get-ChildItem "$out\classes" -Recurse -Filter *.class) {
    $rel = $f.FullName.Substring($classesRoot.Length + 1).Replace('\', '/')
    $entry = $jar.CreateEntry($rel, [System.IO.Compression.CompressionLevel]::Optimal)
    $es = $entry.Open()
    $bytes = [System.IO.File]::ReadAllBytes($f.FullName)
    $es.Write($bytes, 0, $bytes.Length)
    $es.Dispose()
}
$jar.Dispose()
& "$tc\bt37\android-37.0\d8.bat" --release --min-api 26 --lib $ANDROID_JAR --output "$out\dex" "$out\classes.jar" $APKSIG
if ($LASTEXITCODE -ne 0) { throw "d8 失败" }
Write-Host "dex 生成完成"

# ---------- 6. 合并 dex ----------
$zip = [System.IO.Compression.ZipFile]::Open("$out\base.apk", 'Update')
$entry = $zip.CreateEntry("classes.dex", [System.IO.Compression.CompressionLevel]::Optimal)
$src = [System.IO.File]::OpenRead("$out\dex\classes.dex")
$dst = $entry.Open()
$src.CopyTo($dst); $dst.Dispose(); $src.Dispose()
$zip.Dispose()

# ---------- 7. 对齐 + 签名 ----------
& "$BT\zipalign.exe" -p -f 4 "$out\base.apk" "$out\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign 失败" }

$ver = ([regex]::Match((Get-Content "$app\AndroidManifest.xml" -Raw), 'versionName="([^"]+)"')).Groups[1].Value
$final = "$dist\PigBun-$ver.apk"
& "$BT\apksigner.bat" sign --ks $ks --ks-pass "pass:$ksPass" --key-pass "pass:$ksPass" `
    --min-sdk-version 26 --out $final "$out\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "apksigner 失败" }

& "$BT\apksigner.bat" verify --print-certs $final
Write-Host ("`n构建成功: $final  ({0:N1} MB)" -f ((Get-Item $final).Length / 1MB))
