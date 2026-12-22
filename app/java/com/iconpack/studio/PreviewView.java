package com.iconpack.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** 生成页顶部的 3×3 实时预览：直接画已渲染的图标，空位显示占位块。 */
public class PreviewView extends View {

    private final List<Bitmap> icons = new ArrayList<Bitmap>();
    private final Paint cell = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint painter = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    public PreviewView(Context c) {
        this(c, null);
    }

    public PreviewView(Context c, AttributeSet a) {
        this(c, a, 0);
    }

    public PreviewView(Context c, AttributeSet a, int style) {
        super(c, a, style);
        cell.setColor(0xFFF0F2FA);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    public void setIcons(List<Bitmap> list) {
        icons.clear();
        if (list != null) {
            icons.addAll(list);
        }
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        if (w <= 0) {
            w = (int) dp(240);
        }
        setMeasuredDimension(w, w);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float gap = dp(10);
        float side = (getWidth() - gap * 4) / 3f;
        float radius = dp(13);
        for (int i = 0; i < 9; i++) {
            int row = i / 3;
            int col = i % 3;
            float l = gap + col * (side + gap);
            float t = gap + row * (side + gap);
            RectF box = new RectF(l, t, l + side, t + side);
            Bitmap b = i < icons.size() ? icons.get(i) : null;
            if (b == null) {
                canvas.drawRoundRect(box, radius, radius, cell);
            } else {
                canvas.drawBitmap(b, null, box, painter);
            }
        }
    }
}
