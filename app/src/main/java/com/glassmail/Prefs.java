package com.glassmail;

import android.content.Context;
import android.content.SharedPreferences;

/** All settings, with their limits and defaults. */
final class Prefs {
    private Prefs() { }

    static final String FILE = "glassmail";
    static final String DRAFT_FILE = "glassmail_draft";

    static final String KEY_EMAIL = "email";
    static final String KEY_BOX = "box";
    static final String KEY_COUNT = "count";
    static final String KEY_INTERVAL = "interval2";
    static final String KEY_PREVIEW = "preview";
    static final String KEY_TINT = "tint";
    static final String KEY_PANEL_ALPHA = "panel_alpha";
    static final String KEY_ROW_TINT = "row_tint";
    static final String KEY_ROW_ALPHA = "row_alpha";
    static final String KEY_RADIUS = "radius";
    static final String KEY_SHEEN = "sheen";
    static final String KEY_EDGE = "edge";

    /** The old single text colour; still used as the starting colour for header, sender and subject. */
    static final String KEY_TEXT = "text";
    static final String KEY_HDR_COL = "hdr_col";
    static final String KEY_HDR_SIZE = "hdr_size";
    static final String KEY_SENDER_COL = "sender_col";
    static final String KEY_SENDER_SIZE = "sender_size";
    static final String KEY_SUBJECT_COL = "subject_col";
    static final String KEY_SUBJECT_SIZE = "subject_size";
    static final String KEY_PREVIEW_COL = "preview_col";
    static final String KEY_PREVIEW_SIZE = "preview_size";
    static final String KEY_DATE_COL = "date_col";
    static final String KEY_DATE_SIZE = "date_size";

    /** Bold / italic / underline for each part: a bit mask of STYLE_* values. */
    static final String KEY_HDR_STYLE = "hdr_style";
    static final String KEY_SENDER_STYLE = "sender_style";
    static final String KEY_SUBJECT_STYLE = "subject_style";
    static final String KEY_PREVIEW_STYLE = "preview_style";
    static final String KEY_DATE_STYLE = "date_style";
    static final String KEY_UNREAD_BOLD = "unread_bold";
    static final String KEY_HL_STYLE = "hl_style";
    static final String KEY_HL_COL = "hl_col";
    static final String KEY_HL_STRENGTH = "hl_strength";
    static final int STYLE_BOLD = 1;
    static final int STYLE_ITALIC = 2;
    static final int STYLE_UNDERLINE = 4;

    /** Every setting that goes through the Save button (not the account itself). */
    static final String[] SAVED_KEYS = {
            KEY_BOX, KEY_COUNT, KEY_INTERVAL, KEY_PREVIEW, KEY_TINT, KEY_PANEL_ALPHA, KEY_ROW_TINT,
            KEY_ROW_ALPHA, KEY_RADIUS, KEY_SHEEN, KEY_EDGE, KEY_TEXT, KEY_HDR_COL, KEY_HDR_SIZE, KEY_SENDER_COL,
            KEY_SENDER_SIZE, KEY_SUBJECT_COL, KEY_SUBJECT_SIZE, KEY_PREVIEW_COL, KEY_PREVIEW_SIZE, KEY_DATE_COL,
            KEY_DATE_SIZE, KEY_HDR_STYLE, KEY_SENDER_STYLE, KEY_SUBJECT_STYLE, KEY_PREVIEW_STYLE, KEY_DATE_STYLE,
            KEY_UNREAD_BOLD, KEY_HL_STYLE, KEY_HL_COL, KEY_HL_STRENGTH};

    /** Mailbox choices: shown name, and the IMAP search that picks them. */
    static final String[] BOX_NAMES = {"Primary", "Social", "Promotions", "Updates", "Forums", "Inbox", "Unread", "Starred"};
    static final String[] BOX_QUERIES = {
            "X-GM-RAW \"category:primary\"", "X-GM-RAW \"category:social\"",
            "X-GM-RAW \"category:promotions\"", "X-GM-RAW \"category:updates\"",
            "X-GM-RAW \"category:forums\"", "ALL", "UNSEEN", "FLAGGED"};

