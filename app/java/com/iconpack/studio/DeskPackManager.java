package com.iconpack.studio;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 「电脑图标包」管理：一套电脑包 = 选中的图片 + 每张图的设计（形状/底色/边距）
 * + 指针 15 个状态各自用的图 + 名称/作者。
 *
 * <p>图片本身不复制，继续用手机图标那份图片库（ImageStore），所以「图片」页导入一次，
 * 手机图标和电脑图标都能用。
 *
 * <p>落盘：prefs["desk_packs"] 存全部包的 JSON，prefs["desk_current"] 存当前包 id。
 */
public final class DeskPackManager {

    public static final class DeskPack {
        public String id;
        public String name = "我的电脑图标";
        public String author = "";
        /** imageId -> {shape, bg, marginPct} */
        public JSONObject designs = new JSONObject();
        /** 选中要导出的图片 id */
        public JSONArray icos = new JSONArray();
        /** 是否已经初始化过选择状态（新包第一次打开时默认全选） */
        public boolean icosInited = false;
        /** 状态序号 -> imageId */
        public JSONObject cursors = new JSONObject();
        /** 指针的统一设计：{s:形状, b:底色, m:边距%, cut:是否抠白} */
        public JSONObject cursorDesign = new JSONObject();
        public long updated;
    }

    private final SharedPreferences prefs;
    private final List<DeskPack> packs = new ArrayList<DeskPack>();
    private String currentId = "";

    public DeskPackManager(Context ctx) {
        this.prefs = ctx.getApplicationContext().getSharedPreferences("studio", Context.MODE_PRIVATE);
        load();
    }

    public List<DeskPack> packs() {
        return packs;
    }

    public DeskPack current() {
        for (DeskPack p : packs) {
            if (p.id.equals(currentId)) {
                return p;
            }
        }
        if (packs.isEmpty()) {
            create("我的电脑图标");
        }
        currentId = packs.get(0).id;
        prefs.edit().putString("desk_current", currentId).apply();
        return packs.get(0);
    }

    public void setCurrent(DeskPack p) {
        if (p == null) {
            return;
        }
        currentId = p.id;
        prefs.edit().putString("desk_current", currentId).apply();
    }

    public DeskPack create(String name) {
        DeskPack p = new DeskPack();
        p.id = "d" + System.currentTimeMillis();
        p.name = TextUtils.isEmpty(name) ? "我的电脑图标" : name.trim();
        p.updated = System.currentTimeMillis();
        packs.add(p);
        currentId = p.id;
        save();
        prefs.edit().putString("desk_current", currentId).apply();
        return p;
    }

    public DeskPack duplicate(DeskPack src, String name) {
        DeskPack p = new DeskPack();
        p.id = "d" + System.currentTimeMillis();
        p.name = TextUtils.isEmpty(name) ? (src.name + " 副本") : name.trim();
        p.author = src.author;
        p.designs = copy(src.designs);
        p.icos = copyArray(src.icos);
        p.icosInited = src.icosInited;
        p.cursors = copy(src.cursors);
        p.cursorDesign = copy(src.cursorDesign);
        p.updated = System.currentTimeMillis();
        packs.add(p);
        currentId = p.id;
        save();
        prefs.edit().putString("desk_current", currentId).apply();
        return p;
    }

    public void delete(DeskPack p) {
        packs.remove(p);
        if (p.id.equals(currentId)) {
            currentId = packs.isEmpty() ? "" : packs.get(0).id;
            prefs.edit().putString("desk_current", currentId).apply();
        }
        save();
    }

    // ------------------------------------------------------------------ 单图设计

    /** @return {shape, bgColor, marginPct} */
    public int[] designOf(DeskPack p, String imageId) {
        try {
            JSONObject o = p.designs.optJSONObject(imageId);
            if (o != null) {
                return new int[]{o.optInt("s", IconRenderer.SHAPE_ROUND),
                        o.optInt("b", 0),
                        o.optInt("m", 6)};
            }
        } catch (Throwable ignored) {
        }
        return new int[]{IconRenderer.SHAPE_ROUND, 0, 6};
    }

