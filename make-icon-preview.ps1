# 生成图标效果预览：母版 / 圆形遮罩（浅底+深底）/ 桌面实际大小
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

public static class IconPreview3
{
    static void Checker(Graphics g, Rectangle r, int cell, Color a, Color b)
    {
        using (var ba = new SolidBrush(a))
        using (var bb = new SolidBrush(b))
        {
            for (int y = r.Top; y < r.Bottom; y += cell)
                for (int x = r.Left; x < r.Right; x += cell)
                {
                    var cellRect = new Rectangle(x, y, Math.Min(cell, r.Right - x), Math.Min(cell, r.Bottom - y));
                    g.FillRectangle(((x / cell + y / cell) % 2 == 0) ? ba : bb, cellRect);
                }
        }
    }

    // 模拟自适应图标：圆形遮罩 + 前景按 108dp 画布放大 1.5 倍裁切
    static void AdaptiveCircle(Graphics g, Bitmap fg, Rectangle box, bool dark)
    {
        using (var path = new GraphicsPath())
        {
            path.AddEllipse(box);
            var old = g.Clip;
            g.SetClip(path);
            using (var bg = new SolidBrush(dark ? ColorTranslator.FromHtml("#222A33") : Color.White))
                g.FillEllipse(bg, box);
            int big = (int)(box.Width * 108.0 / 72.0);
            int off = (big - box.Width) / 2;
            g.DrawImage(fg, new Rectangle(box.Left - off, box.Top - off, big, big));
            g.Clip = old;
        }
    }

    public static void Build(string master, string fg, string dst)
    {
        int W = 1500, H = 780;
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

            // 1. 母版（透明棋盘，说明没有底卡）
            g.DrawString("图标本体（1024，透明背景）", fL, ink, 50, 38);
            Checker(g, new Rectangle(50, 88, 380, 380), 20,
                    ColorTranslator.FromHtml("#EDF3FA"), ColorTranslator.FromHtml("#FFFFFF"));
            g.DrawImage(src, new Rectangle(50, 88, 380, 380));

            // 2. 圆形遮罩：浅色背景
            g.DrawString("自适应图标 · 圆形遮罩", fL, ink, 490, 38);
            AdaptiveCircle(g, fgBmp, new Rectangle(490, 88, 300, 300), false);
            AdaptiveCircle(g, fgBmp, new Rectangle(810, 88, 300, 300), true);
            g.DrawString("浅色底", fS, ink2, 610, 398);
            g.DrawString("深色底", fS, ink2, 930, 398);

            // 3. 实机尺寸
            g.DrawString("桌面实际大小", fL, ink, 1170, 38);
            using (var tile = new SolidBrush(Color.White))
                g.FillRectangle(tile, 1170, 88, 230, 230);
            g.DrawImage(src, new Rectangle(1190, 108, 192, 192));
            g.DrawString("192 px", fS, ink2, 1190, 306);

            using (var tile2 = new SolidBrush(ColorTranslator.FromHtml("#222A33")))
                g.FillRectangle(tile2, 1170, 330, 230, 140);
            g.DrawImage(src, new Rectangle(1200, 352, 96, 96));
            g.DrawImage(src, new Rectangle(1320, 376, 48, 48));
            g.DrawString("96 / 48 px（深底）", fS, ink2, 1190, 480);

            g.DrawLine(pen, 50, 560, 1420, 560);
            g.DrawString("PigBun · 把图标包成小猪", fS, ink2, 50, 585);
            g.DrawString("圆角方形蒸笼 + 四只小猪包；无底卡：蒸笼占 108dp 画布 68%，正好顶满遮罩可见区",
                fS, ink2, 50, 615);
            g.DrawString("旧版对照：底色 #DCEBF9 蓝卡 + 前景 50%（已废弃）", fS, ink2, 50, 645);
            c.Save(dst, ImageFormat.Png);
        }
    }
}
'@
Add-Type -TypeDefinition $cs -ReferencedAssemblies $refs

[IconPreview3]::Build('D:\Doubao\assets\pigbun\pigbun-icon-1024.png',
                      'D:\Python\IconPackStudio\app\res\drawable\ic_launcher_fg.png',
                      'D:\Doubao\deliverables\PigBun-图标预览.png')
'ok'
