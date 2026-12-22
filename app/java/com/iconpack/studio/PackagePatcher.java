package com.iconpack.studio;

import java.nio.charset.StandardCharsets;

/**
 * 把模板包里的固定包名换成「每次生成都不一样」的包名。
 *
 * <p>为什么非改不可：ColorOS 桌面把「解析过的图标包」按<b>包名 + versionCode</b> 记在桌面的数据库里。
 * 模板的包名固定是 {@code com.iconpack.studio.generated}，只要第一次解析是空的（比如旧版本
 * 包内根本没有 res/xml），后面即使包内容修好了，桌面拿到的仍是那份旧的空映射——
 * 表现就是「图标包能选中，但里面的图标一个都不认」。
 *
 * <p>versionCode 每次变（见 {@link ManifestPatcher}）只是半个办法：有的桌面实现只认包名。
 * 所以这里连包名一起换，两个键都变，桌面必然重新解析。
 * 顺带解决了「所有生成的包包名相同，手机上只能装一个」的限制。
 *
 * <p>实现要点：新包名和旧包名<b>字符数、字节数完全一致</b>（都是 29 个 ASCII 字符），
 * 于是可以直接在字符串池里原地覆写，不用重排任何 offset。
 * resources.arsc 里的包名是定长 char16[128] 字段，同样原地覆盖。
 */
public final class PackagePatcher {

    /** 模板里的固定包名，长度 29（改包名时必须保持同长度）。 */
    public static final String TEMPLATE_PACKAGE = "com.iconpack.studio.generated";

    private static final int RES_STRING_POOL_TYPE = 0x0001;
    private static final int RES_TABLE_TYPE = 0x0002;
    private static final int RES_TABLE_PACKAGE_TYPE = 0x0200;

    private PackagePatcher() {
    }

    /**
     * 生成一个新的、长度与模板包名一致的唯一包名。
     *
     * <p>形如 {@code com.iconpack.studio.p3f9k2m7x}（前缀 20 字符 + 'p' + 8 位 36 进制时间戳 = 29）。
     */
    public static String uniquePackage() {
        String tail = Long.toString(System.currentTimeMillis(), 36).toLowerCase(java.util.Locale.US);
        if (tail.length() > 8) {
            tail = tail.substring(tail.length() - 8);
        }
        StringBuilder sb = new StringBuilder(9);
        sb.append('p');
        for (int i = tail.length(); i < 8; i++) {
            sb.append('q');
        }
        sb.append(tail);
        return "com.iconpack.studio." + sb;
    }

    /** 改 AndroidManifest.xml（二进制 XML）里的包名字符串。 */
    public static byte[] patchManifest(byte[] axml, String newPkg) {
        return patchManifest(axml, TEMPLATE_PACKAGE, newPkg);
    }

    /**
     * 把二进制 XML 字符串池里的 {@code oldPkg} 原地换成 {@code newPkg}。
     *
     * <p>要求两个包名<b>字符数与字节数一致</b>（就地覆盖，不重排 offset）。
     */
    public static byte[] patchManifest(byte[] axml, String oldPkg, String newPkg) {
        if (axml == null || axml.length < 8 || newPkg == null || oldPkg == null
                || newPkg.length() != oldPkg.length()) {
            return axml;
        }
        try {
            byte[] out = axml.clone();
            int offset = 8;
            while (offset + 8 <= out.length) {
                int type = u16(out, offset);
                int headerSize = u16(out, offset + 2);
                int size = (int) u32(out, offset + 4);
                if (size <= 0 || offset + size > out.length) {
                    break;
                }
                if (type == RES_STRING_POOL_TYPE) {
                    replaceInPool(out, offset, headerSize, size, oldPkg, newPkg);
                    return out;
                }
                offset += size;
            }
        } catch (Throwable ignored) {
            // 出错就原样返回，绝不阻断生成
        }
        return axml;
    }

