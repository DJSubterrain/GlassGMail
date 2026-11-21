package com.glassmail;

import android.content.Context;
import android.content.SharedPreferences;

/** All settings, with their limits and defaults. */
final class Prefs {
    private Prefs() { }

    static final String FILE = "glassmail";

    static final String KEY_EMAIL = "email";
    static final String KEY_BOX = "box";
    static final String KEY_COUNT = "count";
    static final String KEY_INTERVAL = "interval";
    static final String KEY_PREVIEW = "preview";
    static final String KEY_TINT = "tint";
    static final String KEY_PANEL_ALPHA = "panel_alpha";
    static final String KEY_ROW_TINT = "row_tint";
    static final String KEY_ROW_ALPHA = "row_alpha";
    static final String KEY_RADIUS = "radius";
    static final String KEY_SHEEN = "sheen";
    static final String KEY_EDGE = "edge";
    static final String KEY_TEXT = "text";
    static final String KEY_TEXT_SIZE = "text_size";

    /** Mailbox choices: shown name, and the IMAP search that picks them. */
    static final String[] BOX_NAMES = {"Primary", "Social", "Promotions", "Updates", "Inbox", "Unread", "Starred"};
    static final String[] BOX_QUERIES = {
            "X-GM-RAW \"category:primary\"", "X-GM-RAW \"category:social\"",
            "X-GM-RAW \"category:promotions\"", "X-GM-RAW \"category:updates\"",
            "ALL", "UNSEEN", "FLAGGED"};

    static final int[] INTERVALS = {15, 30, 60, 120, 240};

    static final int MIN_COUNT = 5;
    static final int MAX_COUNT = 30;

    static SharedPreferences get(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** A frozen copy of the look settings, so drawing code reads one consistent set. */
    static final class Look {
        int tint;
        int panelAlpha;     // 0-100
        int rowTint;
        int rowAlpha;       // 0-100
        int radiusDp;       // 0-40
        int sheen;          // 0-100
        int edge;           // 0-100
        int text;
        int textSize;       // percent, 70-150
        boolean preview;
        String boxName;

        static Look load(SharedPreferences p) {
            Look l = new Look();
            l.tint = p.getInt(KEY_TINT, 0xFF8E939C);
            l.panelAlpha = clamp(p.getInt(KEY_PANEL_ALPHA, 45), 0, 100);
            l.rowTint = p.getInt(KEY_ROW_TINT, 0xFFFFFFFF);
            l.rowAlpha = clamp(p.getInt(KEY_ROW_ALPHA, 14), 0, 100);
            l.radiusDp = clamp(p.getInt(KEY_RADIUS, 28), 0, 40);
            l.sheen = clamp(p.getInt(KEY_SHEEN, 40), 0, 100);
            l.edge = clamp(p.getInt(KEY_EDGE, 50), 0, 100);
            l.text = p.getInt(KEY_TEXT, 0xFFFFFFFF);
            l.textSize = clamp(p.getInt(KEY_TEXT_SIZE, 100), 70, 150);
            l.preview = p.getBoolean(KEY_PREVIEW, true);
            int box = clamp(p.getInt(KEY_BOX, 0), 0, BOX_NAMES.length - 1);
            l.boxName = BOX_NAMES[box];
            return l;
        }
    }
}
