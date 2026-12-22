# 出 PigBun 的 LOGO（就是图2那种：浅蓝圆角方块 + 蒸笼带边完整居中）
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

public static class PigLogos
{
    public static void Make(string steamer, string dst, int size, double inner, string cardHex, string outHex)
    {
        int radius = (int)Math.Round(size * 0.235);
        using (var canvas = new Bitmap(size, size, PixelFormat.Format32bppArgb))
        using (var g = Graphics.FromImage(canvas))
        using (var src = new Bitmap(steamer))
        {
            g.SmoothingMode = SmoothingMode.HighQuality;
            g.InterpolationMode = InterpolationMode.HighQualityBicubic;
            g.PixelOffsetMode = PixelOffsetMode.HighQuality;
            g.CompositingQuality = CompositingQuality.HighQuality;
            g.Clear(Color.Transparent);

            var tile = new Rectangle(0, 0, size, size);
            using (var path = Round(tile, radius))
            using (var b = new SolidBrush(ColorTranslator.FromHtml(cardHex)))
                g.FillPath(b, path);

            int s = (int)Math.Round(size * inner);
            int off = (size - s) / 2;
            g.DrawImage(src, new Rectangle(off, off, s, s));

            // 外侧留 1px 极淡描边，缩到桌面大小时边缘更干净
            using (var path = Round(tile, radius))
            using (var p = new Pen(ColorTranslator.FromHtml(outHex), Math.Max(1f, size / 512f)))
                g.DrawPath(p, path);

            canvas.Save(dst, ImageFormat.Png);
        }
    }

    static GraphicsPath Round(Rectangle r, int rad)
    {
        var p = new GraphicsPath();
        p.AddArc(r.Left, r.Top, rad * 2, rad * 2, 180, 90);
        p.AddArc(r.Right - rad * 2, r.Top, rad * 2, rad * 2, 270, 90);
        p.AddArc(r.Right - rad * 2, r.Bottom - rad * 2, rad * 2, rad * 2, 0, 90);
        p.AddArc(r.Left, r.Bottom - rad * 2, rad * 2, rad * 2, 90, 90);
        p.CloseFigure();
        return p;
    }
}
'@
Add-Type -TypeDefinition $cs -ReferencedAssemblies $refs

$dst = 'D:\Doubao\deliverables\PigBun-LOGO.png'
[PigLogos]::Make('D:\Doubao\assets\pigbun\pigbun-icon-1024.png', $dst, 1024, 0.88, '#D7E9F7', '#CBE2F4')
"logo done: $dst"
