package com.iconpack.studio;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.StringWriter;

/**
 * 记录上一次崩溃的堆栈到应用私有目录，下次启动时弹窗展示。
 * 方便没有电脑/没有 adb 的情况下定位问题。
 */
public final class CrashLog {

    private CrashLog() {
    }

    private static File file(Context ctx) {
        return new File(ctx.getFilesDir(), "last_crash.txt");
    }

    public static void install(final Context ctx) {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable ex) {
                try {
                    StringWriter sw = new StringWriter();
                    sw.write("thread=" + thread.getName() + "\n");
                    ex.printStackTrace(new PrintWriter(sw));
                    FileOutputStream fos = new FileOutputStream(file(ctx));
                    fos.write(sw.toString().getBytes("UTF-8"));
                    fos.close();
                } catch (Throwable ignored) {
                    // 记录失败也不能再抛
                }
                if (prev != null) {
                    prev.uncaughtException(thread, ex);
                } else {
                    android.os.Process.killProcess(android.os.Process.myPid());
                }
            }
        });
    }

    /** 读取并清空上次的崩溃记录，没有则返回 null。 */
    public static String take(Context ctx) {
        File f = file(ctx);
        if (!f.exists()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            String line;
            int count = 0;
            while ((line = r.readLine()) != null && count < 60) {
                sb.append(line).append('\n');
                count++;
            }
            r.close();
        } catch (Throwable ignored) {
            return null;
        } finally {
            f.delete();
        }
        return sb.toString();
    }
}
