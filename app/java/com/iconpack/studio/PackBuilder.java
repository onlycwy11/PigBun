package com.iconpack.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import com.android.apksig.ApkSigner;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 图标包 APK 生成器：
 * 读取内置模板 APK → 填入 192px 图标 → 重写 appfilter/appmap → 改写包名 →
 * 重新打包（保证 resources.arsc 未压缩且 4 字节对齐）→ v1+v2 重新签名。
 */
public final class PackBuilder {

    public interface Progress {
        void onProgress(int percent, String message);
    }

    public static final class Assign {
        public final String pkg;
        public final String cls;
        public final String label;
        public final File image;
        public float scale = 1f;
        public float dx = 0f;
        public float dy = 0f;
        public float rot = 0f;

        public Assign(String pkg, String cls, String label, File image) {
            this.pkg = pkg;
            this.cls = cls;
            this.label = label;
            this.image = image;
        }
    }

    private static final Pattern SLOT = Pattern.compile("^res/drawable-[^/]+/ic_(\\d{3})\\.png$");
    private static final char[] KS_PASS = "iconpack".toCharArray();

    private PackBuilder() {
    }

    public static File build(Context ctx, List<Assign> assigns, String packName, int shape,
                             Progress cb) throws Exception {
        return build(ctx, assigns, packName, shape, IconRenderer.DEFAULT_RADIUS, null, "", "", cb);
    }

    public static File build(Context ctx, List<Assign> assigns, String packName, int shape,
                             float radius, Progress cb) throws Exception {
        return build(ctx, assigns, packName, shape, radius, null, "", "", cb);
    }