    static final int[] INTERVALS = {5, 10, 15, 30, 60, 120, 240};
    /** Index of 30 minutes. */
    static final int DEF_INTERVAL = 3;;
    /** How unread emails stand out. */
    static final String[] HL_NAMES = {"Off", "Colour fill", "Lift (shadow underneath)",
            "Colour fill and lift", "Glowing frame", "Glowing frame and colour fill", "Glowing frame and lift",
            "Glowing frame, colour fill and lift"};
    static final int HL_GLOW = 1;
    static final int HL_LIFT = 2;
    static final int HL_FRAME = 4;
    static final int DEF_HL = 4;

    static final int MIN_COUNT = 5;
    static final int MAX_COUNT = 30;

    static final int DEF_SOFT = 0xFFE6E6E6;

    static SharedPreferences get(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static SharedPreferences draft(Context c) {
        return c.getApplicationContext().getSharedPreferences(DRAFT_FILE, Context.MODE_PRIVATE);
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
        int hdrCol, senderCol, subjectCol, previewCol, dateCol;
        int hdrSize, senderSize, subjectSize, previewSize, dateSize;   // sp
        int hdrStyle, senderStyle, subjectStyle, previewStyle, dateStyle;   // STYLE_* masks
        boolean unreadBold;
        int hlStyle;        // bit flags: 1 colour fill, 2 lift, 4 glowing frame
        int hlCol;
        int hlStrength;     // 0-100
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
            int legacy = p.getInt(KEY_TEXT, 0xFFFFFFFF);
            l.hdrCol = p.getInt(KEY_HDR_COL, legacy) | 0xFF000000;
            l.senderCol = p.getInt(KEY_SENDER_COL, legacy) | 0xFF000000;
            l.subjectCol = p.getInt(KEY_SUBJECT_COL, legacy) | 0xFF000000;
            l.previewCol = p.getInt(KEY_PREVIEW_COL, DEF_SOFT) | 0xFF000000;
            l.dateCol = p.getInt(KEY_DATE_COL, DEF_SOFT) | 0xFF000000;
            l.hdrSize = clamp(p.getInt(KEY_HDR_SIZE, 20), 10, 32);
            l.senderSize = clamp(p.getInt(KEY_SENDER_SIZE, 16), 8, 28);
            l.subjectSize = clamp(p.getInt(KEY_SUBJECT_SIZE, 14), 8, 28);
            l.previewSize = clamp(p.getInt(KEY_PREVIEW_SIZE, 13), 8, 24);
            l.dateSize = clamp(p.getInt(KEY_DATE_SIZE, 12), 8, 20);
            l.hdrStyle = p.getInt(KEY_HDR_STYLE, 0);
            l.senderStyle = p.getInt(KEY_SENDER_STYLE, 0);
            l.subjectStyle = p.getInt(KEY_SUBJECT_STYLE, 0);
            l.previewStyle = p.getInt(KEY_PREVIEW_STYLE, 0);
            l.dateStyle = p.getInt(KEY_DATE_STYLE, 0);
            l.unreadBold = p.getBoolean(KEY_UNREAD_BOLD, true);
            l.hlStyle = clamp(p.getInt(KEY_HL_STYLE, DEF_HL), 0, 7);
            l.hlCol = p.getInt(KEY_HL_COL, 0xFF5AC8FA) | 0xFF000000;
            l.hlStrength = clamp(p.getInt(KEY_HL_STRENGTH, 80), 0, 100);
            l.preview = p.getBoolean(KEY_PREVIEW, true);
            int box = clamp(p.getInt(KEY_BOX, 0), 0, BOX_NAMES.length - 1);
            l.boxName = BOX_NAMES[box];
            return l;
        }
    }
}
