# 生成图标效果预览：108% 出血前景在三种遮罩下的样子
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

public static class IconPreview4
{
    static void Checker(Graphics g, Rectangle r, int cell, Color a, Color b)
    {
        using (var ba = new SolidBrush(a))
        using (var bb = new SolidBrush(b))
        {
            for (int y = r.Top; y < r.Bottom; y += cell)
                for (int x = r.Left; x < r.Right; x += cell)
                {
                    var cr = new Rectangle(x, y, Math.Min(cell, r.Right - x), Math.Min(cell, r.Bottom - y));
                    g.FillRectangle(((x / cell + y / cell) % 2 == 0) ? ba : bb, cr);
                }
        }
    }

    // 在给定形状里画图标层：前景已经是 108% 出血，直接 1:1 铺满画布
    static void Masked(Graphics g, Bitmap fg, Rectangle box, GraphicsPath shape, Color backdrop)
    {
        var old = g.Clip;
        g.SetClip(shape, CombineMode.Intersect);
        using (var b = new SolidBrush(backdrop)) g.FillRectangle(b, box);
        g.DrawImage(fg, box);
        g.Clip = old;
    }

    static GraphicsPath Circle(Rectangle r)
    {
        var p = new GraphicsPath();
        p.AddEllipse(r);
        return p;
    }

    // ColorOS 那种圆角方形（squircle 近似：圆角半径 = 边长 26%）
    static GraphicsPath Squircle(Rectangle r)
    {
        var p = new GraphicsPath();
        float rad = r.Width * 0.26f;
        p.AddArc(r.Left, r.Top, rad * 2, rad * 2, 180, 90);
        p.AddArc(r.Right - rad * 2, r.Top, rad * 2, rad * 2, 270, 90);
        p.AddArc(r.Right - rad * 2, r.Bottom - rad * 2, rad * 2, rad * 2, 0, 90);
        p.AddArc(r.Left, r.Bottom - rad * 2, rad * 2, rad * 2, 90, 90);
        p.CloseFigure();
        return p;
    }

    public static void Build(string master, string fg42, string dst)
    {
        int W = 1500, H = 830;
        using (var c = new Bitmap(W, H, PixelFormat.Format32bppArgb))
        using (var g = Graphics.FromImage(c))
        using (var src = new Bitmap(master))
        using (var fg = new Bitmap(fg42))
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

            g.DrawString("图标本体（1024，透明背景，蒸笼铺满）", fL, ink, 40, 34);
            Checker(g, new Rectangle(40, 84, 300, 300), 20,
                    ColorTranslator.FromHtml("#EDF3FA"), ColorTranslator.FromHtml("#FFFFFF"));
            g.DrawImage(src, new Rectangle(40, 84, 300, 300));
            g.DrawString("边缘略微出血，四角不露透明", fS, ink2, 40, 396);

            g.DrawString("圆角方形遮罩（ColorOS）", fL, ink, 390, 34);
            using (var sq = Squircle(new Rectangle(390, 84, 300, 300)))
                Masked(g, fg, new Rectangle(390, 84, 300, 300), sq, Color.White);
            g.DrawString("铺满，无黑边", fS, ink2, 390, 396);

            g.DrawString("圆形遮罩", fL, ink, 740, 34);
            using (var ci = Circle(new Rectangle(740, 84, 300, 300)))
                Masked(g, fg, new Rectangle(740, 84, 300, 300), ci, Color.White);
            using (var ci2 = Circle(new Rectangle(1090, 84, 300, 300)))
                Masked(g, fg, new Rectangle(1090, 84, 300, 300), ci2,
                       ColorTranslator.FromHtml("#222A33"));
            g.DrawString("只有四角被切（浅底）", fS, ink2, 740, 396);
            g.DrawString("深色壁纸下也干净", fS, ink2, 1090, 396);

            // 实机尺寸
            g.DrawString("桌面实际大小", fL, ink, 40, 470);
            using (var tile = new SolidBrush(Color.White))
                g.FillRectangle(tile, 40, 516, 230, 230);
            g.DrawImage(src, new Rectangle(60, 536, 192, 192));
            g.DrawString("192 px", fS, ink2, 60, 752);

            using (var t2 = new SolidBrush(ColorTranslator.FromHtml("#222A33")))
                g.FillRectangle(t2, 300, 516, 230, 230);
            g.DrawImage(src, new Rectangle(330, 566, 96, 96));
            g.DrawImage(src, new Rectangle(442, 590, 48, 48));
            g.DrawString("96 / 48 px", fS, ink2, 330, 752);

            g.DrawLine(pen, 40, 790, 1420, 790);
            g.DrawString("PigBun · 把图标包成小猪 — 前景顶满画布（102%），无任何底卡", fS, ink2, 40, 800);
            c.Save(dst, ImageFormat.Png);
        }
    }
}
'@
Add-Type -TypeDefinition $cs -ReferencedAssemblies $refs

[IconPreview4]::Build('D:\Doubao\assets\pigbun\pigbun-icon-1024.png',
                      'D:\Python\IconPackStudio\app\res\drawable\ic_launcher_fg.png',
                      'D:\Doubao\deliverables\PigBun-图标预览.png')
'ok'
