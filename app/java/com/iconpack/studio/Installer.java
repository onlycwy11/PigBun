package com.iconpack.studio;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;

/** 通过 PackageInstaller 会话安装生成的图标包（不需要 FileProvider）。 */
public final class Installer {

    public static final String ACTION_COMMIT = "com.iconpack.studio.INSTALL_COMMIT";
    public static final String EXTRA_STATUS = "status";

    private Installer() {
    }

    public static boolean canInstall(Context ctx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return ctx.getPackageManager().canRequestPackageInstalls();
        }
        return true;
    }

    public static void openPermissionSettings(Activity a) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + a.getPackageName()));
            try {
                a.startActivity(i);
            } catch (Exception ignored) {
            }
        }
    }

    public static void install(Activity a, File apk) throws IOException {
        PackageInstaller installer = a.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        int sessionId = installer.createSession(params);
        PackageInstaller.Session session = installer.openSession(sessionId);
        try {
            long size = apk.length();
            OutputStream os = session.openWrite("pack.apk", 0, size);
            FileInputStream fis = new FileInputStream(apk);
            try {
                byte[] buffer = new byte[65536];
                int n;
                while ((n = fis.read(buffer)) > 0) {
                    os.write(buffer, 0, n);
                }
                os.flush();
                session.fsync(os);
            } finally {
                try {
                    fis.close();
                } catch (IOException ignored) {
                }
                try {
                    os.close();
                } catch (IOException ignored) {
                }
            }

            Intent intent = new Intent(ACTION_COMMIT);
            intent.setPackage(a.getPackageName());
            int flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                flags |= android.app.PendingIntent.FLAG_MUTABLE;
            }
            android.app.PendingIntent pending =
                    android.app.PendingIntent.getBroadcast(a, sessionId, intent, flags);
            session.commit(pending.getIntentSender());
        } catch (Exception e) {
            session.abandon();
            if (e instanceof IOException) {
                throw (IOException) e;
            }
            throw new IOException(e);
        }
    }
}
