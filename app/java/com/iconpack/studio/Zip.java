package com.iconpack.studio;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

/**
 * 手写 ZIP 写入器。之所以不用 ZipOutputStream：Android 11+ 要求
 * resources.arsc 必须「不压缩 + 4 字节对齐」，需要自己控制 local header 的对齐填充。
 */
public final class Zip {

    public static final class Item {
        public final String name;
        public final byte[] data;
        public final boolean store;

        public Item(String name, byte[] data, boolean store) {
            this.name = name;
            this.data = data;
            this.store = store;
        }
    }

    private static final int LOCAL_SIG = 0x04034b50;
    private static final int CD_SIG = 0x02014b50;
    private static final int EOCD_SIG = 0x06054b50;

    private Zip() {
    }

    public static void write(File out, List<Item> items) throws IOException {
        int n = items.size();
        long[] offsets = new long[n];
        long[] crcs = new long[n];
        long[] compressedSizes = new long[n];
        long[] sizes = new long[n];
        int[] methods = new int[n];
        byte[][] names = new byte[n][];
        int[] flags = new int[n];
        int[] extraLens = new int[n];

        BufferedOutputStream bos = new BufferedOutputStream(new FileOutputStream(out), 1 << 16);
        long pos = 0;
        try {
            for (int i = 0; i < n; i++) {
                Item it = items.get(i);
                byte[] nameBytes = it.name.getBytes("UTF-8");
                names[i] = nameBytes;
                // 名字里有非 ASCII 就必须置 EFS 标志位，否则 Windows 解压时按本地代码页解码，中文名全乱码
                flags[i] = asciiOnly(nameBytes) ? 0 : 0x0800;
                sizes[i] = it.data.length;

                CRC32 crc = new CRC32();
                crc.update(it.data);
                crcs[i] = crc.getValue();

                byte[] payload;
                int method;
                if (it.store) {
                    method = 0;
                    payload = it.data;
                } else {
                    method = 8;
                    payload = deflate(it.data);
                }
                methods[i] = method;
                compressedSizes[i] = payload.length;

                int extraLen = 0;
                if (it.store) {
                    int mod = (int) ((pos + 30 + nameBytes.length) % 4);
                    int need = (4 - mod) % 4;
                    if (need > 0) {
                        extraLen = need + 4; // 补齐到 4 字节，且至少容纳 4 字节 extra 头
                    }
                }
                extraLens[i] = extraLen;
                offsets[i] = pos;

                // local file header
                writeInt(bos, LOCAL_SIG);
                writeShort(bos, 20);
                writeShort(bos, flags[i]);
                writeShort(bos, method);
                writeShort(bos, 0);
                writeShort(bos, 0x21);
                writeInt(bos, (int) crcs[i]);
                writeInt(bos, (int) compressedSizes[i]);
                writeInt(bos, (int) sizes[i]);
                writeShort(bos, nameBytes.length);
                writeShort(bos, extraLen);
                bos.write(nameBytes);
                if (extraLen > 0) {
                    writeShort(bos, 0xD935);
                    writeShort(bos, extraLen - 4);
                    for (int k = 0; k < extraLen - 4; k++) {
                        bos.write(0);
                    }
                }
                bos.write(payload);

                pos += 30 + nameBytes.length + extraLen + payload.length;
            }

            long cdStart = pos;
            for (int i = 0; i < n; i++) {
                writeInt(bos, CD_SIG);
                writeShort(bos, 20);
                writeShort(bos, 20);
                writeShort(bos, flags[i]);
                writeShort(bos, methods[i]);
                writeShort(bos, 0);
                writeShort(bos, 0x21);
                writeInt(bos, (int) crcs[i]);
                writeInt(bos, (int) compressedSizes[i]);
                writeInt(bos, (int) sizes[i]);
                writeShort(bos, names[i].length);
                writeShort(bos, 0);
                writeShort(bos, 0);
                writeShort(bos, 0);
                writeShort(bos, 0);
                writeInt(bos, 0);
                writeInt(bos, (int) offsets[i]);
                bos.write(names[i]);
                pos += 46 + names[i].length;
            }
            long cdSize = pos - cdStart;

            writeInt(bos, EOCD_SIG);
            writeShort(bos, 0);
            writeShort(bos, 0);
            writeShort(bos, n);
            writeShort(bos, n);
            writeInt(bos, (int) cdSize);
            writeInt(bos, (int) cdStart);
            writeShort(bos, 0);
            bos.flush();
        } finally {
            bos.close();
        }
    }

    private static byte[] deflate(byte[] in) {
        Deflater d = new Deflater(Deflater.BEST_COMPRESSION, true);
        try {
            d.setInput(in);
            d.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, in.length / 2));
            byte[] buf = new byte[8192];
            while (!d.finished()) {
                int len = d.deflate(buf);
                if (len > 0) {
                    out.write(buf, 0, len);
                }
            }
            return out.toByteArray();
        } finally {
            d.end();
        }
    }

    private static boolean asciiOnly(byte[] name) {
        for (byte b : name) {
            if ((b & 0xFF) > 0x7F) {
                return false;
            }
        }
        return true;
    }

    private static void writeShort(BufferedOutputStream out, int v) throws IOException {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
    }

    private static void writeInt(BufferedOutputStream out, int v) throws IOException {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
        out.write((v >>> 16) & 0xFF);
        out.write((v >>> 24) & 0xFF);
    }
}
