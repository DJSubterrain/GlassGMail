package com.glassmail;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** The last downloaded emails, kept on the phone so the widget can draw without waiting for the network. */
final class MailCache {
    private MailCache() { }

    private static final String FILE = "mail_cache.json";

    static final class Snapshot {
        final List<ImapClient.Mail> mails = new ArrayList<>();
        String error = "";
        long synced;
    }

    static synchronized void save(Context c, List<ImapClient.Mail> mails, String error) {
        try {
            JSONObject root = new JSONObject();
            JSONArray arr = new JSONArray();
            for (ImapClient.Mail m : mails) {
                JSONObject o = new JSONObject();
                o.put("uid", m.uid);
                o.put("from", m.from);
                o.put("subject", m.subject);
                o.put("preview", m.preview);
                o.put("date", m.date);
                o.put("unread", m.unread);
                o.put("att", m.attachment);
                o.put("thr", m.thread);
                arr.put(o);
            }
            root.put("mails", arr);
            root.put("error", error == null ? "" : error);
            root.put("synced", System.currentTimeMillis());
            try (FileOutputStream out = new FileOutputStream(new File(c.getFilesDir(), FILE))) {
                out.write(root.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
            // the widget just shows what it had
        }
    }

    /** Keeps the old emails but records why the last refresh failed. */
    static synchronized void saveError(Context c, String error) {
        Snapshot old = load(c);
        save(c, old.mails, error);
    }

    static synchronized Snapshot load(Context c) {
        Snapshot s = new Snapshot();
        File f = new File(c.getFilesDir(), FILE);
        if (!f.isFile()) {
            return s;
        }
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] data = new byte[(int) f.length()];
            int n = 0;
            while (n < data.length) {
                int r = in.read(data, n, data.length - n);
                if (r < 0) {
                    break;
                }
                n += r;
            }
            JSONObject root = new JSONObject(new String(data, 0, n, StandardCharsets.UTF_8));
            s.error = root.optString("error", "");
            s.synced = root.optLong("synced", 0);
            JSONArray arr = root.optJSONArray("mails");
            for (int i = 0; arr != null && i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                ImapClient.Mail m = new ImapClient.Mail();
                m.uid = o.optLong("uid");
                m.from = o.optString("from");
                m.subject = o.optString("subject");
                m.preview = o.optString("preview");
                m.date = o.optLong("date");
                m.unread = o.optBoolean("unread");
                m.attachment = o.optBoolean("att");
                m.thread = o.optString("thr");
                s.mails.add(m);
            }
        } catch (java.io.IOException | JSONException ignored) {
            // an unreadable cache is the same as an empty one
        }
        return s;
    }

    static synchronized void clear(Context c) {
        //noinspection ResultOfMethodCallIgnored
        new File(c.getFilesDir(), FILE).delete();
    }
}