    /** 改 resources.arsc 里 ResTable_package 的包名（定长 char16[128]）。 */
    public static byte[] patchArsc(byte[] arsc, String newPkg) {
        if (arsc == null || arsc.length < 12 || newPkg == null) {
            return arsc;
        }
        try {
            byte[] out = arsc.clone();
            if (u16(out, 0) != RES_TABLE_TYPE) {
                return arsc;
            }
            int offset = u16(out, 2); // 表头长度
            while (offset + 8 <= out.length) {
                int type = u16(out, offset);
                int size = (int) u32(out, offset + 4);
                if (size <= 0 || offset + size > out.length) {
                    break;
                }
                if (type == RES_TABLE_PACKAGE_TYPE) {
                    int nameAt = offset + 12; // header(8) + id(4)
                    byte[] utf16 = newPkg.getBytes(StandardCharsets.UTF_16LE);
                    if (nameAt + 256 > out.length || utf16.length >= 256) {
                        return arsc;
                    }
                    for (int i = 0; i < 256; i++) {
                        out[nameAt + i] = 0;
                    }
                    System.arraycopy(utf16, 0, out, nameAt, utf16.length);
                    return out;
                }
                offset += size;
            }
        } catch (Throwable ignored) {
        }
        return arsc;
    }

    // ------------------------------------------------------------ 字符串池原地替换

    private static void replaceInPool(byte[] b, int start, int headerSize, int size,
                                      String oldPkg, String newPkg) {
        int count = (int) u32(b, start + 8);
        int flags = (int) u32(b, start + 16);
        int stringsStart = (int) u32(b, start + 20);
        boolean utf8 = (flags & 0x100) != 0;
        int offsetsAt = start + headerSize;
        int dataAt = start + stringsStart;
        byte[] raw = utf8 ? newPkg.getBytes(StandardCharsets.UTF_8)
                : newPkg.getBytes(StandardCharsets.UTF_16LE);
        for (int i = 0; i < count; i++) {
            int off = (int) u32(b, offsetsAt + i * 4);
            int p = dataAt + off;
            String s;
            int dataPos;
            if (utf8) {
                int[] r = readLen8(b, p);
                int len16 = r[0];
                p = r[1];
                r = readLen8(b, p);
                int len8 = r[0];
                p = r[1];
                if (len8 < 0 || p + len8 > b.length) {
                    continue;
                }
                s = new String(b, p, len8, StandardCharsets.UTF_8);
                dataPos = p;
                if (!oldPkg.equals(s) || len16 != newPkg.length()
                        || len8 != raw.length) {
                    continue;
                }
            } else {
                int len = u16(b, p);
                int hdr = 2;
                if ((len & 0x8000) != 0) {
                    len = ((len & 0x7FFF) << 16) | u16(b, p + 2);
                    hdr = 4;
                }
                dataPos = p + hdr;
                if (len != newPkg.length() || dataPos + len * 2 > b.length) {
                    continue;
                }
                s = new String(b, dataPos, len * 2, StandardCharsets.UTF_16LE);
                if (!oldPkg.equals(s)) {
                    continue;
                }
            }
            System.arraycopy(raw, 0, b, dataPos, raw.length);
        }
    }

    // ------------------------------------------------------------ 工具

    private static int[] readLen8(byte[] b, int p) {
        int v = b[p] & 0xFF;
        if ((v & 0x80) != 0) {
            return new int[]{((v & 0x7F) << 8) | (b[p + 1] & 0xFF), p + 2};
        }
        return new int[]{v, p + 1};
    }

    private static int u16(byte[] b, int p) {
        return (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8);
    }

    private static long u32(byte[] b, int p) {
        return (b[p] & 0xFFL) | ((b[p + 1] & 0xFFL) << 8)
                | ((b[p + 2] & 0xFFL) << 16) | ((b[p + 3] & 0xFFL) << 24);
    }
}
