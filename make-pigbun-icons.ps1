# 用透明猪脸重做 App 图标：蓝色圆角矩形底 + 居中猪脸
#  1) 传统图标：合成整图后按 dpi 尺寸输出
#  2) 自适应前景：只放猪脸（在 66% 安全区内），底色交给 ic_launcher_bg.xml
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$cs = @'
using System;
using System.Drawing;
using System.Drawing.Imaging;
using System.Drawing.Drawing2D;

public static class PigBunCompose
{
    static Bitmap Load(string path)
    {
        using (var raw = new Bitmap(path))
        {
            var b = new Bitmap(raw.Width, raw.Height, PixelFormat.Format32bppArgb);
            using (var g = Graphics.FromImage(b)) g.DrawImage(raw, 0, 0, raw.Width, raw.Height);
            return b;
        }
    }

    // 去掉四周全透明的边，返回猪脸的紧包围盒
    static Rectangle Content(Bitmap b)
    {
        int minX = b.Width, minY = b.Height, maxX = -1, maxY = -1;
        for (int y = 0; y < b.Height; y++)
            for (int x = 0; x < b.Width; x++)
                if (b.GetPixel(x, y).A > 8)
                {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
        if (maxX < 0) throw new Exception("empty image");
        return Rectangle.FromLTRB(minX, minY, maxX + 1, maxY + 1);
    }

    static Graphics Prepare(Bitmap canvas)
    {
        var g = Graphics.FromImage(canvas);
        g.SmoothingMode = SmoothingMode.HighQuality;
        g.InterpolationMode = InterpolationMode.HighQualityBicubic;
        g.PixelOffsetMode = PixelOffsetMode.HighQuality;
        g.Clear(Color.Transparent);
        return g;
    }

    static void RoundedRect(Graphics g, Brush brush, RectangleF r, float radius)
    {
        float d = radius * 2;
        using (var p = new GraphicsPath())
        {
            p.AddArc(r.X, r.Y, d, d, 180, 90);
            p.AddArc(r.Right - d, r.Y, d, d, 270, 90);
            p.AddArc(r.Right - d, r.Bottom - d, d, d, 0, 90);
            p.AddArc(r.X, r.Bottom - d, d, d, 90, 90);
            p.CloseFigure();
            g.FillPath(brush, p);
        }
    }

    static void DrawPig(Graphics g, Bitmap pig, Rectangle box, double ratio)
    {
        var c = Content(pig);
        double scale = Math.Min(box.Width * ratio / c.Width, box.Height * ratio / c.Height);
        int dw = (int)Math.Round(c.Width * scale);
        int dh = (int)Math.Round(c.Height * scale);
        int dx = box.X + (box.Width - dw) / 2;
        int dy = box.Y + (box.Height - dh) / 2;
        g.DrawImage(pig, new Rectangle(dx, dy, dw, dh), c, GraphicsUnit.Pixel);
    }

    // 蓝色圆角矩形 + 猪脸
    public static void MakeSquare(string pigPath, string dstPath, int size, string colorHex, double pigRatio)
    {
        using (var pig = Load(pigPath))
        using (var big = new Bitmap(1024, 1024, PixelFormat.Format32bppArgb))
        using (var g = Prepare(big))
        {
            var col = ColorTranslator.FromHtml(colorHex);
            using (var brush = new SolidBrush(col))
                RoundedRect(g, brush, new RectangleF(14, 14, 996, 996), 210);
            DrawPig(g, pig, new Rectangle(0, 0, 1024, 1024), pigRatio);

            using (var outBmp = new Bitmap(size, size, PixelFormat.Format32bppArgb))
            using (var g2 = Prepare(outBmp))
            {
                g2.DrawImage(big, new Rectangle(0, 0, size, size), new Rectangle(0, 0, 1024, 1024), GraphicsUnit.Pixel);
                outBmp.Save(dstPath, ImageFormat.Png);
            }
        }
    }

    // 只放猪脸，透明底（自适应图标前景）
    public static void MakeForeground(string pigPath, string dstPath, int size, double pigRatio)
    {
        using (var pig = Load(pigPath))
        using (var outBmp = new Bitmap(size, size, PixelFormat.Format32bppArgb))
        using (var g = Prepare(outBmp))
        {
            DrawPig(g, pig, new Rectangle(0, 0, size, size), pigRatio);
            outBmp.Save(dstPath, ImageFormat.Png);
        }
    }
}
'@

$refs = @('System.Drawing',
    (Join-Path $PSHOME 'System.Drawing.Common.dll'),
    (Join-Path $PSHOME 'System.Drawing.Primitives.dll'),
    (Join-Path $PSHOME 'System.Private.Windows.Core.dll'),
    (Join-Path $PSHOME 'System.Private.Windows.GdiPlus.dll'))
Add-Type -TypeDefinition $cs -ReferencedAssemblies $refs

$root = 'D:\Python\IconPackStudio'
$pig = 'D:\Doubao\assets\pigbun\pig.png'
$blue = '#5FA9EE'

[PigBunCompose]::MakeForeground($pig, (Join-Path $root 'app\res\drawable\ic_launcher_fg.png'), 432, 0.58)

$sizes = [ordered]@{ 'mipmap-mdpi' = 48; 'mipmap-hdpi' = 72; 'mipmap-xhdpi' = 96; 'mipmap-xxhdpi' = 144; 'mipmap-xxxhdpi' = 192 }
foreach ($k in $sizes.Keys) {
    $dir = Join-Path $root ('app\res\' + $k)
    if (!(Test-Path $dir)) { New-Item -ItemType Directory -Path $dir | Out-Null }
    [PigBunCompose]::MakeSquare($pig, (Join-Path $dir 'ic_launcher.png'), $sizes[$k], $blue, 0.62)
}

[PigBunCompose]::MakeSquare($pig, 'D:\Doubao\assets\pigbun\pigbun-icon-1024.png', 1024, $blue, 0.62)
Get-ChildItem (Join-Path $root 'app\res') -Recurse -File | Where-Object { $_.Name -eq 'ic_launcher.png' } |
    ForEach-Object { $_.FullName.Replace($root + '\', '') + ' ' + $_.Length }
