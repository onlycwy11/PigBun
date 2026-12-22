package com.iconpack.studio;

/** 已安装的、有桌面图标的 App。 */
public class AppEntry {
    public final String label;
    public final String pkg;
    public final String cls;
    public android.graphics.drawable.Drawable icon;
    public String imageId;
    /** 单图标微调：缩放 / 位移 / 旋转。 */
    public float scale = 1f;
    public float dx = 0f;
    public float dy = 0f;
    public float rot = 0f;

    public AppEntry(String label, String pkg, String cls, android.graphics.drawable.Drawable icon) {
        this.label = label;
        this.pkg = pkg;
        this.cls = cls;
        this.icon = icon;
    }

    public String key() {
        return pkg + "/" + cls;
    }
}
