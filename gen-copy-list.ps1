# 生成 PigBun 文案清单（Markdown）
$ErrorActionPreference = 'Stop'
$root = 'D:\Python\IconPackStudio'
$out = 'D:\Doubao\deliverables\PigBun-文案清单.md'

$sb = New-Object System.Text.StringBuilder

function Add-Line($s) { [void]$sb.AppendLine($s) }

Add-Line '# PigBun 文案清单（v6.1）'
Add-Line ''
Add-Line '这份清单把所有会被用户看到的文字都列了出来，方便你自己重写。每一条都可以直接在对应文件里改（也可以改完发我，我批量替换）。'
Add-Line ''
Add-Line '## 一、改动位置一共三处'
Add-Line ''
Add-Line '| # | 位置 | 文件 | 里面有什么 |'
Add-Line '|---|---|---|---|'
Add-Line '| 1 | 主 App 的界面文案（推荐先改这里） | `app\res\values\strings.xml` | 179 条，标题、按钮、提示、说明段落都在这 |'
Add-Line '| 2 | 主 App 里写死在代码中的提示 | `app\java\com\iconpack\studio\*.java` | toast、对话框标题、个别标签页文字 |'
Add-Line '| 3 | 图标包说明页（生成出来的那个图标包 App 里的说明页） | `pack_template\java\com\iconpack\studio\generated\PackInfoActivity.java` | 标题区、图标墙小标题、底部「怎么用」、slogan |'
Add-Line ''
Add-Line '> 第 3 处改完要先跑 `pwsh -File .\build-template.ps1`，再跑 `pwsh -File .\build-app.ps1`，否则新文案进不了生成的图标包。'
Add-Line ''
Add-Line '## 二、按界面找文案（定位办法）'
Add-Line ''
Add-Line '在 VS Code / PyCharm 里对整个工程按关键字搜索，比记文件名快。'
Add-Line ''
Add-Line '| 界面 | 搜索关键字 | 主要文件 |'
Add-Line '|---|---|---|'
Add-Line '| 首页（图片页）顶部 | `app_title`、`app_subtitle` | strings.xml |'
Add-Line '| 底部四个导航 | `nav_` 开头的键 | strings.xml |'
Add-Line '| 手机图标 / 电脑图标切换 | `mode_phone`、`mode_desktop`、`tab_phone`、`tab_desk` | strings.xml |'
Add-Line '| 我的页 | `me_` 开头的键 | strings.xml + MainActivity |'
Add-Line '| 生成页（包名/作者/形状/圆角） | `pack_`、`shape_`、`radius_` 开头的键 | strings.xml |'
Add-Line '| 电脑图标 CICO / 指针 | `desk_` 开头的键 | strings.xml + DeskWorkspace |'
Add-Line '| 使用说明 / 关于更新 / 关于 PigBun | `me_usage_`、`me_update_`、`me_about_` | strings.xml |'
Add-Line '| 各种 toast 提示 | 关掉 XML，改搜 `toast(` | MainActivity / DeskWorkspace |'
Add-Line '| 图标包说明页 | 搜「包里的图标」「怎么用」「把图标包成小猪」 | PackInfoActivity.java |'
Add-Line ''

Add-Line '## 三、strings.xml 全量清单'
Add-Line ''
Add-Line '格式：`键名` = 当前文案（`⏎` 表示换行）。右边一列是「是否 %1$s 这类占位符」，重写时占位符数量和顺序要保留，否则会崩。'
Add-Line ''
Add-Line '| 键名 | 当前文案 | 占位符 |'
Add-Line '|---|---|---|'

$xmlPath = Join-Path $root 'app\res\values\strings.xml'
[xml]$doc = [System.IO.File]::ReadAllText($xmlPath, [System.Text.Encoding]::UTF8)
foreach ($s in $doc.resources.string) {
    $name = $s.name
    $text = $s.'#text'
    if ($null -eq $text) { $text = '' }
    $ph = ([regex]::Matches($text, '%\d+\$[sd]') | ForEach-Object { $_.Value } | Select-Object -Unique) -join ' '
    $safe = $text.Replace("`r", '').Replace("`n", '⏎').Replace('|', '\|')
    if ($safe.Length -gt 240) { $safe = $safe.Substring(0, 240) + '…（长文，见原文件）' }
    Add-Line ("| ``{0}`` | {1} | {2} |" -f $name, $safe, $ph)
}

Add-Line ''
Add-Line '## 四、Java 里写死的文案'
Add-Line ''
Add-Line '这些不在 strings.xml 里，改的时候按「文件 + 行号」定位。行号是 v6.1 的，改过几行之后会漂，按文案内容搜更稳。'
Add-Line ''
Add-Line '| 文件 | 行 | 代码里的原文 |'
Add-Line '|---|---|---|'

