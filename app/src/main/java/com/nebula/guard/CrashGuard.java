package com.nebula.guard;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 崩溃兜底：把最后一次崩溃写进私有目录，下次启动时读取并提示，不上传。 */
public final class CrashGuard {

    private static final String DIR = "crash";
    private static final String FILE = "last.txt";
    private static Thread.UncaughtExceptionHandler previous;
    private static Context app;

    private CrashGuard() {}

    public static void install(Context ctx) {
        if (app != null) return;
        app = ctx.getApplicationContext();
        previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try { write(t, e); } catch (Throwable ignored) {}
            if (previous != null) previous.uncaughtException(t, e);
        });
    }

    private static void write(Thread t, Throwable e) throws Exception {
        File dir = new File(app.getFilesDir(), DIR);
        if (!dir.exists() && !dir.mkdirs()) return;
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        pw.println("时间：" + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(new Date()));
        pw.println("版本：" + BuildConfig.VERSION_NAME + "（" + BuildConfig.VERSION_CODE + "）");
        pw.println("机型：" + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL
                + " / Android " + android.os.Build.VERSION.RELEASE);
        pw.println("线程：" + t.getName());
        pw.println();
        e.printStackTrace(pw);
        pw.flush();
        try (FileOutputStream out = new FileOutputStream(new File(dir, FILE))) {
            out.write(sw.toString().getBytes("UTF-8"));
        }
    }

    public static String lastCrash(Context ctx) {
        File f = new File(ctx.getApplicationContext().getFilesDir(), DIR + "/" + FILE);
        if (!f.isFile()) return null;
        try {
            byte[] buf = new byte[(int) Math.min(f.length(), 20000)];
            try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
                int read = in.read(buf);
                return read <= 0 ? null : new String(buf, 0, read, "UTF-8");
            }
        } catch (Throwable t) {
            return null;
        }
    }

    public static void clear(Context ctx) {
        File f = new File(ctx.getApplicationContext().getFilesDir(), DIR + "/" + FILE);
        if (f.isFile()) f.delete();
    }
}
