package com.iconpack.studio;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.MediaStore;
import android.text.TextUtils;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** 把配好的图标画成一张 4×3 效果图，存到「图片/PigBun」，方便发社区或给同学看。 */
public final class MockupPng {

    private MockupPng() {
    }

    public static Uri export(Context ctx, List<AppEntry> apps, ImageStore store,
                             int shape, float radius, String packName) throws Exception {
        List<AppEntry> picked = new ArrayList<AppEntry>();
        for (AppEntry e : apps) {
            if (!TextUtils.isEmpty(e.imageId) && store.byId(e.imageId) != null) {
                picked.add(e);
            }
            if (picked.size() >= 12) {
                break;
            }
        }
        if (picked.isEmpty()) {
            return null;
        }

        int w = 1080;
        int h = 1440;
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(0xFFF6F7FB);

        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setColor(0xFF1B1F3B);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setTextSize(52);
        c.drawText(TextUtils.isEmpty(packName) ? "我的图标包" : packName, 60, 118, text);

        text.setTypeface(Typeface.DEFAULT);
        text.setTextSize(26);
        text.setColor(0xFF8A90A8);
        c.drawText(picked.size() + " 个图标 · 由 PigBun 生成", 60, 164, text);

        float margin = 60;
        float cell = 200;
        float gapX = (w - margin * 2 - cell * 4) / 3f;
        float top = 236;
        float gapY = 92;

        Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
        label.setColor(0xFF1B1F3B);
        label.setTextSize(26);
        label.setTextAlign(Paint.Align.CENTER);

        for (int i = 0; i < picked.size(); i++) {
            AppEntry e = picked.get(i);
            int row = i / 4;
            int col = i % 4;
            float l = margin + col * (cell + gapX);
            float t = top + row * (cell + gapY);

            ImageStore.ImageItem item = store.byId(e.imageId);
            Bitmap src = null;
            try {
                src = BitmapFactory.decodeFile(item.file.getAbsolutePath());
                Bitmap icon = IconRenderer.render(src, (int) cell, shape, radius,
                        e.scale, e.dx, e.dy, e.rot);
                c.drawBitmap(icon, l, t, null);
                icon.recycle();
            } finally {
                if (src != null) {
                    src.recycle();
                }
            }
            String name = e.label == null ? "" : e.label;
            if (name.length() > 6) {
                name = name.substring(0, 6);
            }
            c.drawText(name, l + cell / 2f, t + cell + 40, label);
        }

        ContentValues cv = new ContentValues();
        cv.put(MediaStore.MediaColumns.DISPLAY_NAME, "PigBun预览-" + System.currentTimeMillis() + ".png");
        cv.put(MediaStore.MediaColumns.MIME_TYPE, "image/png");
        cv.put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/PigBun");
        Uri uri = ctx.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
        if (uri == null) {
            throw new Exception("无法创建图片文件");
        }
        OutputStream os = ctx.getContentResolver().openOutputStream(uri);
        try {
            out.compress(Bitmap.CompressFormat.PNG, 100, os);
        } finally {
            if (os != null) {
                os.close();
            }
            out.recycle();
        }
        return uri;
    }
}
