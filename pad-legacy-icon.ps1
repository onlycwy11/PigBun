# 传统位图图标：在蒸笼下面垫一层同色蓝，避免系统给图标留一圈透明边
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$refs = @('System.Drawing',
    (Join-Path $PSHOME 'System.Drawing.Common.dll'),
    (Join-Path $PSHOME 'System.Drawing.Primitives.dll'),
    (Join-Path $PSHOME 'System.Private.Windows.Core.dll'),
    (Join-Path $PSHOME 'System.Private.Windows.GdiPlus.dll'))

$cs = @'
using System;
using System.Drawing;
using System.Drawing.Imaging;
using System.Drawing.Drawing2D;

public static class IconPad
{
    public static void Fill(string path, string hex)
    {
        string tmp = path + ".pad.png";
        using (var src = new Bitmap(path))
        using (var dst = new Bitmap(src.Width, src.Height, PixelFormat.Format32bppArgb))
        using (var g = Graphics.FromImage(dst))
        {
            g.SmoothingMode = SmoothingMode.HighQuality;
            g.InterpolationMode = InterpolationMode.HighQualityBicubic;
            g.PixelOffsetMode = PixelOffsetMode.HighQuality;
            using (var b = new SolidBrush(ColorTranslator.FromHtml(hex)))
                g.FillRectangle(b, 0, 0, dst.Width, dst.Height);
            g.DrawImage(src, new Rectangle(0, 0, src.Width, src.Height));
            dst.Save(tmp, ImageFormat.Png);
        }
        System.IO.File.Copy(tmp, path, true);
        System.IO.File.Delete(tmp);
    }
}
'@
Add-Type -TypeDefinition $cs -ReferencedAssemblies $refs

$root = 'D:\Python\IconPackStudio'
foreach ($d in 'mdpi', 'hdpi', 'xhdpi', 'xxhdpi', 'xxxhdpi') {
    $p = Join-Path $root ('app\res\mipmap-' + $d + '\ic_launcher.png')
    [IconPad]::Fill($p, '#7FB7E9')
    $p + ' ok'
}
