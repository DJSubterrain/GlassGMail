package com.glassmail;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Map;
import java.util.Objects;

/**
 * Sign-in, what to show, and how the glass looks. Changes to the look are kept as a draft (shown in the
 * preview) until Save is pressed; then they are copied to the real settings and the widget is redrawn.
 */
public class SettingsActivity extends Activity {
    private SharedPreferences real;
    private SharedPreferences prefs;      // the draft: every control reads and writes this
    private PreviewView preview;
    private LinearLayout page;
    private Button saveBtn;
    private TextView status;
    private EditText emailBox;
    private EditText passBox;
    private boolean building;
    private boolean configuring;

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        real = Prefs.get(this);
        prefs = Prefs.draft(this);
        if (savedInstanceState == null) {
            copyKeys(real, prefs);     // a fresh visit starts from what is saved; a rotation keeps the draft
        }

        // When opened by the launcher to set up a new widget, the widget only appears once we close.
        int widgetId = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId));
            configuring = true;
            if (!real.getString(Prefs.KEY_EMAIL, "").isEmpty() && !Vault.load(this).isEmpty()) {
                finishConfiguring();
                return;
            }
        }

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setFocusableInTouchMode(true);

        preview = new PreviewView(this, prefs);
        outer.addView(preview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(230)));

        ScrollView scroll = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(8), dp(16), dp(24));
        scroll.addView(page);
        outer.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackgroundColor(0xFFEDEDED);
        bar.setPadding(dp(12), dp(6), dp(12), dp(6));
        saveBtn = new Button(this);
        saveBtn.setAllCaps(false);
        saveBtn.setOnClickListener(v -> save());
        bar.addView(saveBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        outer.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(outer);

        building = true;
        buildAccount();
        buildMail();
        buildLook();
        buildText();
        buildAbout();
        building = false;
        updateSaveUi();
    }

    // ---- saving ---------------------------------------------------------------------------------

    private static void putAny(SharedPreferences.Editor e, String key, Object v) {
        if (v instanceof Integer) {
            e.putInt(key, (Integer) v);
        } else if (v instanceof Boolean) {
            e.putBoolean(key, (Boolean) v);
        } else if (v instanceof String) {
            e.putString(key, (String) v);
        }
    }

    /** Makes the saved-keys in {@code to} match {@code from} (a missing key means "default"). */
    private static void copyKeys(SharedPreferences from, SharedPreferences to) {
        Map<String, ?> src = from.getAll();
        SharedPreferences.Editor e = to.edit();
        for (String k : Prefs.SAVED_KEYS) {
            if (src.containsKey(k)) {
                putAny(e, k, src.get(k));
            } else {
                e.remove(k);
            }
        }
        e.apply();
    }

    private boolean isDirty() {
        Map<String, ?> a = prefs.getAll();
        Map<String, ?> b = real.getAll();
        for (String k : Prefs.SAVED_KEYS) {
            if (!Objects.equals(a.get(k), b.get(k))) {
                return true;
            }
        }
        return false;
    }

    private boolean differs(String key) {
        return !Objects.equals(prefs.getAll().get(key), real.getAll().get(key));
    }

    private void updateSaveUi() {
        if (saveBtn == null) {
            return;
        }
        if (isDirty()) {
            saveBtn.setText("Save changes");
            saveBtn.setEnabled(true);
            saveBtn.setTypeface(null, android.graphics.Typeface.BOLD);
            saveBtn.setBackgroundTintList(ColorStateList.valueOf(0xFF00897B));
            saveBtn.setTextColor(Color.WHITE);
        } else {
            saveBtn.setText("All changes saved ✓");
            saveBtn.setEnabled(false);
            saveBtn.setTypeface(null, android.graphics.Typeface.NORMAL);
            saveBtn.setBackgroundTintList(null);
            saveBtn.setTextColor(0xFF666666);
        }
    }

    /** Copies the draft to the saved settings and redraws the widget. */
    private void save() {
        boolean resync = differs(Prefs.KEY_BOX) || differs(Prefs.KEY_COUNT);
        boolean reschedule = differs(Prefs.KEY_INTERVAL);
        copyKeys(prefs, real);
        MailWidget.refreshAll(this);
        if (resync) {
            Syncer.async(this, null);
        }
        if (reschedule) {
            SyncJobService.schedule(this);
        }
        updateSaveUi();
        Toast.makeText(this, "Saved. Your widget has been updated.", Toast.LENGTH_SHORT).show();
    }

    /** Tells Android the widget is ready (it only appears once this screen closes) and draws it. */
    private void finishConfiguring() {
        MailWidget.refreshAll(this);
        Syncer.async(this, null);
        finish();
    }

    @Override
    public void onBackPressed() {
        if (saveBtn != null && isDirty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Save your changes?")
                    .setMessage("You have changes that are not saved yet.")
                    .setPositiveButton("Save", (d, w) -> {
                        save();
                        finish();
                    })
                    .setNegativeButton("Discard", (d, w) -> {
                        copyKeys(real, prefs);
                        finish();
                    })
                    .setNeutralButton("Keep editing", null)
                    .show();
            return;
        }
        super.onBackPressed();
    }

    // ---- small view helpers ---------------------------------------------------------------------

    private TextView heading(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(18);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        t.setPadding(0, dp(20), 0, dp(4));
        page.addView(t);
        return t;
    }

    private TextView note(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setAlpha(0.75f);
        t.setPadding(0, dp(2), 0, dp(6));
        page.addView(t);
        return t;
    }

    private Button button(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        page.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return b;
    }

    /** A setting changed: redraw the preview and update the Save button. */
    private void changed() {
        if (building) {
            return;
        }
        preview.invalidate();
        updateSaveUi();
    }

    /** A label, a slider and a number box that stay in step; edits the draft value of {@code key}. */
    private void slider(String labelFormat, String key, int min, int max, int def) {
        final TextView label = new TextView(this);
        label.setPadding(0, dp(10), 0, 0);
        page.addView(label);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        final SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        final EditText num = new EditText(this);
        num.setInputType(InputType.TYPE_CLASS_NUMBER);
        num.setSingleLine(true);
        num.setImeOptions(EditorInfo.IME_ACTION_DONE);
        num.setGravity(Gravity.CENTER);
        row.addView(bar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(num, new LinearLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(row);

        final int start = Prefs.clamp(prefs.getInt(key, def), min, max);
        final boolean[] guard = {false};
        final Runnable show = () -> {
            int v = bar.getProgress() + min;
            label.setText(String.format(labelFormat, v));
            guard[0] = true;
            if (!num.hasFocus() || !String.valueOf(v).equals(num.getText().toString())) {
                num.setText(String.valueOf(v));
            }
            guard[0] = false;
        };
        bar.setProgress(start - min);
        show.run();
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                show.run();
                if (fromUser) {
                    prefs.edit().putInt(key, p + min).apply();
                    changed();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) { }

            @Override
            public void onStopTrackingTouch(SeekBar sb) { }
        });
        final Runnable commit = () -> {
            if (guard[0]) {
                return;
            }
            try {
                int v = Prefs.clamp(Integer.parseInt(num.getText().toString().trim()), min, max);
                bar.setProgress(v - min);
                prefs.edit().putInt(key, v).apply();
                changed();
            } catch (NumberFormatException ignored) {
                // leave as is
            }
        };
        num.setOnEditorActionListener((v, action, e) -> {
            commit.run();
            num.clearFocus();
            return false;
        });
        num.setOnFocusChangeListener((v, focus) -> {
            if (!focus) {
                commit.run();
                show.run();
            }
        });
    }

    /** Bold / Italic / Underline tick boxes for one part of the text. */
    private void styleRow(String key) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final int[] bits = {Prefs.STYLE_BOLD, Prefs.STYLE_ITALIC, Prefs.STYLE_UNDERLINE};
        final String[] names = {"Bold", "Italic", "Underline"};
        final int start = prefs.getInt(key, 0);
        for (int i = 0; i < 3; i++) {
            final int bit = bits[i];
            CheckBox cb = new CheckBox(this);
            cb.setText(names[i]);
            cb.setChecked((start & bit) != 0);
            if (bit == Prefs.STYLE_BOLD) {
                cb.setTypeface(null, android.graphics.Typeface.BOLD);
            } else if (bit == Prefs.STYLE_ITALIC) {
                cb.setTypeface(null, android.graphics.Typeface.ITALIC);
            } else {
                cb.setPaintFlags(cb.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
            }
            cb.setOnCheckedChangeListener((b, on) -> {
                int cur = prefs.getInt(key, 0);
                prefs.edit().putInt(key, on ? (cur | bit) : (cur & ~bit)).apply();
                changed();
            });
            row.addView(cb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        page.addView(row);
    }

    private void colourRow(String title, String key, int def) {
        final Button b = new Button(this);
        b.setAllCaps(false);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        final Runnable paintIt = () -> {
            int col = prefs.getInt(key, def) | 0xFF000000;
            GradientDrawable sw = new GradientDrawable();
            sw.setColor(col);
            sw.setCornerRadius(dp(6));
            sw.setStroke(dp(1), 0x66808080);
            sw.setSize(dp(28), dp(28));
            b.setText(title + String.format("   #%06X", col & 0xFFFFFF));
            b.setCompoundDrawablesWithIntrinsicBounds(sw, null, null, null);
            b.setCompoundDrawablePadding(dp(12));
        };
        paintIt.run();
        b.setOnClickListener(v -> ColourDialog.show(this, title, prefs.getInt(key, def), col -> {
            prefs.edit().putInt(key, col | 0xFF000000).apply();
            paintIt.run();
            changed();
        }));
        page.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    // ---- sections -------------------------------------------------------------------------------

    private void buildAccount() {
        if (configuring) {
            Button add = button("Add widget to home screen", v -> {
                if (isDirty()) {
                    save();
                }
                finishConfiguring();
            });
            add.setTypeface(null, android.graphics.Typeface.BOLD);
            note("Sign in below first for the widget to show your emails, or add it now and sign in later.");
        }
        heading("Your Gmail account");
        note("Glass Mail reads your inbox over IMAP using a Google app password, so it never sees your real "
                + "Google password. You need 2-Step Verification switched on for your Google account, then "
                + "create an app password (any name, e.g. Glass Mail) and paste the 16 letters below.");
        button("Open Google's app password page…", v -> startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://myaccount.google.com/apppasswords"))));

        emailBox = new EditText(this);
        emailBox.setHint("Gmail address");
        emailBox.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        emailBox.setSingleLine(true);
        emailBox.setText(real.getString(Prefs.KEY_EMAIL, ""));
        page.addView(emailBox);

        passBox = new EditText(this);
        passBox.setHint(Vault.load(this).isEmpty() ? "App password" : "App password saved (type to replace)");
        passBox.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passBox.setSingleLine(true);
        page.addView(passBox);

        status = note("");
        button("Save and test sign-in", v -> signIn());
    }

    private void signIn() {
        String email = emailBox.getText().toString().trim();
        String pass = passBox.getText().toString();
        if (email.isEmpty()) {
            status.setText("Type your Gmail address first.");
            return;
        }
        try {
            real.edit().putString(Prefs.KEY_EMAIL, email).apply();
            if (!pass.trim().isEmpty()) {
                Vault.save(this, pass.replaceAll("\\s+", ""));
                passBox.setText("");
                passBox.setHint("App password saved (type to replace)");
            }
        } catch (IllegalStateException e) {
            status.setText(e.getMessage());
            return;
        }
        if (Vault.load(this).isEmpty()) {
            status.setText("Type the app password first.");
            return;
        }
        status.setText("Testing…");
        Syncer.async(this, (error, count) -> runOnUiThread(() -> {
            if (error.isEmpty()) {
                status.setText("Connected. " + count + " emails loaded. Sign-in saved.");
                SyncJobService.schedule(this);
            } else {
                status.setText(error);
            }
        }));
    }

    private Spinner spinner(String[] items, String key, int def) {
        final Spinner sp = new Spinner(this);
        sp.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items));
        sp.setSelection(Prefs.clamp(prefs.getInt(key, def), 0, items.length - 1));
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos != prefs.getInt(key, def)) {
                    prefs.edit().putInt(key, pos).apply();
                    changed();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> p) { }
        });
        page.addView(sp);
        return sp;
    }

    private void buildMail() {
        heading("What to show");
        spinner(Prefs.BOX_NAMES, Prefs.KEY_BOX, 0);
        note("Primary, Social, Promotions and Updates are Gmail's own tabs.");

        slider("Number of emails: %d", Prefs.KEY_COUNT, Prefs.MIN_COUNT, Prefs.MAX_COUNT, 12);

        final String[] labels = new String[Prefs.INTERVALS.length];
        for (int i = 0; i < labels.length; i++) {
            int m = Prefs.INTERVALS[i];
            labels[i] = "Refresh every " + (m < 60 ? m + " minutes" : (m / 60) + (m == 60 ? " hour" : " hours"));
        }
        spinner(labels, Prefs.KEY_INTERVAL, 1);
        note("Android decides the exact moment, to save battery, and won't refresh more often than every 15 "
                + "minutes. The refresh arrow on the widget updates it straight away.");

        CheckBox pv = new CheckBox(this);
        pv.setText("Show a preview of each email's text");
        pv.setChecked(prefs.getBoolean(Prefs.KEY_PREVIEW, true));
        pv.setOnCheckedChangeListener((b, on) -> {
            prefs.edit().putBoolean(Prefs.KEY_PREVIEW, on).apply();
            changed();
        });
        page.addView(pv);
        note("Web addresses in subjects and previews are shown as \"Link\".");

        heading("When you tap an email");
        spinner(Prefs.OPEN_NAMES, Prefs.KEY_OPEN, Prefs.DEF_OPEN);
        note("\"Print view\" opens the exact email in your browser. Your phone shows a print dialog over it: tap "
                + "Cancel and the email is there to read. (Gmail's normal page can't be linked to an email from a "
                + "phone browser.) The \"Gmail app\" choices ask the Gmail app to open the email; on some phones "
                + "that crashes Gmail. \"Just open Gmail\" opens Gmail's inbox and nothing else.");
    }

    private void buildLook() {
        heading("Glass look");
        note("Android widgets can't truly blur what is behind them, so this is a tinted, see-through panel with a "
                + "soft sheen and bright edge. It looks best over a colourful wallpaper.");
        colourRow("Panel tint", Prefs.KEY_TINT, 0xFF8E939C);
        slider("Panel opacity: %d%%", Prefs.KEY_PANEL_ALPHA, 0, 100, 45);
        colourRow("Email card tint", Prefs.KEY_ROW_TINT, 0xFFFFFFFF);
        slider("Email card opacity: %d%%", Prefs.KEY_ROW_ALPHA, 0, 100, 14);
        slider("Corner roundness: %d dp", Prefs.KEY_RADIUS, 0, 40, 28);
        slider("Glass sheen: %d%%", Prefs.KEY_SHEEN, 0, 100, 40);
        slider("Edge highlight: %d%%", Prefs.KEY_EDGE, 0, 100, 50);
    }

    private void buildText() {
        int legacy = real.getInt(Prefs.KEY_TEXT, 0xFFFFFFFF);
        heading("Text");
        note("Colour, size and style for each part of the widget. Sizes are in sp, the same units Android uses for text.");
        CheckBox ub = new CheckBox(this);
        ub.setText("Show unread emails in bold");
        ub.setChecked(prefs.getBoolean(Prefs.KEY_UNREAD_BOLD, true));
        ub.setOnCheckedChangeListener((b, on) -> {
            prefs.edit().putBoolean(Prefs.KEY_UNREAD_BOLD, on).apply();
            changed();
        });
        page.addView(ub);
        colourRow("Header colour (title and icons)", Prefs.KEY_HDR_COL, legacy);
        slider("Header size: %d sp", Prefs.KEY_HDR_SIZE, 10, 32, 20);
        styleRow(Prefs.KEY_HDR_STYLE);
        colourRow("Sender colour", Prefs.KEY_SENDER_COL, legacy);
        slider("Sender size: %d sp", Prefs.KEY_SENDER_SIZE, 8, 28, 16);
        styleRow(Prefs.KEY_SENDER_STYLE);
        colourRow("Subject colour", Prefs.KEY_SUBJECT_COL, legacy);
        slider("Subject size: %d sp", Prefs.KEY_SUBJECT_SIZE, 8, 28, 14);
        styleRow(Prefs.KEY_SUBJECT_STYLE);
        colourRow("Preview text colour", Prefs.KEY_PREVIEW_COL, Prefs.DEF_SOFT);
        slider("Preview text size: %d sp", Prefs.KEY_PREVIEW_SIZE, 8, 24, 13);
        styleRow(Prefs.KEY_PREVIEW_STYLE);
        colourRow("Date colour (and paperclip)", Prefs.KEY_DATE_COL, Prefs.DEF_SOFT);
        slider("Date size: %d sp", Prefs.KEY_DATE_SIZE, 8, 20, 12);
        styleRow(Prefs.KEY_DATE_STYLE);
        button("Reset the look and text to defaults", v -> {
            SharedPreferences.Editor e = prefs.edit();
            for (String k : new String[]{Prefs.KEY_TINT, Prefs.KEY_PANEL_ALPHA, Prefs.KEY_ROW_TINT, Prefs.KEY_ROW_ALPHA,
                    Prefs.KEY_RADIUS, Prefs.KEY_SHEEN, Prefs.KEY_EDGE, Prefs.KEY_TEXT, Prefs.KEY_HDR_COL,
                    Prefs.KEY_HDR_SIZE, Prefs.KEY_SENDER_COL, Prefs.KEY_SENDER_SIZE, Prefs.KEY_SUBJECT_COL,
                    Prefs.KEY_SUBJECT_SIZE, Prefs.KEY_PREVIEW_COL, Prefs.KEY_PREVIEW_SIZE, Prefs.KEY_DATE_COL,
                    Prefs.KEY_DATE_SIZE, Prefs.KEY_HDR_STYLE, Prefs.KEY_SENDER_STYLE, Prefs.KEY_SUBJECT_STYLE,
                    Prefs.KEY_PREVIEW_STYLE, Prefs.KEY_DATE_STYLE, Prefs.KEY_UNREAD_BOLD}) {
                e.remove(k);
            }
            e.apply();
            recreate();   // keeps the draft, so Save is still needed to apply the reset
        });
    }

    private void buildAbout() {
        heading("Problems");
        final String report = CrashLog.read(this);
        if (report == null) {
            note("No errors have been recorded.");
        } else {
            TextView t = note(report);
            t.setTextSize(11);
            t.setTextIsSelectable(true);
            button("Share this error report", v -> {
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType("text/plain");
                send.putExtra(Intent.EXTRA_TEXT, report);
                startActivity(Intent.createChooser(send, "Share error report"));
            });
            button("Clear the error report", v -> {
                CrashLog.clear(this);
                recreate();
            });
        }

        note("Last widget refresh: " + real.getString("last_run", "none yet"));

        heading("Email link test");
        note("Shows the web addresses Glass Mail would use for your newest email. Copy one and paste it into a "
                + "browser on a computer where you're signed in to Gmail. If it opens the right email there, the "
                + "address is correct and the phone's browser is what ignores it.");
        MailCache.Snapshot snap = MailCache.load(this);
        final String account = real.getString(Prefs.KEY_EMAIL, "");
        if (snap.mails.isEmpty() || snap.mails.get(0).thread.isEmpty() || account.isEmpty()) {
            note("No email loaded yet.");
        } else {
            final String th = snap.mails.get(0).thread;
            final String[] links = {
                    "https://mail.google.com/mail/u/0/#all/" + th,
                    "https://mail.google.com/mail/u/0/?ui=2&view=pt&search=all&th=" + th,
                    "https://mail.google.com/mail/u/0/h/?&v=c&th=" + th};
            final String[] names = {"Standard", "Print view", "Basic view"};
            for (int i = 0; i < links.length; i++) {
                TextView t = note(names[i] + ": " + links[i]);
                t.setTextSize(11);
                t.setTextIsSelectable(true);
                final String link = links[i];
                final String name = names[i];
                button("Copy the " + name.toLowerCase() + " link", v -> {
                    android.content.ClipboardManager cm =
                            (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("Gmail link", link));
                    Toast.makeText(this, "Link copied.", Toast.LENGTH_SHORT).show();
                });
            }
            note("Newest email: \"" + snap.mails.get(0).subject + "\" from " + snap.mails.get(0).from);
        }

        heading("Privacy");
        note("Your app password is stored encrypted on this phone only. Emails are downloaded to a small cache on "
                + "this phone for the widget to draw. Nothing is sent anywhere except to Gmail itself. You can "
                + "revoke the app password at any time on Google's app password page.");
        button("Sign out and clear everything from this phone", v -> {
            Vault.save(this, "");
            real.edit().remove(Prefs.KEY_EMAIL).apply();
            MailCache.clear(this);
            emailBox.setText("");
            passBox.setHint("App password");
            status.setText("Signed out.");
            MailWidget.refreshAll(this);
            Toast.makeText(this, "Signed out.", Toast.LENGTH_SHORT).show();
        });
        String version = "?";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
            // shown as ?
        }
        heading("About");
        note("Glass Mail version " + version);
    }
}
