package com.iconpack.studio;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * 多图标包管理：一个「包」= 一组图片 + 一套配图映射 + 形状/圆角 + 名称/作者/包图标。
 * 数据落盘：
 *   files/packs/<id>/          包目录（images/ 存该包的图片，icon.png 存包图标）
 *   prefs["packs"]             JSON 数组，保存所有包的元信息
 *   prefs["current_pack"]      当前选中的包 id
 *   prefs["assign_<id>"]       该包的配图映射（每行 pkg\timageId\tscale\tdx\tdy\trot）
 */
public final class PackManager {

    public static final class Pack {
        public String id;
        public String name;
        public String author = "";
        /** 备注：会写进图标包，装包的人能看到。 */
        public String note = "";
        public String iconPath = "";
        public int shape = IconRenderer.SHAPE_ROUND;
        public float radius = IconRenderer.DEFAULT_RADIUS;
        /** 相对 files/ 的图片目录名；旧版本遗留的图片目录是 imported */
        public String imageDir = "";
        /** 未配图 App 的通用兜底图（绝对路径，存在包目录下） */
        public String fallbackPath = "";
        public boolean fallbackOn = false;
        public long updated;

        public String assignKey() {
            return "assign_" + id;
        }
    }

    private final Context ctx;
    private final SharedPreferences prefs;
    private final List<Pack> packs = new ArrayList<Pack>();
    private String currentId = "";

    public PackManager(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        this.prefs = this.ctx.getSharedPreferences("studio", Context.MODE_PRIVATE);
        load();
    }

    public List<Pack> packs() {
        return packs;
    }

    public Pack current() {
        for (Pack p : packs) {
            if (p.id.equals(currentId)) {
                return p;
            }
        }
        if (packs.isEmpty()) {
            create("我的图标包");
        }
        currentId = packs.get(0).id;
        prefs.edit().putString("current_pack", currentId).apply();
        return packs.get(0);
    }

    public void setCurrent(Pack p) {
        if (p == null) {
            return;
        }
        currentId = p.id;
        prefs.edit().putString("current_pack", currentId).apply();
    }

    public File dirOf(Pack p) {
        return new File(ctx.getFilesDir(), "packs/" + p.id);
    }

    public File imageDirOf(Pack p) {
        if (TextUtils.isEmpty(p.imageDir)) {
            p.imageDir = "packs/" + p.id + "/images";
        }
        return new File(ctx.getFilesDir(), p.imageDir);
    }

    public File iconFileOf(Pack p) {
        if (TextUtils.isEmpty(p.iconPath)) {
            return null;
        }
        File f = new File(p.iconPath);
        return f.exists() ? f : null;
    }

    // ------------------------------------------------------------------ 增删改

    public Pack create(String name) {
        Pack p = new Pack();
        p.id = "p" + System.currentTimeMillis();
        p.name = TextUtils.isEmpty(name) ? "未命名图标包" : name.trim();
        p.imageDir = "packs/" + p.id + "/images";
        p.updated = System.currentTimeMillis();
        File dir = imageDirOf(p);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        packs.add(p);
        currentId = p.id;
        save();
        prefs.edit().putString("current_pack", currentId).apply();
        return p;
    }

    public Pack duplicate(Pack src, String name) {
        Pack p = create(TextUtils.isEmpty(name) ? src.name + " 副本" : name);
        p.author = src.author;
        p.note = src.note;
        p.shape = src.shape;
        p.radius = src.radius;
        // 复制图片目录
        File from = imageDirOf(src);
        File to = imageDirOf(p);
        copyDir(from, to);
        // 复制包图标
        File icon = iconFileOf(src);
        if (icon != null) {
            File dst = new File(dirOf(p), "icon.png");
            copyFile(icon, dst);
            p.iconPath = dst.getAbsolutePath();
        }
        // 复制通用兜底图
        if (!TextUtils.isEmpty(src.fallbackPath)) {
            File fb = new File(src.fallbackPath);
            if (fb.exists()) {
                File dst = new File(dirOf(p), "fallback.png");
                copyFile(fb, dst);
                p.fallbackPath = dst.getAbsolutePath();
                p.fallbackOn = src.fallbackOn;
            }
        }
        // 复制配图映射
        String assign = prefs.getString(src.assignKey(), "");
        prefs.edit().putString(p.assignKey(), assign).apply();
        save();
        return p;
    }

