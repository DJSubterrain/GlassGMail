package com.glassmail;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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

/** Sign-in, what to show, and how the glass looks. */
public class SettingsActivity extends Activity {
    private SharedPreferences prefs;
    private PreviewView preview;
    private LinearLayout page;
    private TextView status;
    private EditText emailBox;
    private EditText passBox;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable redraw = () -> MailWidget.refreshAll(this);
    private final Runnable resync = () -> Syncer.async(this, null);
    private boolean building;
    private boolean configuring;

    /** Tells Android the widget is ready (it only appears once this screen closes) and draws it. */
    private void finishConfiguring() {
        MailWidget.refreshAll(this);
        Syncer.async(this, null);
        finish();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = Prefs.get(this);

        // When opened by the launcher to configure a new widget, accept it straight away.
        int widgetId = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId));
            configuring = true;
            // Already signed in: nothing to ask, so finish and let the widget be added. (The settings can
            // be opened any time from the envelope icon on the widget or from the app icon.)
            if (!prefs.getString(Prefs.KEY_EMAIL, "").isEmpty() && !Vault.load(this).isEmpty()) {
                finishConfiguring();
                return;
            }
        }

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setFocusableInTouchMode(true);

        preview = new PreviewView(this);
        outer.addView(preview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(250)));

        ScrollView scroll = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(8), dp(16), dp(32));
        scroll.addView(page);
        outer.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(outer);

        building = true;
        buildAccount();
        buildMail();
        buildLook();
        buildAbout();
        building = false;
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(redraw);
        MailWidget.refreshAll(this);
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

    /** The look has changed: redraw the preview now and the real widget shortly after. */
    private void changed(boolean needsResync) {
        if (building) {
            return;
        }
        preview.invalidate();
        handler.removeCallbacks(redraw);
        handler.postDelayed(redraw, 300);
        if (needsResync) {
            handler.removeCallbacks(resync);
            handler.postDelayed(resync, 1200);
        }
    }

    /** A label, a slider and a number box that stay in step; saves to {@code key}. */
    private void slider(String labelFormat, String key, int min, int max, int def, String unit) {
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
                    changed(key.equals(Prefs.KEY_COUNT));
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
                changed(key.equals(Prefs.KEY_COUNT));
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
            changed(false);
        }));
        page.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    // ---- sections -------------------------------------------------------------------------------

    private void buildAccount() {
        if (configuring) {
            Button add = button("Add widget to home screen", v -> finishConfiguring());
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
        emailBox.setText(prefs.getString(Prefs.KEY_EMAIL, ""));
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
            prefs.edit().putString(Prefs.KEY_EMAIL, email).apply();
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
                status.setText("Connected. " + count + " emails loaded.");
                SyncJobService.schedule(this);
            } else {
                status.setText(error);
            }
        }));
    }

    private void buildMail() {
        heading("What to show");
        final Spinner box = new Spinner(this);
        box.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, Prefs.BOX_NAMES));
        box.setSelection(Prefs.clamp(prefs.getInt(Prefs.KEY_BOX, 0), 0, Prefs.BOX_NAMES.length - 1));
        box.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos != prefs.getInt(Prefs.KEY_BOX, 0)) {
                    prefs.edit().putInt(Prefs.KEY_BOX, pos).apply();
                    changed(true);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> p) { }
        });
        page.addView(box);
        note("Primary, Social, Promotions and Updates are Gmail's own tabs.");

        slider("Number of emails: %d", Prefs.KEY_COUNT, Prefs.MIN_COUNT, Prefs.MAX_COUNT, 12, "");

        final String[] labels = new String[Prefs.INTERVALS.length];
        for (int i = 0; i < labels.length; i++) {
            int m = Prefs.INTERVALS[i];
            labels[i] = "Refresh every " + (m < 60 ? m + " minutes" : (m / 60) + (m == 60 ? " hour" : " hours"));
        }
        final Spinner interval = new Spinner(this);
        interval.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
        interval.setSelection(Prefs.clamp(prefs.getInt(Prefs.KEY_INTERVAL, 1), 0, labels.length - 1));
        interval.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos != prefs.getInt(Prefs.KEY_INTERVAL, 1)) {
                    prefs.edit().putInt(Prefs.KEY_INTERVAL, pos).apply();
                    SyncJobService.schedule(SettingsActivity.this);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> p) { }
        });
        page.addView(interval);
        note("Android decides the exact moment, to save battery, and won't refresh more often than every 15 "
                + "minutes. The refresh arrow on the widget updates it straight away.");

        CheckBox pv = new CheckBox(this);
        pv.setText("Show a preview of each email's text");
        pv.setChecked(prefs.getBoolean(Prefs.KEY_PREVIEW, true));
        pv.setOnCheckedChangeListener((b, on) -> {
            prefs.edit().putBoolean(Prefs.KEY_PREVIEW, on).apply();
            changed(false);
        });
        page.addView(pv);
    }

    private void buildLook() {
        heading("Glass look");
        note("Android widgets can't truly blur what is behind them, so this is a tinted, see-through panel with a "
                + "soft sheen and bright edge. It looks best over a colourful wallpaper.");
        colourRow("Panel tint", Prefs.KEY_TINT, 0xFF8E939C);
        slider("Panel opacity: %d%%", Prefs.KEY_PANEL_ALPHA, 0, 100, 45, "%");
        colourRow("Email card tint", Prefs.KEY_ROW_TINT, 0xFFFFFFFF);
        slider("Email card opacity: %d%%", Prefs.KEY_ROW_ALPHA, 0, 100, 14, "%");
        slider("Corner roundness: %d dp", Prefs.KEY_RADIUS, 0, 40, 28, "dp");
        slider("Glass sheen: %d%%", Prefs.KEY_SHEEN, 0, 100, 40, "%");
        slider("Edge highlight: %d%%", Prefs.KEY_EDGE, 0, 100, 50, "%");
        colourRow("Text colour", Prefs.KEY_TEXT, 0xFFFFFFFF);
        slider("Text size: %d%%", Prefs.KEY_TEXT_SIZE, 70, 150, 100, "%");
        button("Reset the look to defaults", v -> {
            SharedPreferences.Editor e = prefs.edit();
            for (String k : new String[]{Prefs.KEY_TINT, Prefs.KEY_PANEL_ALPHA, Prefs.KEY_ROW_TINT, Prefs.KEY_ROW_ALPHA,
                    Prefs.KEY_RADIUS, Prefs.KEY_SHEEN, Prefs.KEY_EDGE, Prefs.KEY_TEXT, Prefs.KEY_TEXT_SIZE}) {
                e.remove(k);
            }
            e.apply();
            recreate();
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

        heading("Privacy");
        note("Your app password is stored encrypted on this phone only. Emails are downloaded to a small cache on "
                + "this phone for the widget to draw. Nothing is sent anywhere except to Gmail itself. You can "
                + "revoke the app password at any time on Google's app password page.");
        button("Sign out and clear everything from this phone", v -> {
            Vault.save(this, "");
            prefs.edit().remove(Prefs.KEY_EMAIL).apply();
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