    /**
     * @param iconFile    自定义包图标（可选），会替换模板里的 icon.png
     * @param author      作者（可选），写进包内 assets/pack_info.txt，安装页里能看到
     * @param description 备注（可选），同上
     */
    public static File build(Context ctx, List<Assign> assigns, String packName, int shape,
                             float radius, File iconFile, String author, String description,
                             Progress cb) throws Exception {
        File work = new File(ctx.getCacheDir(), "pack");
        if (!work.exists() && !work.mkdirs()) {
            throw new IOException("无法创建临时目录");
        }
        File unsigned = new File(work, "unsigned.apk");
        File signed = new File(work, "icon-pack.apk");
        if (signed.exists() && !signed.delete()) {
            throw new IOException("无法覆盖旧文件");
        }

        if (cb != null) {
            cb.onProgress(4, "读取图标包模板…");
        }
        // 每次生成换一个包名（长度和模板一致，原地改写；见 PackagePatcher 里的说明）
        String generatedPkg = PackagePatcher.uniquePackage();
        List<Zip.Item> items = readTemplate(ctx);
        List<Integer> slots = findSlots(items);
        if (assigns.size() > slots.size()) {
            throw new IOException("一次最多生成 " + slots.size() + " 个图标");
        }

        StringBuilder filter = new StringBuilder(4096);
        filter.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n");
        // 顺序照着真实图标包来：scale 放最前面，桌面会先读它再读条目
        filter.append("<scale factor=\"1.0\"/>\n");
        filter.append("<iconback img1=\"iconback\"/>\n");
        filter.append("<iconback img2=\"iconback\"/>\n");
        filter.append("<iconback img3=\"iconback\"/>\n");
        filter.append("<iconmask img1=\"iconmask\"/>\n");
        filter.append("<iconupon img1=\"iconupon\"/>\n");
        StringBuilder appmap = new StringBuilder(4096);
        appmap.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<appmap>\n");
        StringBuilder iconList = new StringBuilder(1024);

        // 桌面认的是 res/xml 里那份「已编译」的 XML，这里攒好再交给 Axml 写成二进制
        List<String[]> entries = new ArrayList<>(assigns.size());
        List<String[]> drawables = new ArrayList<>(assigns.size());

        int total = assigns.size();
        for (int i = 0; i < total; i++) {
            Assign a = assigns.get(i);
            String slotName = String.format(java.util.Locale.US, "ic_%03d", i);
            byte[] png = renderIcon(a, shape, radius);
            if (png != null) {
                int idx = indexOfName(items, slots.get(i));
                if (idx >= 0) {
                    items.set(idx, new Zip.Item(items.get(idx).name, png, false));
                }
            }
            String component = "ComponentInfo{" + a.pkg + '/' + a.cls + "}";
            filter.append("<item component=\"").append(component)
                    .append("\" drawable=\"").append(slotName).append("\"/>\n");
            // 裸 pkg/cls 再写一条：ColorOS 等按 indexOf('/') 切包名的实现靠这条命中
            filter.append("<item component=\"").append(a.pkg).append('/').append(a.cls)
                    .append("\" drawable=\"").append(slotName).append("\"/>\n");
            entries.add(new String[]{component, slotName, a.pkg, a.cls});
            drawables.add(new String[]{slotName, a.label == null ? "" : a.label.trim()});
            appmap.append("<item name=\"").append(escape(a.label)).append("\" package=\"")
                    .append(a.pkg).append("\" class=\"").append(a.cls)
                    .append("\" drawable=\"").append(slotName).append("\"/>\n");
            // 给人看的清单：装完点开图标包能看到「包里有哪些 App」
            iconList.append(a.label == null ? "" : a.label.trim())
                    .append('\t').append(a.pkg).append('\n');
            if (cb != null) {
                cb.onProgress(6 + (int) (72.0 * (i + 1) / Math.max(1, total)),
                        "正在生成第 " + (i + 1) + "/" + total + " 个图标…");
            }
        }
        filter.append("</resources>\n");
        appmap.append("</appmap>\n");

        if (cb != null) {
            cb.onProgress(80, "写入图标包映射…");
        }
        // assets 里的文本版本：给人看、给少数只读 assets 的桌面兜底
        replaceAsset(items, "assets/appfilter.xml", filter.toString().getBytes("UTF-8"));
        replaceAsset(items, "assets/appmap.xml", appmap.toString().getBytes("UTF-8"));
        // res/xml 里的二进制版本：Nova / ADW / ColorOS 这类桌面真正读的就是它
        replaceAsset(items, "res/xml/appfilter.xml", Axml.appfilter(entries));
        replaceAsset(items, "res/xml/drawable.xml", Axml.drawable(drawables, null));

        // 自定义包图标：模板里资源名固定为 res/drawable-nodpi/icon.png，只换字节不改资源表
        if (iconFile != null && iconFile.exists()) {
            byte[] png = renderPackIcon(iconFile);
            if (png != null) {
                int iconIdx = indexOfName(items, "res/drawable-nodpi-v4/icon.png");
                if (iconIdx < 0) {
                    iconIdx = indexOfName(items, "res/drawable-nodpi/icon.png");
                }
                if (iconIdx < 0) {
                    iconIdx = indexOfName(items, "res/drawable-xxxhdpi-v4/icon.png");
                }
                if (iconIdx >= 0) {
                    items.set(iconIdx, new Zip.Item(items.get(iconIdx).name, png, false));
                }
            }
        }

        String safeName = packName == null ? "" : packName.trim();
        if (safeName.isEmpty()) {
            safeName = "我的图标包";
        }
        String safeAuthor = author == null ? "" : author.trim();
        String safeDesc = description == null ? "" : description.trim();
        StringBuilder infoBuilder = new StringBuilder();
        infoBuilder.append("name=").append(safeName).append('\n');
        if (!safeAuthor.isEmpty()) {
            infoBuilder.append("author=").append(safeAuthor).append('\n');
        }
        if (!safeDesc.isEmpty()) {
            // 备注允许换行，安装页会原样显示
            infoBuilder.append("description=")
                    .append(safeDesc.replace("\r\n", " ").replace('\n', ' ')).append('\n');
        }
        infoBuilder.append("icons=").append(total).append('\n')
                .append("shape=").append(shape).append('\n')
                .append("pkg=").append(generatedPkg).append('\n')
                .append("generator=PigBun\n");
        replaceAsset(items, "assets/pack_info.txt", infoBuilder.toString().getBytes("UTF-8"));
        replaceAsset(items, "assets/icons.txt", iconList.toString().getBytes("UTF-8"));

        // 改写资源表中的 App 显示名（一定要改：模板占位串带下划线，不改就会显示异常）
        // 同时把 arsc 里的包名也换成新的，避免「清单包名」和「资源表包名」对不上
        int arscIdx = indexOfName(items, "resources.arsc");
        if (arscIdx >= 0) {
            Zip.Item arsc = items.get(arscIdx);
            byte[] patched = ArscTitle.patch(arsc.data.clone(), safeName);
            patched = PackagePatcher.patchArsc(patched, generatedPkg);
            items.set(arscIdx, new Zip.Item(arsc.name, patched, true));
        }

        // 每次生成换包名 + 换 versionCode：ColorOS 按「包名 + versionCode」缓存解析结果，
        // 模板这两样都是固定值，第一次解析失败（比如旧版本包内没有 res/xml）的结论会被一直复用，
        // 表现就是「图标包能选中，但里面一个图标都匹配不到」。两个键一起变，桌面必然重新解析。
        // 顺带的好处：包名不同，手机上可以同时装好几个生成的图标包。
        int manifestIdx = indexOfName(items, "AndroidManifest.xml");
        if (manifestIdx >= 0) {
            Zip.Item mf = items.get(manifestIdx);
            int vc = (int) Math.min(2099999999L, System.currentTimeMillis() / 1000L);
            byte[] newManifest = PackagePatcher.patchManifest(mf.data.clone(), generatedPkg);
            newManifest = ManifestPatcher.withVersionCode(newManifest, vc);
            items.set(manifestIdx, new Zip.Item(mf.name, newManifest, false));
        }

        if (cb != null) {
            cb.onProgress(84, "重新打包 APK…");
        }
        Zip.write(unsigned, items);

        if (cb != null) {
            cb.onProgress(90, "签名（v1 + v2）…");
        }
        sign(ctx, unsigned, signed);
        if (!unsigned.delete()) {
            unsigned.deleteOnExit();
        }

        if (cb != null) {
            cb.onProgress(100, "完成");
        }
        return signed;
    }

