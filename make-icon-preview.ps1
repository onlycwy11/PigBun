# 生成图标效果预览：母版 / 圆形遮罩 / 实际尺寸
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
using System.Drawing.Drawing2D;
using System.Drawing.Imaging;

public static class IconPreview2
{
    public static void Build(string master, string fg, string bgColor, string dst)
    {
        int W = 1400, H = 720;
        using (var c = new Bitmap(W, H, PixelFormat.Format32bppArgb))
        using (var g = Graphics.FromImage(c))
        using (var src = new Bitmap(master))
        using (var fgBmp = new Bitmap(fg))
        using (var fL = new Font("Microsoft YaHei", 15, FontStyle.Bold))
        using (var fS = new Font("Microsoft YaHei", 12))
        using (var ink = new SolidBrush(ColorTranslator.FromHtml("#1B2A3A")))
        using (var ink2 = new SolidBrush(ColorTranslator.FromHtml("#6E8399")))
        using (var pen = new Pen(ColorTranslator.FromHtml("#D8E8F4"), 1f))
        {
            g.SmoothingMode = SmoothingMode.HighQuality;
            g.InterpolationMode = InterpolationMode.HighQualityBicubic;
            g.PixelOffsetMode = PixelOffsetMode.HighQuality;
            g.Clear(ColorTranslator.FromHtml("#F7FAFD"));

            g.DrawString("App 图标（1024 母版）", fL, ink, 60, 42);
            g.DrawImage(src, new Rectangle(60, 92, 380, 380));

            g.DrawString("自适应图标 · 圆形遮罩下的样子", fL, ink, 510, 42);
            using (var path = new GraphicsPath())
            {
                path.AddEllipse(510, 92, 380, 380);
                var old = g.Clip;
                g.SetClip(path);
                using (var b = new SolidBrush(ColorTranslator.FromHtml(bgColor)))
                    g.FillEllipse(b, 510, 92, 380, 380);
                // 真实遮罩只露出 108dp 画布中间约 72dp，所以前景要放大 1.5 倍再裁圆
                int big = (int)(380 * 108.0 / 72.0);
                int off = (big - 380) / 2;
                g.DrawImage(fgBmp, new Rectangle(510 - off, 92 - off, big, big));
                g.Clip = old;
            }

            g.DrawString("桌面上的实际大小", fL, ink, 960, 42);
            g.DrawImage(src, new Rectangle(960, 100, 192, 192));
            g.DrawString("192 px", fS, ink2, 960, 300);
            g.DrawImage(src, new Rectangle(1180, 148, 96, 96));
            g.DrawString("96 px", fS, ink2, 1180, 252);
            g.DrawImage(src, new Rectangle(1300, 172, 48, 48));
            g.DrawString("48 px", fS, ink2, 1300, 228);

            g.DrawLine(pen, 60, 520, 1340, 520);
            g.DrawString("PigBun · 把图标包成小猪", fS, ink2, 60, 545);
            g.DrawString("圆角方形蒸笼 + 四只小猪包；自适应前景占 108dp 画布 50%，底色 #DCEBF9",
                fS, ink2, 60, 575);
            c.Save(dst, ImageFormat.Png);
        }
    }
}
'@
Add-Type -TypeDefinition $cs -ReferencedAssemblies $refs

[IconPreview2]::Build('D:\Doubao\assets\pigbun\pigbun-icon-1024.png',
                      'D:\Python\IconPackStudio\app\res\drawable\ic_launcher_fg.png',
                      '#DCEBF9',
                      'D:\Doubao\deliverables\PigBun-图标预览.png')
'ok'
