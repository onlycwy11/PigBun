package com.iconpack.studio;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/** 只读的分享出口：把 cache/share 下的文件以 content:// 形式交给别的应用（微信、QQ 等）。 */
public class ApkProvider extends ContentProvider {

    public static final String AUTHORITY = "com.iconpack.studio.files";

    public static File dir(Context ctx) {
        File d = new File(ctx.getCacheDir(), "share");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(resolve(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    /** 相册、QQ、微信这类接收方有时走 openAssetFile，一并兜住。 */
    @Override
    public android.content.res.AssetFileDescriptor openAssetFile(Uri uri, String mode)
            throws FileNotFoundException {
        File f = resolve(uri);
        ParcelFileDescriptor pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
        return new android.content.res.AssetFileDescriptor(pfd, 0, f.length());
    }

    private File resolve(Uri uri) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        if (name == null || name.length() == 0) {
            throw new FileNotFoundException("empty");
        }
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        File f = new File(dir(getContext()), name);
        if (!f.exists()) {
            throw new FileNotFoundException(name);
        }
        return f;
    }

    /**
     * QQ / 微信 分享前会来问「这个文件叫什么、多大」。
     * 以前这里返回 null，它们就判定成「没有文件」，所以要老实回答。
     */
    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        File f;
        try {
            f = resolve(uri);
        } catch (FileNotFoundException e) {
            return null;
        }
        String[] cols = projection != null ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor c = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.SIZE.equals(cols[i])) {
                row[i] = f.length();
            } else if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) {
                row[i] = f.getName();
            } else {
                row[i] = null;
            }
        }
        c.addRow(row);
        return c;
    }

    @Override
    public String getType(Uri uri) {
        String name = uri.getLastPathSegment();
        if (name != null) {
            String lower = name.toLowerCase(java.util.Locale.US);
            if (lower.endsWith(".png")) {
                return "image/png";
            }
            if (lower.endsWith(".txt")) {
                return "text/plain";
            }
        }
        return "application/vnd.android.package-archive";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
