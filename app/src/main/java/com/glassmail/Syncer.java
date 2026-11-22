package com.glassmail;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.Executors;

/** Downloads the newest emails and tells the widget. */
final class Syncer {
    private Syncer() { }

    private static final ExecutorService POOL = Executors.newSingleThreadExecutor();

    private static volatile boolean busy;

    /** True while a refresh asked for with the widget's arrow is under way (the arrow spins). */
    static boolean isBusy() {
        return busy;
    }

    static void setBusy(boolean b) {
        busy = b;
    }

    /**
     * A refresh the person asked for: the arrow spins until it is done, and for at least a moment so the
     * tap always visibly does something.
     */
    static void asyncManual(Context c, Runnable after) {
        final Context app = c.getApplicationContext();
        busy = true;
        // Its own thread, so the spinner can always be switched off, whatever the download is doing.
        new Thread(() -> {
            long start = System.currentTimeMillis();
            String result;
            try {
                Future<String> job = POOL.submit(() -> run(app));
                try {
                    String error = job.get(25, TimeUnit.SECONDS);
                    result = error.isEmpty() ? "OK" : error;
                } catch (TimeoutException e) {
                    result = "Gmail did not answer within 25 seconds.";
                    MailCache.saveError(app, result);
                } catch (Exception e) {
                    result = "Error: " + e;
                    CrashLog.record(app, "refresh error", e);
                }
            } catch (Throwable t) {
                result = "Error: " + t;
                CrashLog.record(app, "refresh error", t);
            }
            long left = 0 - (System.currentTimeMillis() - start);
            if (left > 0) {
                try {
                    Thread.sleep(left);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            }
            busy = false;
            Prefs.get(app).edit().putString("last_run", new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
                    .format(new java.util.Date()) + ", took " + (System.currentTimeMillis() - start) + " ms: " + result).apply();
            MailWidget.refreshAll(app);
            try {
                Thread.sleep(800);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            MailWidget.refreshAll(app);   // a second redraw, in case the first was dropped
            if (after != null) {
                after.run();
            }
        }, "glassmail-refresh").start();
    }

    interface Done {
        void finished(String error, int count);
    }

    /** Runs a refresh in the background; {@code done} (if any) is called on the worker thread. */
    static void async(Context c, Done done) {
        final Context app = c.getApplicationContext();
        POOL.execute(() -> {
            String error = run(app);
            try {
                Thread.sleep(700);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            MailWidget.refreshAll(app);   // a second redraw, in case the launcher dropped the first
            if (done != null) {
                done.finished(error, MailCache.load(app).mails.size());
            }
        });
    }

    /** Does a refresh now (call off the main thread). Returns an error message, or "" on success. */
    static synchronized String run(Context c) {
        SharedPreferences p = Prefs.get(c);
        String email = p.getString(Prefs.KEY_EMAIL, "").trim();
        String password = Vault.load(c).replaceAll("\\s+", "");
        String error = "";
        boolean superseded = false;
        if (email.isEmpty() || password.isEmpty()) {
            error = "Open Glass Mail settings and sign in.";
            MailCache.clear(c);
            MailCache.saveError(c, error);
        } else {
            int box = Prefs.clamp(p.getInt(Prefs.KEY_BOX, 0), 0, Prefs.BOX_QUERIES.length - 1);
            int count = Prefs.clamp(p.getInt(Prefs.KEY_COUNT, 12), Prefs.MIN_COUNT, Prefs.MAX_COUNT);
            try (ImapClient imap = ImapClient.connect("imap.gmail.com", 993)) {
                imap.login(email, password);
                List<ImapClient.Mail> mails = imap.newest(Prefs.BOX_QUERIES[box], count, email, 160);
                int boxNow = Prefs.clamp(p.getInt(Prefs.KEY_BOX, 0), 0, Prefs.BOX_QUERIES.length - 1);
                if (boxNow == box) {
                    MailCache.save(c, mails, "");
                } else {
                    superseded = true;
                }   // otherwise the tab was switched meanwhile; the refresh that switch started will fill it
            } catch (ImapClient.ImapException e) {
                error = e.getMessage();
            } catch (IOException e) {
                error = "Could not reach Gmail. Check your connection.";
            } catch (Throwable t) {
                CrashLog.record(c, "sync error", t);
                error = "Internal error: " + t.getClass().getSimpleName()
                        + (t.getMessage() == null ? "" : " - " + t.getMessage());
            }
            if (!error.isEmpty()) {
                MailCache.saveError(c, error);
            }
        }
        if (!superseded) {
            busy = false;   // the emails are in: take the light away in the same redraw that shows them
        }
        MailWidget.refreshAll(c);
        return error;
    }
}
