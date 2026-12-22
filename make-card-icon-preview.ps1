# 备选图标：圆形蒸笼 + 白色圆角矩形底卡（只出预览，不改 App 资源）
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
using System.Runtime.InteropServices;

public static class CardIcon
{
    static Bitmap LoadArgb(string path)
    {
        using (var raw = new Bitmap(path))
        {
            var b = new Bitmap(raw.Width, raw.Height, PixelFormat.Format32bppArgb);
            using (var g = Graphics.FromImage(b)) g.DrawImage(raw, 0, 0, raw.Width, raw.Height);
            return b;
        }
    }

    // 抠掉外围纯白
    public static void KeyWhite(string src, string dst)
    {
        using (var bmp = LoadArgb(src))
        {
            var rect = new Rectangle(0, 0, bmp.Width, bmp.Height);
            var data = bmp.LockBits(rect, ImageLockMode.ReadWrite, PixelFormat.Format32bppArgb);
            int[] px = new int[bmp.Width * bmp.Height];
            Marshal.Copy(data.Scan0, px, 0, px.Length);
            for (int i = 0; i < px.Length; i++)
            {
                int c = px[i];
                int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
                int mx = Math.Max(r, Math.Max(g, b));
                int mn = Math.Min(r, Math.Min(g, b));
                if (mn >= 250 && mx - mn <= 4) px[i] = 0;
                else if (mn >= 242 && mx - mn <= 7)
                {
                    int a = (int)(255.0 * (250 - mn) / 8.0);
                    if (a < 0) a = 0; if (a > 255) a = 255;
                    px[i] = (a << 24) | (c & 0x00FFFFFF);
                }
            }
            Marshal.Copy(px, 0, data.Scan0, px.Length);
            bmp.UnlockBits(data);
            bmp.Save(dst, ImageFormat.Png);
        }
    }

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
        return Rectangle.FromLTRB(minX, minY, maxX + 1, maxY + 1);
    }

    // 白色圆角矩形卡 + 圆形蒸笼
    public static void Compose(string steamerKeyed, string dst, int size, double cardRatio, double pigRatio, bool withCard)
    {
        using (var st = LoadArgb(steamerKeyed))
        using (var canvas = new Bitmap(size, size, PixelFormat.Format32bppArgb))
        using (var g = Graphics.FromImage(canvas))
        {
            g.SmoothingMode = SmoothingMode.HighQuality;
            g.InterpolationMode = InterpolationMode.HighQualityBicubic;
            g.PixelOffsetMode = PixelOffsetMode.HighQuality;
            g.Clear(Color.Transparent);

            int card = (int)(size * cardRatio);
            int ox = (size - card) / 2, oy = ox;
            float radius = card * 0.22f;

            if (withCard)
            {
                using (var path = new GraphicsPath())
                {
                    float d = radius * 2;
                    path.AddArc(ox, oy, d, d, 180, 90);
                    path.AddArc(ox + card - d, oy, d, d, 270, 90);
                    path.AddArc(ox + card - d, oy + card - d, d, d, 0, 90);
                    path.AddArc(ox, oy + card - d, d, d, 90, 90);
                    path.CloseFigure();
                    using (var fill = new SolidBrush(Color.White)) g.FillPath(fill, path);
                    float hair = Math.Max(1.5f, size / 512f);
                    using (var pen = new Pen(ColorTranslator.FromHtml("#E1EEFA"), hair))
                        g.DrawPath(pen, path);
                }
            }

            var c = Content(st);
            double k = Math.Min(card * pigRatio / c.Width, card * pigRatio / c.Height);
            int dw = (int)Math.Round(c.Width * k), dh = (int)Math.Round(c.Height * k);
            g.DrawImage(st, new Rectangle(ox + (card - dw) / 2, oy + (card - dh) / 2, dw, dh), c, GraphicsUnit.Pixel);
            canvas.Save(dst, ImageFormat.Png);
        }
    }

    // 对比预览：卡版 vs 现在这版
    public static void Preview(string cardMaster, string curMaster, string cardFg, string dst)
    {
        int W = 1400, H = 620;
        using (var c = new Bitmap(W, H, PixelFormat.Format32bppArgb))
        using (var g = Graphics.FromImage(c))
        using (var card = new Bitmap(cardMaster))
        using (var cur = new Bitmap(curMaster))
        using (var fg = new Bitmap(cardFg))
        using (var fL = new Font("Microsoft YaHei", 15, FontStyle.Bold))
        using (var fS = new Font("Microsoft YaHei", 12))
        using (var ink = new SolidBrush(ColorTranslator.FromHtml("#1B2A3A")))
        using (var ink2 = new SolidBrush(ColorTranslator.FromHtml("#6E8399")))
        {
            g.SmoothingMode = SmoothingMode.HighQuality;
            g.InterpolationMode = InterpolationMode.HighQualityBicubic;
            g.PixelOffsetMode = PixelOffsetMode.HighQuality;
            g.Clear(ColorTranslator.FromHtml("#F7FAFD"));

            g.DrawString("备选 B：圆形蒸笼 + 白色圆角矩形底卡", fL, ink, 60, 36);
            g.DrawImage(card, new Rectangle(60, 80, 300, 300));
            // 圆形遮罩（底色 DCEBF9）
            using (var path = new GraphicsPath())
            {
                path.AddEllipse(400, 80, 300, 300);
                var old = g.Clip;
                g.SetClip(path);
                using (var b = new SolidBrush(ColorTranslator.FromHtml("#DCEBF9")))
                    g.FillEllipse(b, 400, 80, 300, 300);
                int big = (int)(300 * 108.0 / 72.0), off = (big - 300) / 2;
                g.DrawImage(fg, new Rectangle(400 - off, 80 - off, big, big));
                g.Clip = old;
            }
            g.DrawImage(card, new Rectangle(740, 128, 192, 192));
            g.DrawImage(card, new Rectangle(960, 176, 96, 96));
            g.DrawImage(card, new Rectangle(1080, 200, 48, 48));
            g.DrawString("192 / 96 / 48 px", fS, ink2, 740, 330);

            g.DrawString("当前这版：圆角方形蒸笼", fL, ink, 60, 420);
            g.DrawImage(cur, new Rectangle(60, 460, 120, 120));
            g.DrawString("对照用", fS, ink2, 195, 500);

            g.DrawString("白卡 + 圆蒸笼更「静态卡片」，方蒸笼更整体；色块对比看小尺寸哪个更清楚。",
                fS, ink2, 400, 500);
            c.Save(dst, ImageFormat.Png);
        }
    }
}
'@

Add-Type -TypeDefinition $cs -ReferencedAssemblies $refs

$assets = 'D:\Doubao\assets\pigbun'
$orig = Join-Path $assets 'round-orig.png'
if (!(Test-Path $orig)) { Invoke-WebRequest -Uri 'https://aka.doubaocdn.com/s/PuMVtGLnSt' -OutFile $orig -UseBasicParsing }
$keyed = Join-Path $assets 'round-keyed.png'
[CardIcon]::KeyWhite($orig, $keyed)

$master = Join-Path $assets 'card-icon-1024.png'
[CardIcon]::Compose($keyed, $master, 1024, 0.92, 0.78, $true)
$fg = Join-Path $assets 'card-icon-fg-432.png'
[CardIcon]::Compose($keyed, $fg, 432, 0.92, 0.78, $true)

[CardIcon]::Preview($master, 'D:\Doubao\assets\pigbun\pigbun-icon-1024.png', $fg,
                     'D:\Doubao\deliverables\PigBun-图标备选.png')
'ok'
