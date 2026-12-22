package com.iconpack.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * ColorOS 主题包（.theme）生成器。
 *
 * OPPO / realme 的系统桌面不认第三方的 APK 图标包，只认「主题商店」里的主题包：
 *   xxx.theme（其实就是 zip）
 *     ├── themeInfo.xml                 <OppoSmartPhoneThemeInfo> 主题信息
 *     └── icons                         无扩展名的 zip，里面是：
 *           ├── allApps.xml             <icon name="launcher_包名.png" package="包名"/>
 *           └── res/drawable-xxhdpi/    240x240 的 png，命名与 allApps.xml 对应
 * 依据 OPPO 开放平台《解包添加第三方图标》《编辑器APP图标适配教程》。
 */
public final class ThemePackBuilder {

    /** xxhdpi 图标边长，OPPO 规范是 150–240px，取上限保证清晰。 */
    private static final int ICON_SIZE = 240;

    private ThemePackBuilder() {
    }

    public static File build(Context ctx, List<PackBuilder.Assign> assigns, String themeName,
                             String author, String description, int shape, float radius)
            throws Exception {
        String name = themeName == null ? "" : themeName.trim();
        if (name.isEmpty()) {
            name = "我的图标包";
        }
        String uuid = newUuid();

        // ---- 1. icons 模块：allApps.xml + res/drawable-xxhdpi/*.png ----
        StringBuilder allApps = new StringBuilder(4096);
        allApps.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<apps>\n");
        List<Zip.Item> iconsItems = new ArrayList<>();
        for (PackBuilder.Assign a : assigns) {
            String png = "launcher_" + a.pkg.replace('.', '_') + ".png";
            byte[] data = renderIcon(a, shape, radius);
            if (data == null) {
                continue;
            }
            iconsItems.add(new Zip.Item("res/drawable-xxhdpi/" + png, data, true));
            allApps.append("  <!-- ").append(escape(a.label)).append(" -->\n")
                    .append("  <icon name=\"").append(png).append("\" package=\"")
                    .append(escape(a.pkg)).append("\" />\n");
        }
        allApps.append("</apps>\n");
        iconsItems.add(new Zip.Item("allApps.xml", allApps.toString().getBytes("UTF-8"), false));

        File work = new File(ctx.getCacheDir(), "theme");
        if (!work.exists() && !work.mkdirs()) {
            throw new IOException("无法创建临时目录");
        }
        File iconsFile = new File(work, "icons.bin");
        Zip.write(iconsFile, iconsItems);

        // ---- 2. themeInfo.xml ----
        StringBuilder info = new StringBuilder(1024);
        info.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
                .append("<OppoSmartPhoneThemeInfo>\n")
                .append("  <Author>").append(escape(orDefault(author, "PigBun用户"))).append("</Author>\n")
                .append("  <Summary>").append(escape(name)).append("</Summary>\n")
                .append("  <Description>").append(escape(orDefault(description,
                        "纯图标主题，共 " + assigns.size() + " 个图标"))).append("</Description>\n")
                .append("  <PackageName>").append(uuid).append("</PackageName>\n")
                .append("  <UUID>").append(uuid).append("</UUID>\n")
                .append("  <VersionName>1.0.0</VersionName>\n")
                .append("  <VersionCode>1</VersionCode>\n")
                .append("  <packageInfo>\n")
                .append("    <package name=\"icons\" />\n")
                .append("  </packageInfo>\n")
                .append("</OppoSmartPhoneThemeInfo>\n");

        // ---- 3. 外层：themeInfo.xml + icons（无扩展名的 zip）----
        List<Zip.Item> themeItems = new ArrayList<>();
        themeItems.add(new Zip.Item("themeInfo.xml", info.toString().getBytes("UTF-8"), false));
        themeItems.add(new Zip.Item("icons", readAll(iconsFile), false));

        String safe = name.replaceAll("[\\\\/:*?\"<>|\\s]+", "-");
        File out = new File(work, safe + ".theme");
        if (out.exists() && !out.delete()) {
            throw new IOException("无法覆盖旧主题包");
        }
        Zip.write(out, themeItems);
        return out;
    }

    private static byte[] renderIcon(PackBuilder.Assign a, int shape, float radius) {
        try {
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap src = BitmapFactory.decodeFile(a.image.getAbsolutePath(), opt);
            if (src == null) {
                return null;
            }
            Bitmap icon = IconRenderer.render(src, ICON_SIZE, shape, radius,
                    a.scale, a.dx, a.dy, a.rot);
            src.recycle();
            ByteArrayOutputStream bos = new ByteArrayOutputStream(48 * 1024);
            icon.compress(Bitmap.CompressFormat.PNG, 100, bos);
            icon.recycle();
            return bos.toByteArray();
        } catch (Throwable t) {
            return null;
        }
    }

    private static byte[] readAll(File f) throws IOException {
        java.io.FileInputStream fis = new java.io.FileInputStream(f);
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream((int) f.length());
            byte[] buf = new byte[16384];
            int n;
            while ((n = fis.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            return bos.toByteArray();
        } finally {
            fis.close();
        }
    }

    /** ColorOS 要求 UUID 与 PackageName 一致，32 位十六进制。 */
    private static String newUuid() {
        Random r = new Random(System.currentTimeMillis() ^ System.nanoTime());
        StringBuilder sb = new StringBuilder(32);
        for (int i = 0; i < 32; i++) {
            sb.append(Character.toUpperCase(Character.forDigit(r.nextInt(16), 16)));
        }
        return sb.toString();
    }

    private static String orDefault(String s, String def) {
        if (s == null || s.trim().isEmpty()) {
            return def;
        }
        return s.trim();
    }

    private static String escape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    static String sizeText(File f) {
        return String.format(Locale.US, "%d KB", Math.max(1, f.length() / 1024));
    }

    /** 便于自检：返回 icons 模块里 allApps.xml 的字节数（不对外使用）。 */
    static int debugSize(File f) {
        return (int) f.length();
    }

    static void touch(File f) throws IOException {
        FileOutputStream fos = new FileOutputStream(f, true);
        fos.close();
    }
}