    /** 包图标：居中裁成正方形再缩到 192px，避免非方图被拉伸。 */
    public static byte[] renderPackIcon(File iconFile) {
        if (iconFile == null || !iconFile.exists()) {
            return null;
        }
        try {
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap src = BitmapFactory.decodeFile(iconFile.getAbsolutePath(), opt);
            if (src == null) {
                return null;
            }
            int side = Math.min(src.getWidth(), src.getHeight());
            int x = (src.getWidth() - side) / 2;
            int y = (src.getHeight() - side) / 2;
            Bitmap square = Bitmap.createBitmap(src, x, y, side, side);
            if (square != src) {
                src.recycle();
            }
            Bitmap scaled = Bitmap.createScaledBitmap(square, 192, 192, true);
            if (scaled != square) {
                square.recycle();
            }
            ByteArrayOutputStream bos = new ByteArrayOutputStream(64 * 1024);
            scaled.compress(Bitmap.CompressFormat.PNG, 100, bos);
            scaled.recycle();
            return bos.toByteArray();
        } catch (Throwable t) {
            return null;
        }
    }

    private static byte[] renderIcon(Assign a, int shape, float radius) {
        try {
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap src = BitmapFactory.decodeFile(a.image.getAbsolutePath(), opt);
            if (src == null) {
                return null;
            }
            Bitmap icon = IconRenderer.render(src, IconRenderer.ICON_SIZE, shape, radius,
                    a.scale, a.dx, a.dy, a.rot);
            src.recycle();
            ByteArrayOutputStream bos = new ByteArrayOutputStream(32 * 1024);
            icon.compress(Bitmap.CompressFormat.PNG, 100, bos);
            icon.recycle();
            return bos.toByteArray();
        } catch (Throwable t) {
            return null;
        }
    }

    private static List<Zip.Item> readTemplate(Context ctx) throws IOException {
        ZipInputStream zis = new ZipInputStream(ctx.getAssets().open("iconpack_template.apk"));
        List<Zip.Item> items = new ArrayList<>();
        byte[] buffer = new byte[16384];
        try {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                int n;
                while ((n = zis.read(buffer)) > 0) {
                    bos.write(buffer, 0, n);
                }
                String name = e.getName();
                boolean store = "resources.arsc".equals(name);
                items.add(new Zip.Item(name, bos.toByteArray(), store));
            }
        } finally {
            zis.close();
        }
        return items;
    }

    private static List<Integer> findSlots(final List<Zip.Item> items) {
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            if (SLOT.matcher(items.get(i).name).matches()) {
                slots.add(i);
            }
        }
        Collections.sort(slots, new java.util.Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                return num(items.get(a).name) - num(items.get(b).name);
            }
        });
        return slots;
    }

    private static int num(String name) {
        Matcher m = SLOT.matcher(name);
        return m.matches() ? Integer.parseInt(m.group(1)) : -1;
    }

    private static int indexOfName(List<Zip.Item> items, int idx) {
        return idx;
    }

    private static int indexOfName(List<Zip.Item> items, String name) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).name.equals(name)) {
                return i;
            }
        }
        return -1;
    }

    private static void replaceAsset(List<Zip.Item> items, String name, byte[] data) {
        int idx = indexOfName(items, name);
        if (idx >= 0) {
            items.set(idx, new Zip.Item(name, data, false));
        } else {
            items.add(new Zip.Item(name, data, false));
        }
    }

    private static String escape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static byte[] asset(Context ctx, String name) throws IOException {
        InputStream is = ctx.getAssets().open(name);
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            return bos.toByteArray();
        } finally {
            is.close();
        }
    }

    private static void sign(Context ctx, File in, File out) throws Exception {
        // 不用 KeyStore("PKCS12")：安卓的 BC provider 解析 PKCS12 的 MAC 时会抛
        // InvalidKeyException(PKCS12Key 不受支持)，改为直接读 PKCS#8 私钥 + X.509 证书。
        PrivateKey key = KeyFactory.getInstance("RSA")
                .generatePrivate(new PKCS8EncodedKeySpec(asset(ctx, "signing_key.der")));
        X509Certificate cert = (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new java.io.ByteArrayInputStream(asset(ctx, "signing_cert.der")));
        ApkSigner.SignerConfig config = new ApkSigner.SignerConfig.Builder("iconpack", key,
                Collections.singletonList(cert)).build();
        ApkSigner signer = new ApkSigner.Builder(Collections.singletonList(config))
                .setInputApk(in)
                .setOutputApk(out)
                .setV1SigningEnabled(true)
                .setV2SigningEnabled(true)
                .setMinSdkVersion(24)
                .setCreatedBy("PigBun")
                .build();
        signer.sign();
    }
}
