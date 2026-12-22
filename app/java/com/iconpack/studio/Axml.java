package com.iconpack.studio;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 生成 Android 二进制 XML（AXML）。
 *
 * <p>为什么需要它：桌面（Nova、ADW、ColorOS 等）读图标包时走的是 {@code Resources.getXml()}，
 * 也就是读 {@code res/xml/appfilter.xml} 里那份「已编译」的二进制 XML，而不是 assets 里的文本。
 * 我们的映射是运行时才知道的，没法用 aapt2 预编译，所以在这里手写容器格式。
 *
 * <p>只实现够用的一小部分：没有命名空间、属性值都是字符串、没有样式表。
 */
public final class Axml {

    private static final int RES_XML_TYPE = 0x0003;
    private static final int RES_STRING_POOL_TYPE = 0x0001;
    private static final int RES_XML_START_ELEMENT_TYPE = 0x0102;
    private static final int RES_XML_END_ELEMENT_TYPE = 0x0103;

    private static final int NO_ENTRY = -1;
    private static final int TYPE_STRING = 0x03;

    private Axml() {
    }

    /** 一个子节点：标签名 + 属性表。 */
    private static final class Child {
        final String tag;
        final Map<String, String> attrs;

        Child(String tag, Map<String, String> attrs) {
            this.tag = tag;
            this.attrs = attrs;
        }
    }

