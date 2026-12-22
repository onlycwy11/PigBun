package com.iconpack.studio;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.FrameLayout;

/**
 * 正方形容器：GridView 给的是 EXACTLY 列宽，这里把高度也锁成列宽。
 *
 * 注意：XML 里使用自定义 View 时，必须提供 (Context, AttributeSet) 构造函数，
 * 否则 LayoutInflater 会抛 InflateException（v1.0 的崩溃原因）。
 */
public class SquareFrame extends FrameLayout {

    public SquareFrame(Context context) {
        super(context);
    }

    public SquareFrame(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public SquareFrame(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        super.onMeasure(widthSpec,
                MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthSpec), MeasureSpec.EXACTLY));
    }
}
