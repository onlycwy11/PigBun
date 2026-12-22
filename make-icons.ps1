# 生成自适应图标的前景（432×432 透明 PNG）
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$dest = "D:\Python\IconPackStudio\app\res\drawable\ic_launcher_fg.png"
$size = 432
$bmp = New-Object System.Drawing.Bitmap $size, $size
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.SmoothingMode = 'AntiAlias'
$g.Clear([System.Drawing.Color]::Transparent)

$white = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::White)
function RoundedRect($g, $brush, $x, $y, $w, $h, $r) {
    $p = New-Object System.Drawing.Drawing2D.GraphicsPath
    $d = $r * 2
    $p.AddArc($x, $y, $d, $d, 180, 90)
    $p.AddArc($x + $w - $d, $y, $d, $d, 270, 90)
    $p.AddArc($x + $w - $d, $y + $h - $d, $d, $d, 0, 90)
    $p.AddArc($x, $y + $h - $d, $d, $d, 90, 90)
    $p.CloseFigure()
    $g.FillPath($brush, $p)
    $p.Dispose()
}

# 2×2 图标格，居中，整体约占 46%（在 66% 安全区内）
$cell = 74
$gap = 22
$total = $cell * 2 + $gap
$ox = [int](($size - $total) / 2)
$oy = $ox
RoundedRect $g $white $ox $oy $cell $cell 20
RoundedRect $g $white ($ox + $cell + $gap) $oy $cell $cell 20
RoundedRect $g $white $ox ($oy + $cell + $gap) $cell $cell 20
# 右下角用半透明表示「正在替换」
$alpha = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(130, 255, 255, 255))
RoundedRect $g $alpha ($ox + $cell + $gap) ($oy + $cell + $gap) $cell $cell 20

$g.Dispose()
$bmp.Save($dest, [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()
"前景图标已生成: $dest"