    private static Map<String, String> attrs(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put(kv[i], kv[i + 1]);
        }
        return m;
    }

    /**
     * appfilter.xml：component → drawable。
     *
     * <p>为了兼容不同桌面的解析习惯，同一个 drawable 会同时写两条：
     * 一条是 ADW / Nova 的标准写法 {@code ComponentInfo{pkg/cls}}，
     * 一条是裸的 {@code pkg/cls}（ColorOS、部分国产桌面按 indexOf('/') 直接切包名）。
     * 两条指向同一个图标，解析器按哪套规则匹配都能命中，不会互相干扰。
     */
    public static byte[] appfilter(List<String[]> entries) {
        List<Child> children = new ArrayList<>(entries.size() + 4);

        // 未适配 App 的缩放 / 底板 / 蒙版 / 遮罩（顺序照真实图标包：scale 在最前）
        children.add(new Child("scale", attrs("factor", "1.0")));
        children.add(new Child("iconback", attrs("img1", "iconback", "img2", "iconback", "img3", "iconback")));
        children.add(new Child("iconmask", attrs("img1", "iconmask")));
        children.add(new Child("iconupon", attrs("img1", "iconupon")));

        for (String[] e : entries) {
            // e = {component, drawable, pkg, cls}
            children.add(new Child("item", attrs("component", e[0], "drawable", e[1])));
            String bare = e[2] + "/" + e[3];
            if (!bare.equals(e[0])) {
                children.add(new Child("item", attrs("component", bare, "drawable", e[1])));
            }
        }
        return build("resources", children);
    }

    /** drawable.xml：包里可用的图标列表，带 App 名字，供桌面「手动选图标」页展示。 */
    public static byte[] drawable(List<String[]> items, String categoryTitle) {
        List<Child> children = new ArrayList<>(items.size() + 1);
        if (categoryTitle != null && !categoryTitle.isEmpty()) {
            children.add(new Child("category", attrs("title", categoryTitle)));
        }
        for (String[] it : items) {
            // it = {drawable, name}
            if (it.length > 1 && it[1] != null && !it[1].isEmpty()) {
                children.add(new Child("item", attrs("drawable", it[0], "name", it[1])));
            } else {
                children.add(new Child("item", attrs("drawable", it[0])));
            }
        }
        return build("resources", children);
    }

    /** 兼容老签名。 */
    public static byte[] drawable(List<String> names) {
        List<String[]> items = new ArrayList<>(names.size());
        for (String n : names) {
            items.add(new String[]{n, ""});
        }
        return drawable(items, null);
    }

    private static byte[] build(String root, List<Child> children) {
        // 先把所有字符串收进池子：根节点名、子节点名、所有属性名与属性值
        List<String> pool = new ArrayList<>();
        int rootIdx = indexOf(pool, root);
        List<Integer> childIdx = new ArrayList<>(children.size());
        List<int[]> childAttrNames = new ArrayList<>(children.size());
        List<int[]> childAttrValues = new ArrayList<>(children.size());
        for (Child c : children) {
            childIdx.add(indexOf(pool, c.tag));
            int[] names = new int[c.attrs.size()];
            int[] values = new int[c.attrs.size()];
            int i = 0;
            for (Map.Entry<String, String> en : c.attrs.entrySet()) {
                names[i] = indexOf(pool, en.getKey());
                values[i] = indexOf(pool, en.getValue());
                i++;
            }
            childAttrNames.add(names);
            childAttrValues.add(values);
        }

        ByteArrayOutputStream body = new ByteArrayOutputStream(32 * 1024);
        writeChunk(body, stringPool(pool));
        writeChunk(body, startElement(rootIdx, null, null));
        for (int i = 0; i < children.size(); i++) {
            writeChunk(body, startElement(childIdx.get(i), childAttrNames.get(i), childAttrValues.get(i)));
            writeChunk(body, endElement(childIdx.get(i)));
        }
        writeChunk(body, endElement(rootIdx));

        byte[] payload = body.toByteArray();
        ByteArrayOutputStream out = new ByteArrayOutputStream(payload.length + 8);
        writeU16(out, RES_XML_TYPE);
        writeU16(out, 8);
        writeU32(out, payload.length + 8);
        out.write(payload, 0, payload.length);
        return out.toByteArray();
    }

    // ------------------------------------------------------------ 字符串池

    private static byte[] stringPool(List<String> strings) {
        byte[] data = stringData(strings);
        int count = strings.size();
        int headerSize = 28;
        int size = headerSize + 4 * count + data.length;

        ByteArrayOutputStream out = new ByteArrayOutputStream(size);
        writeU16(out, RES_STRING_POOL_TYPE);
        writeU16(out, headerSize);
        writeU32(out, size);
        writeU32(out, count);          // stringCount
        writeU32(out, 0);              // styleCount
        writeU32(out, 0);              // flags：0 = UTF-16
        writeU32(out, headerSize + 4 * count);  // stringsStart
        writeU32(out, 0);              // stylesStart

        int offset = 0;
        for (String s : strings) {
            writeU32(out, offset);
            offset += 2 + s.length() * 2 + 2;
        }
        out.write(data, 0, data.length);
        return out.toByteArray();
    }

    private static byte[] stringData(List<String> strings) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(1024);
        for (String s : strings) {
            int len = s.length();
            if (len > 0x7FFF) {
                writeU16(out, 0x8000 | (len >> 16));
                writeU16(out, len & 0xFFFF);
            } else {
                writeU16(out, len);
            }
            byte[] utf16 = s.getBytes(StandardCharsets.UTF_16LE);
            out.write(utf16, 0, utf16.length);
            writeU16(out, 0);
        }
        // 字符串区必须 4 字节对齐
        while (out.size() % 4 != 0) {
            out.write(0);
        }
        return out.toByteArray();
    }

    // ------------------------------------------------------------ 节点

    private static byte[] startElement(int name, int[] attrNames, int[] attrValues) {
        int attrCount = attrNames == null ? 0 : attrNames.length;
        int size = 16 + 20 + 20 * attrCount;
        ByteArrayOutputStream out = new ByteArrayOutputStream(size);
        writeU16(out, RES_XML_START_ELEMENT_TYPE);
        writeU16(out, 16);
        writeU32(out, size);
        writeU32(out, 1);          // lineNumber：给个正常值，别留 0xFFFFFFFF
        writeU32(out, NO_ENTRY);   // comment
        writeU32(out, NO_ENTRY);   // ns：无命名空间
        writeU32(out, name);
        writeU16(out, 20);         // attributeStart
        writeU16(out, 20);         // attributeSize
        writeU16(out, attrCount);
        writeU16(out, 0);          // idIndex
        writeU16(out, 0);          // classIndex
        writeU16(out, 0);          // styleIndex
        for (int i = 0; i < attrCount; i++) {
            writeU32(out, NO_ENTRY);        // attr ns
            writeU32(out, attrNames[i]);
            writeU32(out, attrValues[i]);   // rawValue
            writeU16(out, 8);               // Res_value.size
            out.write(0);                   // res0
            out.write(TYPE_STRING);         // dataType
            writeU32(out, attrValues[i]);   // data：字符串池下标
        }
        return out.toByteArray();
    }

    private static byte[] endElement(int name) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(24);
        writeU16(out, RES_XML_END_ELEMENT_TYPE);
        writeU16(out, 16);
        writeU32(out, 24);
        writeU32(out, 1);
        writeU32(out, NO_ENTRY);
        writeU32(out, NO_ENTRY);
        writeU32(out, name);
        return out.toByteArray();
    }

    // ------------------------------------------------------------ 工具

    private static int indexOf(List<String> pool, String s) {
        int i = pool.indexOf(s);
        if (i >= 0) {
            return i;
        }
        pool.add(s);
        return pool.size() - 1;
    }

    private static void writeU16(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
    }

    private static void writeU32(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
        out.write((v >>> 16) & 0xFF);
        out.write((v >>> 24) & 0xFF);
    }

    private static void writeChunk(ByteArrayOutputStream out, byte[] chunk) {
        out.write(chunk, 0, chunk.length);
    }
}
