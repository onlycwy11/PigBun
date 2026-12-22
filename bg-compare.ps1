# 对比两种自适应底色下的圆形遮罩效果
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

public static class BgCompare
{
    public static void Build(string fg, string dst)
    {
        string[] colors = { "#75AFE3", "#DCEBF9", "#E9F4FE" };
        string[] names = { "#75AFE3 蒸笼蓝", "#DCEBF9 中浅蓝", "#E9F4FE 极浅蓝" };
        int cell = 300, W = 1060, H = 470;
        using (var c = new Bitmap(W, H, PixelFormat.Format32bppArgb))
        using (var g = Graphics.FromImage(c))
        using (var fgBmp = new Bitmap(fg))
        using (var f1 = new Font("Microsoft YaHei", 13, FontStyle.Bold))
        using (var ink = new SolidBrush(ColorTranslator.FromHtml("#1B2A3A")))
        {
            g.SmoothingMode = SmoothingMode.HighQuality;
            g.InterpolationMode = InterpolationMode.HighQualityBicubic;
            g.Clear(ColorTranslator.FromHtml("#F7FAFD"));
            for (int i = 0; i < 3; i++)
            {
                int x = 40 + i * 340;
                g.DrawString(names[i], f1, ink, x, 40);
                using (var path = new GraphicsPath())
                {
                    path.AddEllipse(x, 80, cell, cell);
                    var old = g.Clip;
                    g.SetClip(path);
                    using (var b = new SolidBrush(ColorTranslator.FromHtml(colors[i])))
                        g.FillEllipse(b, x, 80, cell, cell);
                    g.FillEllipse(Brushes.White, x, 80, cell, cell);
                    // 再填一次底色（盖掉白），然后贴前景
                    using (var b2 = new SolidBrush(ColorTranslator.FromHtml(colors[i])))
                        g.FillEllipse(b2, x, 80, cell, cell);
                    g.DrawImage(fgBmp, new Rectangle(x, 80, cell, cell));
                    g.Clip = old;
                }
                // 48px 实拍尺寸
                g.DrawImage(fgBmp, new Rectangle(x + 130, 410, 48, 48));
            }
            c.Save(dst, ImageFormat.Png);
        }
    }
}
'@
Add-Type -TypeDefinition $cs -ReferencedAssemblies $refs
[BgCompare]::Build('D:\Python\IconPackStudio\app\res\drawable\ic_launcher_fg.png',
                   'D:\Doubao\assets\pigbun\bg-compare.png')
'ok'
