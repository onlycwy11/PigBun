package com.iconpack.studio;

import android.graphics.Bitmap;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * 写 Windows 的 .ico / .cur 容器。
 *
 * <p>两种文件结构完全一样：ICONDIR（6 字节）+ 每个尺寸一条 16 字节的 ICONDIRENTRY + 图像数据。
 * 区别只有两处：头里的 type（1=图标，2=指针），以及目录项里的 wPlanes/wBitCount 两个字段——
 * 在 .cur 里它们被拿来存热点坐标（x/y），不再表示调色板信息。
 *
 * <p>图像数据：常规尺寸写 32bpp BMP（BITMAPINFOHEADER + BGRA 自下而上 + 1bpp AND 掩码），
 * 256 写 PNG——这是 Windows 自己的惯例（Vista 起资源管理器/预览都认 PNG 帧），
 * 而一张 256 的裸位图要 262 KB，压成 PNG 只有几十 KB，对手机端存图分享更友好。
 * .cur 一律用 BMP，因为部分光标渲染路径不认 PNG。
 */
public final class IcoWriter {

    public static final int TYPE_ICO = 1;
    public static final int TYPE_CUR = 2;

    private IcoWriter() {
    }

    /**
     * 图标：16–128 写 BMP，256 写 PNG。
     * 256 若也写 BMP，Windows 资源管理器照样能显示，但 System.Drawing（.NET、很多老工具）
     * 会把 256 那一档跳过，看起来像「没有大图标」；PNG 帧反而在 Vista+ 全平台通用。
     */
    public static byte[] ico(Bitmap[] frames) throws IOException {
        return build(TYPE_ICO, frames, 0f, 0f);
    }

    /** 指针：全部用 32bpp BMP，热点按第一帧的归一化坐标换算到每个尺寸。 */
    public static byte[] cur(Bitmap[] frames, float hotX, float hotY) throws IOException {
        return build(TYPE_CUR, frames, hotX, hotY);
    }

    private static byte[] build(int type, Bitmap[] frames, float hotX, float hotY) throws IOException {
        if (frames == null || frames.length == 0) {
            throw new IOException("没有可写入的图像");
        }
        int count = frames.length;
        byte[][] data = new byte[count][];
        for (int i = 0; i < count; i++) {
            boolean png = type == TYPE_ICO && frames[i].getWidth() >= 256;
            data[i] = png ? toPng(frames[i]) : toDib(frames[i]);
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream(64 * 1024);
        writeLe16(out, 0);            // reserved
        writeLe16(out, type);         // 1 = ico, 2 = cur
        writeLe16(out, count);

        int offset = 6 + 16 * count;
        for (int i = 0; i < count; i++) {
            Bitmap b = frames[i];
            int w = b.getWidth();
            int h = b.getHeight();
            // 256 在目录项里用 0 表示（字段只有 1 字节）
            out.write(w >= 256 ? 0 : w);
            out.write(h >= 256 ? 0 : h);
            out.write(0);             // 调色板颜色数
            out.write(0);             // reserved
            if (type == TYPE_CUR) {
                int hx = Math.round(hotX * w);
                int hy = Math.round(hotY * h);
                hx = Math.max(0, Math.min(w - 1, hx));
                hy = Math.max(0, Math.min(h - 1, hy));
                writeLe16(out, hx);   // .cur：热点 X
                writeLe16(out, hy);   // .cur：热点 Y
            } else {
                writeLe16(out, 1);    // .ico：planes
                writeLe16(out, 32);   // .ico：bpp
            }
            writeLe32(out, data[i].length);
            writeLe32(out, offset);
            offset += data[i].length;
        }
        for (int i = 0; i < count; i++) {
            out.write(data[i], 0, data[i].length);
        }
        return out.toByteArray();
    }

    // ---------------------------------------------------------------- 编码

    /** PNG：直接交给系统编码器，保留 alpha。 */
    private static byte[] toPng(Bitmap b) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(32 * 1024);
        if (!b.compress(Bitmap.CompressFormat.PNG, 100, bos)) {
            throw new IOException("PNG 编码失败");
        }
        return bos.toByteArray();
    }

    /** 32bpp BMP：40 字节信息头 + BGRA 自下而上像素 + 全 0 的 AND 掩码。 */
    private static byte[] toDib(Bitmap b) throws IOException {
        int w = b.getWidth();
        int h = b.getHeight();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);

        int andRow = ((w + 31) / 32) * 4;   // 1bpp，行按 4 字节对齐
        int andSize = andRow * h;
        int size = 40 + w * h * 4 + andSize;

        ByteArrayOutputStream bos = new ByteArrayOutputStream(size);
        writeLe32(bos, 40);                 // biSize
        writeLe32(bos, w);                  // biWidth
        writeLe32(bos, h * 2);              // biHeight：XOR + AND 两张图叠起来
        writeLe16(bos, 1);                  // biPlanes
        writeLe16(bos, 32);                 // biBitCount
        writeLe32(bos, 0);                  // biCompression = BI_RGB
        writeLe32(bos, w * h * 4);          // biSizeImage
        writeLe32(bos, 0);
        writeLe32(bos, 0);
        writeLe32(bos, 0);
        writeLe32(bos, 0);

        for (int y = h - 1; y >= 0; y--) {  // BMP 自下而上
            for (int x = 0; x < w; x++) {
                int c = px[y * w + x];
                bos.write(c & 0xFF);            // B
                bos.write((c >> 8) & 0xFF);     // G
                bos.write((c >> 16) & 0xFF);    // R
                bos.write((c >>> 24) & 0xFF);   // A
            }
        }
        byte[] zeros = new byte[andRow];    // 全 0 = 交给 alpha 通道决定透明度
        for (int y = 0; y < h; y++) {
            bos.write(zeros, 0, andRow);
        }
        return bos.toByteArray();
    }

    private static void writeLe16(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF);
        out.write((v >> 8) & 0xFF);
    }

    private static void writeLe32(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF);
        out.write((v >> 8) & 0xFF);
        out.write((v >> 16) & 0xFF);
        out.write((v >> 24) & 0xFF);
    }
}

