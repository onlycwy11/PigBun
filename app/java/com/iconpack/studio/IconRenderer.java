package com.iconpack.studio;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

/**
 * 把任意图片渲染成方形图标：形状蒙版 + 居中裁切 + 单图标微调（缩放/位移/旋转）。
 * 生成的图标会被桌面按系统形状再次裁切，所以这里只负责画像素。
 */
public final class IconRenderer {

    public static final int SHAPE_ROUND = 0;
    public static final int SHAPE_CIRCLE = 1;
    public static final int SHAPE_ORIGIN = 2;

    public static final int ICON_SIZE = 192;
    /** 圆角占边长比例，0.22 ≈ 系统默认的圆角方形。 */
    public static final float DEFAULT_RADIUS = 0.22f;

    private IconRenderer() {
    }

    public static Bitmap render(Bitmap src, int size, int shape) {
        return render(src, size, shape, DEFAULT_RADIUS, 1f, 0f, 0f, 0f);
    }

    public static Path clipPath(int size, int shape, float radiusPct) {
        Path clip = new Path();
        if (shape == SHAPE_CIRCLE) {
            clip.addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW);
        } else if (shape == SHAPE_ORIGIN) {
            clip.addRect(0, 0, size, size, Path.Direction.CW);
        } else {
            float r = Math.min(0.5f, Math.max(0f, radiusPct)) * size;
            clip.addRoundRect(new RectF(0, 0, size, size), r, r, Path.Direction.CW);
        }
        return clip;
    }

    /**
     * @param radiusPct 圆角比例（仅圆角方形生效）
     * @param scale     缩放，1 为铺满
     * @param dxPct     水平位移，按边长百分比
     * @param dyPct     垂直位移，按边长百分比
     * @param rotation  旋转角度
     */
    public static Bitmap render(Bitmap src, int size, int shape, float radiusPct,
                                float scale, float dxPct, float dyPct, float rotation) {
        return render(src, size, shape, radiusPct, scale, dxPct, dyPct, rotation, 0xFFFFFFFF);
    }

    /**
     * @param shapeBgColor 形状内先铺的底色；传 0 表示不铺（导出透明底图标时用）
     */
    public static Bitmap render(Bitmap src, int size, int shape, float radiusPct,
                                float scale, float dxPct, float dyPct, float rotation,
                                int shapeBgColor) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Path clip = clipPath(size, shape, radiusPct);

        // 圆角/圆形先铺底色，缩放或旋转后露出的缝隙才不难看
        if (shape != SHAPE_ORIGIN && (shapeBgColor >>> 24) != 0) {
            Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
            bg.setColor(shapeBgColor);
            canvas.drawPath(clip, bg);
        }

        if (src != null && src.getWidth() > 0 && src.getHeight() > 0) {
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            BitmapShader shader = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float sw = src.getWidth();
            float sh = src.getHeight();
            float cover = Math.max(size / sw, size / sh) * Math.max(0.2f, scale);
            Matrix m = new Matrix();
            m.postScale(cover, cover);
            m.postRotate(rotation, sw * cover / 2f, sh * cover / 2f);
            m.postTranslate(size / 2f - sw * cover / 2f + dxPct * size,
                    size / 2f - sh * cover / 2f + dyPct * size);
            shader.setLocalMatrix(m);
            paint.setShader(shader);
            canvas.save();
            canvas.clipPath(clip);
            canvas.drawRect(0, 0, size, size, paint);
            canvas.restore();
        }
        return out;
    }
}
