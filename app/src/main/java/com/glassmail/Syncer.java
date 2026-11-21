package com.glassmail;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Downloads the newest emails and tells the widget. */
final class Syncer {
    private Syncer() { }

    private static final ExecutorService POOL = Executors.newSingleThreadExecutor();

    interface Done {
        void finished(String error, int count);
    }

    /** Runs a refresh in the background; {@code done} (if any) is called on the worker thread. */
    static void async(Context c, Done done) {
        final Context app = c.getApplicationContext();
        POOL.execute(() -> {
            String error = run(app);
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
                MailCache.save(c, mails, "");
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
        MailWidget.refreshAll(c);
        return error;
    }
}
