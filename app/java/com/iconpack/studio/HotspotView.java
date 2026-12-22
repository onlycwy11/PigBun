package com.iconpack.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/** 指针热点选择：画一张预览图，点哪就把热点定在哪，十字线跟着走。 */
public class HotspotView extends View {

    private Bitmap bitmap;
    private float hotX = 0.12f;   // 归一化坐标，默认偏左上（箭头尖的位置）
    private float hotY = 0.12f;
    private final Paint painter = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint cross = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint backdrop = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private OnHotspotChange listener;

    public interface OnHotspotChange {
        void onChanged(float x, float y);
    }

    public void setOnHotspotChange(OnHotspotChange l) {
        listener = l;
    }

    public HotspotView(Context c) {
        this(c, null);
    }

    public HotspotView(Context c, AttributeSet a) {
        super(c, a);
        cross.setColor(0xFF3B9BE8);
        cross.setStrokeWidth(dp(1.2f));
        ring.setColor(0xFFF79E7A);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(dp(2f));
        backdrop.setColor(0xFFF4F9FD);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    public void setBitmap(Bitmap b) {
        bitmap = b;
        invalidate();
    }

    public float hotX() {
        return hotX;
    }

    public float hotY() {
        return hotY;
    }

    public void setHotspot(float x, float y) {
        hotX = Math.max(0f, Math.min(1f, x));
        hotY = Math.max(0f, Math.min(1f, y));
        if (listener != null) {
            listener.onChanged(hotX, hotY);
        }
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        if (w <= 0) {
            w = (int) dp(220);
        }
        setMeasuredDimension(w, (int) (w * 0.62f));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawRoundRect(new RectF(0, 0, getWidth(), getHeight()), dp(16), dp(16), backdrop);

        float size = Math.min(getWidth(), getHeight()) - dp(24);
        if (size <= 0) {
            return;
        }
        float left = (getWidth() - size) / 2f;
        float top = (getHeight() - size) / 2f;
        box.set(left, top, left + size, top + size);
        if (bitmap != null) {
            canvas.drawBitmap(bitmap, null, box, painter);
        }

        float x = left + hotX * size;
        float y = top + hotY * size;
        canvas.drawLine(left, y, left + size, y, cross);
        canvas.drawLine(x, top, x, top + size, cross);
        canvas.drawCircle(x, y, dp(7), ring);
        canvas.drawCircle(x, y, dp(2.5f), ring);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float size = Math.min(getWidth(), getHeight()) - dp(24);
        if (size <= 0) {
            return false;
        }
        float left = (getWidth() - size) / 2f;
        float top = (getHeight() - size) / 2f;
        setHotspot((e.getX() - left) / size, (e.getY() - top) / size);
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            return true;
        }
        return true;
    }
}