    public void setDesign(DeskPack p, String imageId, int shape, int bg, int marginPct) {
        try {
            JSONObject o = new JSONObject();
            o.put("s", shape);
            o.put("b", bg);
            o.put("m", marginPct);
            p.designs.put(imageId, o);
            p.updated = System.currentTimeMillis();
            save();
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ 选中要导出的图

    public boolean isIcoSelected(DeskPack p, String imageId) {
        for (int i = 0; i < p.icos.length(); i++) {
            if (imageId.equals(p.icos.optString(i))) {
                return true;
            }
        }
        return false;
    }

    public void setIcoSelected(DeskPack p, String imageId, boolean on) {
        p.icosInited = true;
        JSONArray out = new JSONArray();
        for (int i = 0; i < p.icos.length(); i++) {
            String id = p.icos.optString(i);
            if (!id.equals(imageId)) {
                out.put(id);
            }
        }
        if (on) {
            out.put(imageId);
        }
        p.icos = out;
        p.updated = System.currentTimeMillis();
        save();
    }

    /** 一次性替换全部选中项（全选 / 取消全选 / 默认全选都用它）。 */
    public void setIcoSelection(DeskPack p, List<String> imageIds) {
        p.icosInited = true;
        JSONArray out = new JSONArray();
        for (String id : imageIds) {
            out.put(id);
        }
        p.icos = out;
        p.updated = System.currentTimeMillis();
        save();
    }

    public int icoCount(DeskPack p) {
        return p.icos.length();
    }

    // ------------------------------------------------------------------ 指针

    public String cursorOf(DeskPack p, int state) {
        String s = p.cursors.optString(String.valueOf(state), "");
        return TextUtils.isEmpty(s) ? null : s;
    }

    public void setCursor(DeskPack p, int state, String imageId) {
        try {
            if (imageId == null) {
                p.cursors.remove(String.valueOf(state));
            } else {
                p.cursors.put(String.valueOf(state), imageId);
            }
            p.updated = System.currentTimeMillis();
            save();
        } catch (Throwable ignored) {
        }
    }

    public int cursorCount(DeskPack p) {
        int n = 0;
        for (int i = 0; i < CursorSpec.count(); i++) {
            if (cursorOf(p, i) != null) {
                n++;
            }
        }
        return n;
    }

    /** @return {shape, bg, marginPct, cutWhite} 指针的统一设计 */
    public int[] cursorDesignOf(DeskPack p) {
        try {
            JSONObject o = p.cursorDesign;
            if (o != null) {
                return new int[]{o.optInt("s", IconRenderer.SHAPE_ORIGIN),
                        o.optInt("b", 0),
                        o.optInt("m", 2),
                        o.optInt("cut", 1)};
            }
        } catch (Throwable ignored) {
        }
        return new int[]{IconRenderer.SHAPE_ORIGIN, 0, 2, 1};
    }

    public void setCursorDesign(DeskPack p, int shape, int bg, int margin, int cut) {
        try {
            JSONObject o = new JSONObject();
            o.put("s", shape);
            o.put("b", bg);
            o.put("m", margin);
            o.put("cut", cut);
            p.cursorDesign = o;
            p.updated = System.currentTimeMillis();
            save();
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ 存取

    public void save() {
        JSONArray arr = new JSONArray();
        for (DeskPack p : packs) {
            try {
                JSONObject o = new JSONObject();
                o.put("id", p.id);
                o.put("name", p.name);
                o.put("author", p.author);
                o.put("designs", p.designs);
                o.put("icos", p.icos);
                o.put("icosInited", p.icosInited);
                o.put("cursors", p.cursors);
                o.put("cursorDesign", p.cursorDesign);
                o.put("updated", p.updated);
                arr.put(o);
            } catch (Throwable ignored) {
            }
        }
        prefs.edit().putString("desk_packs", arr.toString())
                .putString("desk_current", currentId).apply();
    }

    private void load() {
        packs.clear();
        try {
            String raw = prefs.getString("desk_packs", "");
            if (!TextUtils.isEmpty(raw)) {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) {
                        continue;
                    }
                    DeskPack p = new DeskPack();
                    p.id = o.optString("id");
                    p.name = o.optString("name", "我的电脑图标");
                    p.author = o.optString("author", "");
                    p.designs = o.optJSONObject("designs");
                    if (p.designs == null) {
                        p.designs = new JSONObject();
                    }
                    p.icos = o.optJSONArray("icos");
                    if (p.icos == null) {
                        p.icos = new JSONArray();
                    }
                    p.icosInited = o.optBoolean("icosInited", false);
                    p.cursorDesign = o.optJSONObject("cursorDesign");
                    if (p.cursorDesign == null) {
                        p.cursorDesign = new JSONObject();
                    }
                    p.cursors = o.optJSONObject("cursors");
                    if (p.cursors == null) {
                        p.cursors = new JSONObject();
                    }
                    p.updated = o.optLong("updated", 0L);
                    if (!TextUtils.isEmpty(p.id)) {
                        packs.add(p);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        currentId = prefs.getString("desk_current", "");
    }

    private static JSONObject copy(JSONObject src) {
        try {
            return new JSONObject(src.toString());
        } catch (Throwable t) {
            return new JSONObject();
        }
    }

    private static JSONArray copyArray(JSONArray src) {
        try {
            return new JSONArray(src.toString());
        } catch (Throwable t) {
            return new JSONArray();
        }
    }
}
