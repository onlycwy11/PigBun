package com.iconpack.studio;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

/** 配置的导入导出：JSON 里带包名、形状、圆角比例和每个 App 的图片与微调参数。 */
public final class ConfigIO {

    private ConfigIO() {
    }

    public static String toJson(List<AppEntry> apps, String packName, int shape, float radius) {
        return toJson(apps, packName, "", shape, radius, null);
    }

    /**
     * @param iconPng 包图标（已压到 192px 内的 PNG 字节），可为 null。
     *                base64 塞进配置里，别人导入后连包图标一起还原。
     */
    public static String toJson(List<AppEntry> apps, String packName, String author,
                                int shape, float radius, byte[] iconPng) {
        try {
            JSONObject root = new JSONObject();
            root.put("app", "PigBun");
            root.put("version", 2);

            JSONObject pack = new JSONObject();
            pack.put("name", packName == null ? "" : packName);
            pack.put("author", author == null ? "" : author);
            pack.put("shape", shape);
            pack.put("radius", radius);
            if (iconPng != null && iconPng.length > 0 && iconPng.length <= 512 * 1024) {
                pack.put("icon", android.util.Base64.encodeToString(iconPng, android.util.Base64.NO_WRAP));
            }
            root.put("pack", pack);

            JSONArray arr = new JSONArray();
            for (AppEntry e : apps) {
                if (e.imageId == null || e.imageId.length() == 0) {
                    continue;
                }
                JSONObject o = new JSONObject();
                o.put("pkg", e.pkg);
                o.put("cls", e.cls);
                o.put("label", e.label);
                o.put("image", e.imageId);
                o.put("scale", round(e.scale));
                o.put("dx", round(e.dx));
                o.put("dy", round(e.dy));
                o.put("rot", round(e.rot));
                arr.put(o);
            }
            root.put("icons", arr);
            return root.toString(2);
        } catch (Throwable t) {
            return null;
        }
    }

    private static double round(float v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    /**
     * @param outPack [0]=shape, [1]=radius（百分比整数）
     * @param outName [0]=图标包名称
     * @return {命中数, 缺图数, 本机没有该 App 的数量}；解析失败返回 {-1,...}
     */
    public static int[] apply(String json, List<AppEntry> apps, ImageStore store,
                              int[] outPack, String[] outName) {
        return apply(json, apps, store, outPack, outName, new String[]{""}, new String[]{""});
    }

    /**
     * @param outAuthor  [0]=作者
     * @param outIconB64 [0]=包图标 base64（可能为空）
     */
    public static int[] apply(String json, List<AppEntry> apps, ImageStore store,
                              int[] outPack, String[] outName,
                              String[] outAuthor, String[] outIconB64) {
        int applied = 0;
        int missing = 0;
        int unknown = 0;
        try {
            JSONObject root = new JSONObject(json);
            JSONObject pack = root.optJSONObject("pack");
            if (pack != null) {
                outPack[0] = pack.optInt("shape", IconRenderer.SHAPE_ROUND);
                int rp = (int) Math.round(pack.optDouble("radius", IconRenderer.DEFAULT_RADIUS) * 100);
                outPack[1] = Math.max(12, Math.min(30, rp));
                outName[0] = pack.optString("name", "");
                if (outAuthor != null) {
                    outAuthor[0] = pack.optString("author", "");
                }
                if (outIconB64 != null) {
                    outIconB64[0] = pack.optString("icon", "");
                }
            }
            JSONArray arr = root.optJSONArray("icons");
            if (arr == null) {
                return new int[]{0, 0, 0};
            }
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                String pkg = o.optString("pkg", "");
                String cls = o.optString("cls", "");
                String image = o.optString("image", "");
                AppEntry target = null;
                for (AppEntry e : apps) {
                    if (e.pkg.equals(pkg) && e.cls.equals(cls)) {
                        target = e;
                        break;
                    }
                }
                if (target == null) {
                    unknown++;
                    continue;
                }
                if (store.byId(image) == null) {
                    missing++;
                    continue;
                }
                target.imageId = image;
                target.scale = (float) o.optDouble("scale", 1);
                target.dx = (float) o.optDouble("dx", 0);
                target.dy = (float) o.optDouble("dy", 0);
                target.rot = (float) o.optDouble("rot", 0);
                applied++;
            }
        } catch (Throwable t) {
            return new int[]{-1, 0, 0};
        }
        return new int[]{applied, missing, unknown};
    }
}
