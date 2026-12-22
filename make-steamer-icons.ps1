# 用「一笼图标（方蒸笼）」重做 App 图标
#  传统图标：抠掉外围纯白，铺满各 dpi
#  自适应：前景 = 蒸笼实心边缘顶满整块 108dp 画布（102% 轻微出血），无任何底卡
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$cs = @'
using System;
using System.Drawing;
using System.Drawing.Imaging;
using System.Drawing.Drawing2D;
using System.Runtime.InteropServices;

public static class SteamerIcon
{
    static int[] Load(string path, out int w, out int h)
    {
        using (var bmp = new Bitmap(path))
        {
            w = bmp.Width; h = bmp.Height;
            var rect = new Rectangle(0, 0, w, h);
            using (var copy = bmp.Clone(rect, PixelFormat.Format32bppArgb))
            {
                var data = copy.LockBits(rect, ImageLockMode.ReadOnly, PixelFormat.Format32bppArgb);
                int[] px = new int[w * h];
                Marshal.Copy(data.Scan0, px, 0, px.Length);
                copy.UnlockBits(data);
                return px;
            }
        }
    }

    static Bitmap Build(int[] px, int w, int h)
    {
        var bmp = new Bitmap(w, h, PixelFormat.Format32bppArgb);
        var rect = new Rectangle(0, 0, w, h);
        var data = bmp.LockBits(rect, ImageLockMode.WriteOnly, PixelFormat.Format32bppArgb);
        Marshal.Copy(px, 0, data.Scan0, px.Length);
        bmp.UnlockBits(data);
        return bmp;
    }

    // 抠掉外围纯白（蒸笼内部是浅蓝，不会被误伤）
    public static void KeyWhite(string src, string dst)
    {
        int w, h; var px = Load(src, out w, out h);
        for (int y = 0; y < h; y++)
        {
            for (int x = 0; x < w; x++)
            {
                int i = y * w + x;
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
        }
        using (var b = Build(px, w, h)) b.Save(dst, ImageFormat.Png);
    }

    // 去掉外围淡光晕：alpha 低于阈值的像素一律清零，留下蒸笼的实心边缘
    public static void Solid(string src, string dst, int thr)
    {
        int w, h; var px = Load(src, out w, out h);
        for (int i = 0; i < px.Length; i++)
        {
            int a = (px[i] >> 24) & 0xFF;
            if (a < thr) px[i] = 0;
        }
        using (var b = Build(px, w, h)) b.Save(dst, ImageFormat.Png);
    }

    // 裁到内容包围盒，按比例放进方形画布
    public static void Fit(string src, string dst, int size, double ratio)
    {
        int w, h; var px = Load(src, out w, out h);
        // 用行/列直方图找包围盒，过滤掉零星噪点（原图边缘有少量浅色杂质）
        var colCnt = new int[w];
        var rowCnt = new int[h];
        int solidThr = 200;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
            {
                if (((px[y * w + x] >> 24) & 0xFF) > solidThr) { colCnt[x]++; rowCnt[y]++; }
            }
        int minX = -1, maxX = -1, minY = -1, maxY = -1;
        for (int x = 0; x < w; x++) if (colCnt[x] > h * 0.03) { if (minX < 0) minX = x; maxX = x; }
        for (int y = 0; y < h; y++) if (rowCnt[y] > w * 0.03) { if (minY < 0) minY = y; maxY = y; }
        if (maxX < 0 || maxY < 0) throw new Exception("empty: " + src);
        int bw = maxX - minX + 1, bh = maxY - minY + 1;

        using (var srcBmp = Build(px, w, h))
        using (var canvas = new Bitmap(size, size, PixelFormat.Format32bppArgb))
        using (var g = Graphics.FromImage(canvas))
        {
            g.SmoothingMode = SmoothingMode.HighQuality;
            g.InterpolationMode = InterpolationMode.HighQualityBicubic;
            g.PixelOffsetMode = PixelOffsetMode.HighQuality;
            g.Clear(Color.Transparent);
            double k = Math.Min(size * ratio / bw, size * ratio / bh);
            int dw = (int)Math.Round(bw * k), dh = (int)Math.Round(bh * k);
            g.DrawImage(srcBmp, new Rectangle((size - dw) / 2, (size - dh) / 2, dw, dh),
                        new Rectangle(minX, minY, bw, bh), GraphicsUnit.Pixel);
            canvas.Save(dst, ImageFormat.Png);
        }
    }

    public static string Sample(string src, double fx, double fy)
    {
        int w, h; var px = Load(src, out w, out h);
        int c = px[((int)(h * fy)) * w + (int)(w * fx)];
        return String.Format("#{0:X2}{1:X2}{2:X2}", (c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF);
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
$src = 'D:\Doubao\assets\pigbun\sq.png'
$tmp = 'D:\Doubao\assets\pigbun\sq-keyed.png'
$solid = 'D:\Doubao\assets\pigbun\sq-solid.png'

[SteamerIcon]::KeyWhite($src, $tmp)
[SteamerIcon]::Solid($tmp, $solid, 150)
'plate color: ' + [SteamerIcon]::Sample($src, 0.5, 0.12)

# 传统图标：铺满
$sizes = [ordered]@{ 'mipmap-mdpi' = 48; 'mipmap-hdpi' = 72; 'mipmap-xhdpi' = 96; 'mipmap-xxhdpi' = 144; 'mipmap-xxxhdpi' = 192 }
foreach ($k in $sizes.Keys) {
    $dir = Join-Path $root ('app\res\' + $k)
    if (!(Test-Path $dir)) { New-Item -ItemType Directory -Path $dir | Out-Null }
    [SteamerIcon]::Fit($solid, (Join-Path $dir 'ic_launcher.png'), $sizes[$k], 1.0)
}

# 自适应前景：留安全区
[SteamerIcon]::Fit($solid, (Join-Path $root 'app\res\drawable\ic_launcher_fg.png'), 432, 0.667)

# 母版与预览用大图
[SteamerIcon]::Fit($solid, 'D:\Doubao\assets\pigbun\pigbun-icon-1024.png', 1024, 1.0)

Get-ChildItem (Join-Path $root 'app\res') -Recurse -File | Where-Object { $_.Name -eq 'ic_launcher.png' } |
    ForEach-Object { $_.FullName.Replace($root + '\', '') + ' ' + $_.Length }
