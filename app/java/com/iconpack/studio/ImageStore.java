package com.iconpack.studio;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** 已导入的图片池：统一缩到 ≤900px 存 JPEG，避免占用过大。 */
public class ImageStore {

    public static class ImageItem {
        public final String id;
        public final String name;
        public final File file;

        ImageItem(String id, String name, File file) {
            this.id = id;
            this.name = name;
            this.file = file;
        }
    }

    private static final int MAX_SIDE = 900;

    private final File dir;
    private final List<ImageItem> items = new ArrayList<>();

    public ImageStore(Context ctx) {
        this(ctx, new File(ctx.getFilesDir(), "imported"));
    }

    /** 每个图标包用独立的图片目录，互不干扰。 */
    public ImageStore(Context ctx, File dir) {
        this.dir = dir;
        if (!dir.exists() && !dir.mkdirs()) {
            // ignore
        }
        loadIndex();
    }

    public File dir() {
        return dir;
    }

    public List<ImageItem> items() {
        return items;
    }

    private void loadIndex() {
        items.clear();
        File idx = new File(dir, "index.txt");
        if (!idx.exists()) {
            return;
        }
        List<String> lines = new ArrayList<>();
        try {
            java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.InputStreamReader(new java.io.FileInputStream(idx), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                lines.add(line);
            }
            r.close();
        } catch (IOException e) {
            return;
        }
        for (String line : lines) {
            String[] parts = line.split("\t", 2);
            if (parts.length < 2) {
                continue;
            }
            File f = new File(dir, parts[0]);
            if (f.exists()) {
                items.add(new ImageItem(parts[0], parts[1], f));
            }
        }
    }

    private void saveIndex() {
        StringBuilder sb = new StringBuilder();
        for (ImageItem it : items) {
            sb.append(it.file.getName()).append('\t').append(it.name).append('\n');
        }
        try {
            FileOutputStream fos = new FileOutputStream(new File(dir, "index.txt"));
            fos.write(sb.toString().getBytes("UTF-8"));
            fos.close();
        } catch (IOException e) {
            // ignore
        }
    }

    public ImageItem byId(String id) {
        if (id == null) {
            return null;
        }
        for (ImageItem it : items) {
            if (it.id.equals(id)) {
                return it;
            }
        }
        return null;
    }

    /** 导入一张图片，返回新条目；失败返回 null。 */
    public ImageItem add(Context ctx, Uri uri) {
        Bitmap bmp;
        try {
            bmp = decode(ctx, uri, MAX_SIDE);
        } catch (Exception e) {
            return null;
        }
        if (bmp == null) {
            return null;
        }
        String name = queryName(ctx, uri);
        String id = "img_" + System.currentTimeMillis() + "_" + items.size();
        File f = new File(dir, id + ".jpg");
        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(f);
            bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos);
            fos.flush();
        } catch (IOException e) {
            f.delete();
            bmp.recycle();
            return null;
        } finally {
            if (fos != null) {
                try {
                    fos.close();
                } catch (IOException ignored) {
                }
            }
        }
        bmp.recycle();
        ImageItem item = new ImageItem(id, name, f);
        items.add(item);
        saveIndex();
        return item;
    }

    public void remove(ImageItem it) {
        items.remove(it);
        if (it.file.exists()) {
            it.file.delete();
        }
        saveIndex();
    }

    public void clear() {
        for (ImageItem it : new ArrayList<>(items)) {
            if (it.file.exists()) {
                it.file.delete();
            }
        }
        items.clear();
        saveIndex();
    }

    public static String queryName(Context ctx, Uri uri) {
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null && !n.isEmpty()) {
                    return n;
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return "image";
    }

    public static Bitmap decode(Context ctx, Uri uri, int maxSide) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        InputStream is = ctx.getContentResolver().openInputStream(uri);
        if (is == null) {
            return null;
        }
        BitmapFactory.decodeStream(is, null, bounds);
        is.close();
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) {
            sample *= 2;
        }
        BitmapFactory.Options opt = new BitmapFactory.Options();
        opt.inSampleSize = sample;
        opt.inPreferredConfig = Bitmap.Config.ARGB_8888;
        is = ctx.getContentResolver().openInputStream(uri);
        Bitmap bmp = BitmapFactory.decodeStream(is, null, opt);
        if (is != null) {
            is.close();
        }
        if (bmp == null) {
            return null;
        }
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        int longer = Math.max(w, h);
        if (longer > maxSide) {
            float ratio = maxSide / (float) longer;
            Bitmap scaled = Bitmap.createScaledBitmap(bmp, Math.max(1, Math.round(w * ratio)),
                    Math.max(1, Math.round(h * ratio)), true);
            if (scaled != bmp) {
                bmp.recycle();
                bmp = scaled;
            }
        }
        return bmp;
    }
}
