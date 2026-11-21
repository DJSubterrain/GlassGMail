package com.glassmail;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/** Saves the details of a crash or internal error to a small file so it can be shown and shared. */
final class CrashLog {
    private static final String FILE = "last_error.txt";
    private static boolean installed;
    private static File file;

    private CrashLog() { }

    static synchronized void install(Context context) {
        if (installed) {
            return;
        }
        installed = true;
        file = new File(context.getApplicationContext().getFilesDir(), FILE);
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            write("CRASH on thread " + thread.getName(), error);
            if (previous != null) {
                previous.uncaughtException(thread, error);
            }
        });
    }

    /** Records an error that was caught, so it is not lost. */
    static void record(Context context, String where, Throwable error) {
        if (file == null) {
            file = new File(context.getApplicationContext().getFilesDir(), FILE);
        }
        write(where, error);
    }

    private static void write(String what, Throwable error) {
        try {
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            pw.println("Glass Mail " + what + " at " + new Date());
            pw.println("Device: " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL
                    + ", Android " + android.os.Build.VERSION.RELEASE + " (API " + android.os.Build.VERSION.SDK_INT + ")");
            error.printStackTrace(pw);
            pw.flush();
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(sw.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {
            // never let the recorder hide the real problem
        }
    }

    static String read(Context context) {
        File f = new File(context.getFilesDir(), FILE);
        if (!f.isFile()) {
            return null;
        }
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] data = new byte[(int) Math.min(f.length(), 6000)];
            int n = in.read(data);
            return n > 0 ? new String(data, 0, n, StandardCharsets.UTF_8) : null;
        } catch (Exception e) {
            return null;
        }
    }

    static void clear(Context context) {
        //noinspection ResultOfMethodCallIgnored
        new File(context.getFilesDir(), FILE).delete();
    }
}
