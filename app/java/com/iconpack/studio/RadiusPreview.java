package com.iconpack.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * 圆角滑块的实时示例。
 *
 * <p>只要导入过图片，这里放的就是<b>自己的一张图</b>（配了图的 App 里随机取一个），
 * 按当前的形状 + 圆角比例实时渲染，拖到哪就长成什么样——看到的就是装到桌面上会得到的东西。
 * 还没配图时退回一个纯色方块，保证这一行不空着。
 */
public class RadiusPreview extends View {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint inner = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF innerRect = new RectF();

    private float fraction = 0.22f;
    private int shape = IconRenderer.SHAPE_ROUND;

    /** 示例用的原图（自己留一份 192px 的小图）。 */
    private Bitmap source;
    /** 按当前形状/圆角渲出来的结果，形状或圆角变了才重画。 */
    private Bitmap rendered;
    private int renderedSize;
    private int renderedShape = -1;
    private float renderedFraction = -1f;

    public RadiusPreview(Context c) {
        this(c, null);
    }

    public RadiusPreview(Context c, AttributeSet a) {
        super(c, a);
        fill.setColor(0xFF3B9BE8);
        inner.setColor(0x33FFFFFF);
        inner.setStyle(Paint.Style.FILL);
    }

    /**
     * 设置示例图。传 null 退回纯色方块。
     *
     * <p>内部会另存一份居中裁成正方形的小图，调用方可以放心回收传进来的 bitmap。
     */
    public void setSource(Bitmap src) {
        dropRendered();
        if (source != null) {
            source.recycle();
            source = null;
        }
        if (src != null && src.getWidth() > 0 && src.getHeight() > 0) {
            try {
                int side = Math.min(src.getWidth(), src.getHeight());
                int x = (src.getWidth() - side) / 2;
                int y = (src.getHeight() - side) / 2;
                Bitmap square = Bitmap.createBitmap(src, x, y, side, side);
                source = Bitmap.createScaledBitmap(square, 192, 192, true);
                if (square != source) {
                    square.recycle();
                }
            } catch (Throwable ignored) {
                source = null;
            }
        }
        invalidate();
    }

    public boolean hasSource() {
        return source != null;
    }

    /** @param f 圆角占边长的比例（0~0.5） */
    public void setFraction(float f) {
        float v = Math.max(0f, Math.min(0.5f, f));
        if (Math.abs(v - fraction) < 0.001f) {
            return;
        }
        fraction = v;
        invalidate();
    }

    public void setShape(int s) {
        if (shape == s) {
            return;
        }
        shape = s;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (source != null) {
            Bitmap icon = ensureRendered(w);
            if (icon != null) {
                canvas.drawBitmap(icon, (w - icon.getWidth()) / 2f, (h - icon.getHeight()) / 2f, null);
                return;
            }
        }
        drawPlaceholder(canvas, w, h);
    }

    /** 用当前形状和圆角把示例图渲出来；只是拖动滑块时会每帧重画一次，尺寸很小，不卡。 */
    private Bitmap ensureRendered(int px) {
        if (rendered != null && renderedSize == px && renderedShape == shape
                && Math.abs(renderedFraction - fraction) < 0.001f) {
            return rendered;
        }
        dropRendered();
        try {
            // 底色传 0：圆角和圆形外侧留透明，跟导出到桌面的图标观感一致
            rendered = IconRenderer.render(source, px, shape, fraction, 1f, 0f, 0f, 0f, 0);
            renderedSize = px;
            renderedShape = shape;
            renderedFraction = fraction;
        } catch (Throwable ignored) {
            rendered = null;
        }
        return rendered;
    }

    /** 还没导入图片时的占位方块。 */
    private void drawPlaceholder(Canvas canvas, int w, int h) {
        float pad = Math.max(1f, w * 0.04f);
        rect.set(pad, pad, w - pad, h - pad);
        float side = rect.width();
        float r;
        if (shape == IconRenderer.SHAPE_CIRCLE) {
            r = side / 2f;
        } else if (shape == IconRenderer.SHAPE_ORIGIN) {
            r = 0f;
        } else {
            r = side * fraction;
        }
        canvas.drawRoundRect(rect, r, r, fill);

        // 内圈一个小号的同形状轮廓，让圆角大小更容易一眼分辨
        float inset = side * 0.26f;
        innerRect.set(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset);
        float ir = shape == IconRenderer.SHAPE_CIRCLE ? innerRect.width() / 2f
                : (shape == IconRenderer.SHAPE_ORIGIN ? 0f : innerRect.width() * fraction);
        canvas.drawRoundRect(innerRect, ir, ir, inner);
    }

    private void dropRendered() {
        if (rendered != null) {
            rendered.recycle();
            rendered = null;
        }
        renderedSize = 0;
        renderedShape = -1;
        renderedFraction = -1f;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        dropRendered();
        if (source != null) {
            source.recycle();
            source = null;
        }
    }
}
