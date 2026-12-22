package com.iconpack.studio;

import java.io.UnsupportedEncodingException;

/**
 * 在 resources.arsc 中把图标包的显示名（App 名称）原位替换成用户输入的名字。
 *
 * 模板里预留了「我的图标包 + 45 个下划线」共 60 字节的占位串，且 UTF-16 长度与
 * UTF-8 长度都以单字节编码。生成时把 60 字节整体覆盖为「新名字 + 空格补齐」，
 * 同时改写 UTF-16 长度字段，所有偏移量不变，因此不会破坏资源表结构。
 */
public final class ArscTitle {

    public static final int SLOT_BYTES = 60;
    private static final String PREFIX = "我的图标包";
    private static final String PLACEHOLDER = PREFIX + repeat('_', SLOT_BYTES - utf8Len(PREFIX));

    private ArscTitle() {
    }

    public static String placeholder() {
        return PLACEHOLDER;
    }

    public static byte[] patch(byte[] arsc, String rawName) {
        try {
            byte[] ph = PLACEHOLDER.getBytes("UTF-8");
            int at = indexOf(arsc, ph);
            if (at < 2) {
                return arsc; // 找不到占位串，保持模板默认名字
            }
            if ((arsc[at - 1] & 0xFF) != SLOT_BYTES) {
                return arsc; // 结构不符合预期，放弃替换
            }
            int u16Len = arsc[at - 2] & 0xFF;
            if (u16Len >= 0x80) {
                return arsc;
            }

            String name = sanitize(rawName);
            byte[] nameBytes = name.getBytes("UTF-8");
            if (nameBytes.length > SLOT_BYTES) {
                // 按字符边界截断到 60 字节以内
                StringBuilder sb = new StringBuilder();
                int bytes = 0;
                for (int i = 0; i < name.length(); ) {
                    int cp = name.codePointAt(i);
                    int len = new String(Character.toChars(cp)).getBytes("UTF-8").length;
                    if (bytes + len > SLOT_BYTES) {
                        break;
                    }
                    sb.appendCodePoint(cp);
                    bytes += len;
                    i += Character.charCount(cp);
                }
                name = sb.toString();
                nameBytes = name.getBytes("UTF-8");
            }
            int padBytes = SLOT_BYTES - nameBytes.length;

            System.arraycopy(nameBytes, 0, arsc, at, nameBytes.length);
            // 关键：剩余槽位必须填 0，不能填空格。
            // 以前用空格补满 60 字节，桌面会把尾部空格算进文本宽度，导致名字整体左移、
            // 只剩最后一个字露出来（例如只看到半个「包」字）。
            for (int i = 0; i < padBytes; i++) {
                arsc[at + nameBytes.length + i] = 0;
            }

            int newU16 = name.length();
            arsc[at - 2] = (byte) newU16;
            arsc[at - 1] = (byte) SLOT_BYTES;
            return arsc;
        } catch (Exception e) {
            return arsc;
        }
    }

    private static String sanitize(String s) {
        if (s == null) {
            return "";
        }
        String t = s.trim().replace('\n', ' ').replace('\r', ' ');
        if (t.isEmpty()) {
            return "";
        }
        return t;
    }

    private static int utf8Len(String s) {
        try {
            return s.getBytes("UTF-8").length;
        } catch (UnsupportedEncodingException e) {
            return s.length() * 3;
        }
    }

    private static String repeat(char c, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(c);
        }
        return sb.toString();
    }

    private static int indexOf(byte[] hay, byte[] needle) {
        outer:
        for (int i = 0; i <= hay.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (hay[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }
}