$srcDir = Join-Path $root 'app\java\com\iconpack\studio'
Get-ChildItem $srcDir -Filter *.java | Sort-Object Name | ForEach-Object {
    $fname = $_.Name
    $i = 0
    foreach ($line in [System.IO.File]::ReadAllLines($_.FullName, [System.Text.Encoding]::UTF8)) {
        $i++
        if ($line -match '[\u4e00-\u9fff]' -and $line -match '"') {
            $m = [regex]::Match($line, '"([^"]*[\u4e00-\u9fff][^"]*)"')
            $shown = if ($m.Success) { $m.Groups[1].Value } else { $line.Trim() }
            $shown = $shown.Replace('|', '\|')
            if ($shown.Length -gt 90) { $shown = $shown.Substring(0, 90) + '…' }
            Add-Line ("| {0} | {1} | {2} |" -f $fname, $i, $shown)
        }
    }
}

Add-Line ''
Add-Line '## 五、说明页（图标包里的那一页）的文案位置'
Add-Line ''
Add-Line '文件：`pack_template\java\com\iconpack\studio\generated\PackInfoActivity.java`'
Add-Line ''
Add-Line '| 位置 | 现状 | 搜索关键字 |'
Add-Line '|---|---|---|'
Add-Line '| 图标数胶囊 | `0 个图标` → 动画数到 N | `个图标` |'
Add-Line '| 作者缺省 | `匿名作者` | `匿名作者` |'
Add-Line '| 中文 slogan | `把图标包成小猪` | `把图标包成小猪` |'
Add-Line '| 图标墙小标题 | `包里的图标` | `包里的图标` |'
Add-Line '| 小标题右侧标签 | `按生成顺序` | `按生成顺序` |'
Add-Line '| 小标题下方说明 | `下面每一个都是打包进去的图标…` | `打包进去` |'
Add-Line '| 空态主文案 | `这个包里还没有图标` | `这个包里还没有` |'
Add-Line '| 空态副文案 | `回「PigBun」给 App 配几张图…` | `回「` |'
Add-Line '| 底部卡片标题 | `怎么用` | `怎么用` |'
Add-Line '| 底部 ColorOS 用法 | 长句，含包名占位 | `OPPO / realme` |'
Add-Line '| 底部 Nova 用法 | 长句，含包名占位 | `Nova / Lawnchair` |'
Add-Line ''
Add-Line '## 六、图标资源在哪改'
Add-Line ''
Add-Line '| 用途 | 路径 | 尺寸 | 说明 |'
Add-Line '|---|---|---|---|'
Add-Line '| 桌面图标（Android 8+ 自适应） | `app\res\mipmap-anydpi-v26\ic_launcher.xml` | — | 只写了「底色 + 前景」两个引用，一般不用动 |'
Add-Line '| 自适应图标底色 | `app\res\drawable\ic_launcher_bg.xml` | — | 现在是纯色 `#DCEBF9`（浅蓝） |'
Add-Line '| 自适应图标蒸笼 | `app\res\drawable\ic_launcher_fg.png` | 432×432 透明 | 圆角方蒸笼占画面 50%，在 66% 安全区内 |'
Add-Line '| 传统图标（各 dpi） | `app\res\mipmap-mdpi/hdpi/xhdpi/xxhdpi/xxxhdpi\ic_launcher.png` | 48 / 72 / 96 / 144 / 192 | 圆角方形蒸笼 + 四只小猪包 |'
Add-Line '| 母版大图 | `D:\Doubao\assets\pigbun\pigbun-icon-1024.png` | 1024×1024 | 改图标就从这张出发 |'
Add-Line '| 图标原图 | `D:\Doubao\assets\pigbun\sq.png`（抠白后 `sq-keyed.png`） | 1536×1536 | 重新合成时用这张 |'
Add-Line '| 重新生成全套图标 | `make-steamer-icons.ps1` | — | 会按上面的尺寸全部重出 |'
Add-Line ''
Add-Line '### 换图标的三步'
Add-Line ''
Add-Line '1. 把新素材放成 `D:\Doubao\assets\pigbun\sq.png`（白底方图即可，脚本会自动抠白）。'
Add-Line '2. 跑 `pwsh -NoProfile -File .\make-steamer-icons.ps1`，五个 dpi + 自适应前景一次全部刷新。'
Add-Line '3. 跑 `pwsh -NoProfile -File .\build-app.ps1` 出包。'
Add-Line ''
Add-Line '> 注意：生成出来的图标包不给图标包单独设计图标，它们用的是用户在 App 里选的「包图标」；没选就落回模板里的 `pack_template\res\drawable-nodpi\icon.png`。想改这个兜底图就换那个文件。'
Add-Line ''
Add-Line '## 七、改完怎么出包'
Add-Line ''
Add-Line '```powershell'
Add-Line "Set-Location 'D:\Python\IconPackStudio'"
Add-Line 'pwsh -NoProfile -File .\build-template.ps1   # 只有改了说明页/模板资源才需要'
Add-Line 'pwsh -NoProfile -File .\build-app.ps1        # 输出 dist\PigBun-6.1.apk'
Add-Line '```'
Add-Line ''
Add-Line '签名证书没动（`CN=IconPackStudio`），所以这一版可以直接覆盖安装，导入的图、图标包、配置都还在。'

[System.IO.File]::WriteAllText($out, $sb.ToString(), (New-Object System.Text.UTF8Encoding($false)))
'written: ' + $out + '  ' + (Get-Item $out).Length + ' bytes'