    public void delete(Pack p) {
        if (p == null || packs.size() <= 1) {
            return;
        }
        packs.remove(p);
        prefs.edit().remove(p.assignKey()).apply();
        deleteDir(dirOf(p));
        if (!"imported".equals(p.imageDir)) {
            File img = imageDirOf(p);
            deleteDir(img);
        }
        if (currentId.equals(p.id)) {
            currentId = packs.isEmpty() ? "" : packs.get(0).id;
            prefs.edit().putString("current_pack", currentId).apply();
        }
        save();
    }

    public void rename(Pack p, String name) {
        if (p == null || TextUtils.isEmpty(name)) {
            return;
        }
        p.name = name.trim();
        p.updated = System.currentTimeMillis();
        save();
    }

    public void save() {
        try {
            JSONArray arr = new JSONArray();
            for (Pack p : packs) {
                JSONObject o = new JSONObject();
                o.put("id", p.id);
                o.put("name", p.name);
                o.put("author", p.author == null ? "" : p.author);
                o.put("note", p.note == null ? "" : p.note);
                o.put("icon", p.iconPath == null ? "" : p.iconPath);
                o.put("shape", p.shape);
                o.put("radius", (double) p.radius);
                o.put("imageDir", p.imageDir);
                o.put("fallback", p.fallbackPath == null ? "" : p.fallbackPath);
                o.put("fallbackOn", p.fallbackOn);
                o.put("updated", p.updated);
                arr.put(o);
            }
            prefs.edit().putString("packs", arr.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ 读写

    private void load() {
        String raw = prefs.getString("packs", "");
        currentId = prefs.getString("current_pack", "");
        if (!TextUtils.isEmpty(raw)) {
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) {
                        continue;
                    }
                    Pack p = new Pack();
                    p.id = o.optString("id", "");
                    if (TextUtils.isEmpty(p.id)) {
                        continue;
                    }
                    p.name = o.optString("name", "未命名图标包");
                    p.author = o.optString("author", "");
                    p.note = o.optString("note", "");
                    p.iconPath = o.optString("icon", "");
                    p.shape = o.optInt("shape", IconRenderer.SHAPE_ROUND);
                    p.radius = (float) o.optDouble("radius", IconRenderer.DEFAULT_RADIUS);
                    p.imageDir = o.optString("imageDir", "packs/" + p.id + "/images");
                    p.fallbackPath = o.optString("fallback", "");
                    p.fallbackOn = o.optBoolean("fallbackOn", false);
                    p.updated = o.optLong("updated", 0L);
                    packs.add(p);
                }
            } catch (Throwable ignored) {
            }
        }
        if (packs.isEmpty()) {
            migrateLegacy();
        }
        boolean found = false;
        for (Pack p : packs) {
            if (p.id.equals(currentId)) {
                found = true;
                break;
            }
        }
        if (!found) {
            currentId = packs.get(0).id;
            prefs.edit().putString("current_pack", currentId).apply();
        }
    }

    /** 老版本只有一个包，图片在 files/imported，映射在 prefs["assign"]，直接认领为第一个包。 */
    private void migrateLegacy() {
        Pack p = new Pack();
        p.id = "p_default";
        p.name = "我的图标包";
        p.imageDir = "imported";
        p.shape = IconRenderer.SHAPE_ROUND;
        p.radius = IconRenderer.DEFAULT_RADIUS;
        p.updated = System.currentTimeMillis();
        packs.add(p);
        currentId = p.id;
        String legacy = prefs.getString("assign", "");
        if (!TextUtils.isEmpty(legacy)) {
            prefs.edit().putString(p.assignKey(), legacy).apply();
        }
        prefs.edit().putString("current_pack", currentId).apply();
        save();
    }

    // ------------------------------------------------------------------ 文件工具

    public static void copyDir(File from, File to) {
        if (from == null || !from.isDirectory()) {
            return;
        }
        if (!to.exists()) {
            to.mkdirs();
        }
        File[] files = from.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            File dst = new File(to, f.getName());
            if (f.isDirectory()) {
                copyDir(f, dst);
            } else {
                copyFile(f, dst);
            }
        }
    }

    public static void copyFile(File from, File to) {
        java.io.FileInputStream in = null;
        java.io.FileOutputStream out = null;
        try {
            in = new java.io.FileInputStream(from);
            out = new java.io.FileOutputStream(to);
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        } catch (Exception ignored) {
        } finally {
            try {
                if (in != null) {
                    in.close();
                }
            } catch (Exception ignored) {
            }
            try {
                if (out != null) {
                    out.close();
                }
            } catch (Exception ignored) {
            }
        }
    }

    public static void deleteDir(File dir) {
        if (dir == null || !dir.exists()) {
            return;
        }
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isDirectory()) {
                    deleteDir(f);
                } else {
                    f.delete();
                }
            }
        }
        dir.delete();
    }
}
