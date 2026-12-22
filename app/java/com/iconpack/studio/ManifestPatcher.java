package com.iconpack.studio;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * 直接改模板 APK 里 AndroidManifest.xml（二进制 XML）的 versionCode。
 *
 * <p>为什么必须改：ColorOS 会把「已解析过的图标包」按 包名 + versionCode 缓存。
 * 我们的包永远叫 com.iconpack.studio.generated，模板里 versionCode 固定是 1，
 * 于是第一次解析失败的结果会被一直复用——后面再怎么修格式，桌面读到的还是旧的空结果。
 * 每次生成给一个不同的 versionCode（用时间戳），系统的缓存键就变了，会重新解析。
 *
 * <p>只改一个 int 属性，字节长度完全不变，所以不需要重排任何 offset。
 */
public final class ManifestPatcher {

    private static final int RES_XML_TYPE = 0x0003;
    private static final int RES_STRING_POOL_TYPE = 0x0001;
    private static final int RES_XML_START_ELEMENT_TYPE = 0x0102;
    private static final int TYPE_INT_DEC = 0x10;
    private static final int NO_ENTRY = -1;

    private ManifestPatcher() {
    }

    /** @return 改好 versionCode 的新 manifest 字节；找不到就原样返回。 */
    public static byte[] withVersionCode(byte[] axml, int versionCode) {
        if (axml == null || axml.length < 8) {
            return axml;
        }
        try {
            byte[] out = axml.clone();
            int offset = 8; // RES_XML_TYPE header
            String[] pool = null;
            while (offset + 8 <= out.length) {
                int type = u16(out, offset);
                int headerSize = u16(out, offset + 2);
                int size = (int) u32(out, offset + 4);
                if (size <= 0 || offset + size > out.length) {
                    break;
                }
                if (type == RES_STRING_POOL_TYPE) {
                    pool = readStringPool(out, offset, headerSize, size);
                } else if (type == RES_XML_START_ELEMENT_TYPE && pool != null) {
                    if (patchElement(out, offset, headerSize, pool, versionCode)) {
                        return out;
                    }
                }
                offset += size;
            }
        } catch (Throwable ignored) {
            // 任何解析异常都退回原样，绝不让生成流程挂掉
        }
        return axml;
    }

    private static boolean patchElement(byte[] b, int start, int headerSize, String[] pool, int vc) {
        int nameIdx = (int) u32(b, start + 20);
        if (nameIdx < 0 || nameIdx >= pool.length || !"manifest".equals(pool[nameIdx])) {
            return false;
        }
        int attrStart = u16(b, start + 24);
        int attrCount = u16(b, start + 28);
        // 属性表起点 = 结构头（16 字节） + attributeStart；attributeStart 是相对 attrExt 的偏移
        int p = start + 16 + attrStart;
        for (int i = 0; i < attrCount; i++) {
            int a = p + i * 20;
            if (a + 20 > b.length) {
                return false;
            }
            int attrNameIdx = (int) u32(b, a + 4);
            if (attrNameIdx < 0 || attrNameIdx >= pool.length) {
                continue;
            }
            if ("versionCode".equals(pool[attrNameIdx])) {
                // 属性布局：ns(4) name(4) rawValue(4) size(2) res0(1) dataType(1) data(4)
                putU32(b, a + 8, NO_ENTRY);        // rawValue 清掉，避免读字符串
                b[a + 12] = 8;                     // Res_value.size
                b[a + 13] = 0;
                b[a + 14] = 0;                     // res0
                b[a + 15] = (byte) TYPE_INT_DEC;   // dataType
                putU32(b, a + 16, vc);             // data
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------ 字符串池

    private static String[] readStringPool(byte[] b, int start, int headerSize, int size) {
        int count = (int) u32(b, start + 8);
        int flags = (int) u32(b, start + 16);
        int stringsStart = (int) u32(b, start + 20);
        boolean utf8 = (flags & 0x100) != 0;
        String[] out = new String[count];
        int offsetsAt = start + headerSize;
        int dataAt = start + stringsStart;
        for (int i = 0; i < count; i++) {
            int off = (int) u32(b, offsetsAt + i * 4);
            out[i] = utf8 ? readUtf8(b, dataAt + off) : readUtf16(b, dataAt + off);
        }
        return out;
    }

    private static String readUtf8(byte[] b, int p) {
        // 先读 1~2 字节的 UTF-16 长度，再读 1~2 字节的 UTF-8 字节长度
        int[] r = readLen8(b, p);
        int len16 = r[0];
        p = r[1];
        r = readLen8(b, p);
        int len8 = r[0];
        p = r[1];
        if (len16 == 0 && len8 == 0) {
            return "";
        }
        if (len8 < 0 || p + len8 > b.length) {
            return "";
        }
        return new String(b, p, len8, StandardCharsets.UTF_8);
    }

    /** @return {长度, 新位置} */
    private static int[] readLen8(byte[] b, int p) {
        int v = b[p] & 0xFF;
        if ((v & 0x80) != 0) {
            return new int[]{((v & 0x7F) << 8) | (b[p + 1] & 0xFF), p + 2};
        }
        return new int[]{v, p + 1};
    }

    private static String readUtf16(byte[] b, int p) {
        int len = u16(b, p);
        p += 2;
        if ((len & 0x8000) != 0) {
            len = ((len & 0x7FFF) << 16) | u16(b, p);
            p += 2;
        }
        if (len < 0 || p + len * 2 > b.length) {
            return "";
        }
        return new String(b, p, len * 2, StandardCharsets.UTF_16LE);
    }

    // ------------------------------------------------------------ 工具

    private static int u16(byte[] b, int p) {
        return (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8);
    }

    private static long u32(byte[] b, int p) {
        return (b[p] & 0xFFL) | ((b[p + 1] & 0xFFL) << 8)
                | ((b[p + 2] & 0xFFL) << 16) | ((b[p + 3] & 0xFFL) << 24);
    }

    private static void putU32(byte[] b, int p, int v) {
        b[p] = (byte) (v & 0xFF);
        b[p + 1] = (byte) ((v >>> 8) & 0xFF);
        b[p + 2] = (byte) ((v >>> 16) & 0xFF);
        b[p + 3] = (byte) ((v >>> 24) & 0xFF);
    }

    /** 备用：把 int 写进 4 字节，仅用于测试打印。 */
    static byte[] concat(byte[] a, byte[] b) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(a.length + b.length);
        bos.write(a, 0, a.length);
        bos.write(b, 0, b.length);
        return bos.toByteArray();
    }
}
