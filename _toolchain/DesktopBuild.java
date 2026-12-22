import com.android.apksig.ApkSigner;
import com.iconpack.studio.ArscTitle;
import com.iconpack.studio.Zip;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.*;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.imageio.ImageIO;

/**
 * 桌面端验证程序：用与 App 完全相同的 Zip / ArscTitle / 打包流程，
 * 生成一个真实的图标包 APK，用于 apksigner / aapt2 校验。
 */
public class DesktopBuild {

    static final Pattern SLOT = Pattern.compile("^res/drawable-[^/]+/ic_(\\d{3})\\.png$");

    public static void main(String[] args) throws Exception {
        File template = new File("app/assets/iconpack_template.apk");
        String packName = args.length > 0 ? args[0] : "我的测试图标包";
        String[][] targets = {
                {"com.tencent.mm", "com.tencent.mm.ui.LauncherUI", "微信"},
                {"com.taobao.taobao", "com.taobao.tao.welcome.Welcome", "淘宝"},
                {"com.ss.android.ugc.aweme", "com.ss.android.ugc.aweme.splash.SplashActivity", "抖音"},
                {"com.tencent.mobileqq", "com.tencent.mobileqq.activity.SplashActivity", "QQ"},
        };

        List<Zip.Item> items = new ArrayList<>();
        ZipInputStream zis = new ZipInputStream(new FileInputStream(template));
        ZipEntry e;
        byte[] buf = new byte[16384];
        while ((e = zis.getNextEntry()) != null) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            int n;
            while ((n = zis.read(buf)) > 0) bos.write(buf, 0, n);
            items.add(new Zip.Item(e.getName(), bos.toByteArray(), "resources.arsc".equals(e.getName())));
        }
        zis.close();

        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            if (SLOT.matcher(items.get(i).name).matches()) slots.add(i);
        }
        System.out.println("模板条目 " + items.size() + " 个，图标槽位 " + slots.size() + " 个");

        StringBuilder filter = new StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n<iconback img1=\"iconback\"/>\n");
        StringBuilder appmap = new StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<appmap>\n");
        Color[] colors = {new Color(0x07C160), new Color(0xFF5000), new Color(0x161823), new Color(0x12B7F5)};

        for (int i = 0; i < targets.length; i++) {
            byte[] png = renderTestIcon(colors[i], targets[i][2]);
            String slot = "ic_" + String.format(Locale.US, "%03d", i);
            int idx = -1;
            for (int k = 0; k < items.size(); k++) {
                if (items.get(k).name.equals(items.get(slots.get(i)).name)) { idx = k; break; }
            }
            items.set(idx, new Zip.Item(items.get(idx).name, png, false));
            filter.append("<item component=\"ComponentInfo{").append(targets[i][0]).append('/')
                    .append(targets[i][1]).append("}\" drawable=\"").append(slot).append("\"/>\n");
            appmap.append("<item name=\"").append(targets[i][2]).append("\" package=\"")
                    .append(targets[i][0]).append("\" class=\"").append(targets[i][1])
                    .append("\" drawable=\"").append(slot).append("\"/>\n");
        }
        filter.append("</resources>\n");
        appmap.append("</appmap>\n");

        replace(items, "assets/appfilter.xml", filter.toString().getBytes("UTF-8"));
        replace(items, "assets/appmap.xml", appmap.toString().getBytes("UTF-8"));
        items.add(new Zip.Item("assets/pack_info.txt",
                ("name=" + packName + "\nicons=" + targets.length + "\n").getBytes("UTF-8"), false));

        int arscIdx = -1;
        for (int i = 0; i < items.size(); i++) if (items.get(i).name.equals("resources.arsc")) arscIdx = i;
        byte[] patched = ArscTitle.patch(items.get(arscIdx).data.clone(), packName);
        boolean changed = !Arrays.equals(patched, items.get(arscIdx).data);
        System.out.println("资源表名称替换: " + (changed ? "成功" : "跳过"));
        items.set(arscIdx, new Zip.Item("resources.arsc", patched, true));

        File unsigned = new File("build/verify/unsigned.apk");
        unsigned.getParentFile().mkdirs();
        Zip.write(unsigned, items);
        System.out.println("未签名 APK: " + unsigned.length() + " 字节");

        KeyStore ks = KeyStore.getInstance("PKCS12");
        FileInputStream fis = new FileInputStream("signing.p12");
        ks.load(fis, "iconpack".toCharArray());
        fis.close();
        String alias = ks.aliases().nextElement();
        PrivateKey key = (PrivateKey) ks.getKey(alias, "iconpack".toCharArray());
        X509Certificate cert = (X509Certificate) ks.getCertificate(alias);

        File signed = new File("build/verify/icon-pack.apk");
        if (signed.exists()) signed.delete();
        ApkSigner.SignerConfig cfg = new ApkSigner.SignerConfig.Builder("iconpack", key,
                Collections.singletonList(cert)).build();
        new ApkSigner.Builder(Collections.singletonList(cfg))
                .setInputApk(unsigned)
                .setOutputApk(signed)
                .setV1SigningEnabled(true)
                .setV2SigningEnabled(true)
                .setMinSdkVersion(24)
                .setCreatedBy("IconPackStudio")
                .build()
                .sign();
        System.out.println("已签名 APK: " + signed.length() + " 字节 -> " + signed.getAbsolutePath());
    }

    static void replace(List<Zip.Item> items, String name, byte[] data) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).name.equals(name)) { items.set(i, new Zip.Item(name, data, false)); return; }
        }
        items.add(new Zip.Item(name, data, false));
    }

    static byte[] renderTestIcon(Color c, String text) throws IOException {
        int size = 192;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setClip(new RoundRectangle2D.Float(0, 0, size, size, size * 0.44f, size * 0.44f));
        g.setColor(c);
        g.fillRect(0, 0, size, size);
        g.setColor(Color.WHITE);
        g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 72));
        int w = g.getFontMetrics().stringWidth(text);
        g.drawString(text, (size - w) / 2, size / 2 + 26);
        g.dispose();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bos);
        return bos.toByteArray();
    }
}
