package com.iconpack.studio;

/**
 * Windows 指针状态表：名字给人看，文件名给系统用（「设置 → 鼠标 → 指针」里就是这几个）。
 * 热点按 0~1 的比例存，导出 .cur 时再乘尺寸。
 */
public final class CursorSpec {

    public static final String[] NAME = {
            "正常选择",
            "帮助选择",
            "后台运行",
            "忙碌",
            "精确定位",
            "文本选择",
            "手写",
            "不可用",
            "垂直调整",
            "水平调整",
            "对角调整 1",
            "对角调整 2",
            "移动",
            "候选",
            "链接选择",
    };

    public static final String[] FILE = {
            "Normal Select.cur",
            "Help Select.cur",
            "Working in Background.cur",
            "Busy.cur",
            "Precision Select.cur",
            "Text Select.cur",
            "Handwriting.cur",
            "Unavailable.cur",
            "Vertical Resize.cur",
            "Horizontal Resize.cur",
            "Diagonal Resize 1.cur",
            "Diagonal Resize 2.cur",
            "Move.cur",
            "Alternate Select.cur",
            "Link Select.cur",
    };

    /** 每一态的热点（0~1）：箭头尖在左上，其余按中心更稳。 */
    public static final float[][] HOT = {
            {0.16f, 0.08f},
            {0.10f, 0.10f},
            {0.16f, 0.08f},
            {0.50f, 0.50f},
            {0.50f, 0.50f},
            {0.50f, 0.50f},
            {0.50f, 0.50f},
            {0.50f, 0.50f},
            {0.50f, 0.50f},
            {0.50f, 0.50f},
            {0.50f, 0.50f},
            {0.50f, 0.50f},
            {0.50f, 0.50f},
            {0.10f, 0.10f},
            {0.10f, 0.90f},
    };

    public static int count() {
        return NAME.length;
    }

    private CursorSpec() {
    }
}
