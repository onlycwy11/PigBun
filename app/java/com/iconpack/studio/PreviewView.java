package com.iconpack.studio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;

import java.util.ArrayList;
import java.util.List;

/**
 * 生成页顶部的实时预览：3×3 固定视口，配的图标多了可以上下滑着看。
 *
 * <p>高度永远等于宽度（就是 3 行），所以配 12 个和配 30 个不会把页面撑开；
 * 超过 9 个时底下会有一条渐隐，暗示还能往下滑。
 */
public class PreviewView extends View {

    private final List<Bitmap> icons = new ArrayList<Bitmap>();
    private final Paint cell = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint painter = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint fade = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** 已滚动的距离（像素），0 表示顶部。 */
    private float scroll;
    private float lastY;
    private boolean dragging;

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

    /** 换一批图。旧的预览小图在这里回收，避免来回改配图把内存堆起来。 */
    public void setIcons(List<Bitmap> list) {
        for (Bitmap b : icons) {
            if (b != null && !b.isRecycled()) {
                b.recycle();
            }
        }
        icons.clear();
        if (list != null) {
            icons.addAll(list);
        }
        scroll = 0;
        invalidate();
    }

    private float gap() {
        return dp(10);
    }

    private float side() {
        return (getWidth() - gap() * 4) / 3f;
    }

    private int rows() {
        return Math.max(3, (icons.size() + 2) / 3);
    }

    private float contentHeight() {
        return gap() * 4 + side() * 3 + (rows() - 3) * (side() + gap());
    }

    private float maxScroll() {
        float m = contentHeight() - getHeight();
        return m > 0 ? m : 0f;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        if (w <= 0) {
            w = (int) dp(240);
        }
        // 固定 3 行的方形视口，行数再多也不改高度
        setMeasuredDimension(w, w);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float g = gap();
        float s = side();
        float r = dp(13);
        float max = maxScroll();
        if (scroll > max) {
            scroll = max;
        }

        int save = canvas.save();
        canvas.clipRect(0, 0, getWidth(), getHeight());
        canvas.translate(0, -scroll);

        int slots = Math.max(9, rows() * 3);
        for (int i = 0; i < slots; i++) {
            int row = i / 3;
            int col = i % 3;
            float l = g + col * (s + g);
            float t = g + row * (s + g);
            // 视口外的整行直接跳过
            if (t + s < scroll - g || t > scroll + getHeight() + g) {
                continue;
            }
            RectF box = new RectF(l, t, l + s, t + s);
            Bitmap b = i < icons.size() ? icons.get(i) : null;
            if (b == null || b.isRecycled()) {
                canvas.drawRoundRect(box, r, r, cell);
            } else {
                canvas.drawBitmap(b, null, box, painter);
            }
        }
        canvas.restoreToCount(save);

        // 下面还有内容：底部一条白色渐隐，提示能继续滑
        if (max > 0 && scroll < max - 1) {
            int h = (int) dp(36);
            fade.setShader(new LinearGradient(0, getHeight() - h, 0, getHeight(),
                    0x00FFFFFF, 0xFFFFFFFF, Shader.TileMode.CLAMP));
            canvas.drawRect(0, getHeight() - h, getWidth(), getHeight(), fade);
            fade.setShader(null);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (maxScroll() <= 0) {
            return super.onTouchEvent(ev);
        }
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastY = ev.getY();
                dragging = false;
                ViewParent p = getParent();
                if (p != null) {
                    p.requestDisallowInterceptTouchEvent(true);
                }
                return true;
            case MotionEvent.ACTION_MOVE: {
                float d = lastY - ev.getY();
                lastY = ev.getY();
                if (Math.abs(d) > 0.5f) {
                    dragging = true;
                }
                float next = scroll + d;
                if (next < 0) {
                    next = 0;
                }
                if (next > maxScroll()) {
                    next = maxScroll();
                }
                if (next != scroll) {
                    scroll = next;
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                ViewParent p2 = getParent();
                if (p2 != null) {
                    p2.requestDisallowInterceptTouchEvent(false);
                }
                if (!dragging) {
                    performClick();
                }
                dragging = false;
                return true;
            }
            default:
                return super.onTouchEvent(ev);
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
