package com.glassmail;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

/** Invisible hop between a tap on the widget and Gmail: opens the tapped conversation, then closes itself. */
public class OpenMailActivity extends Activity {
    static final String EXTRA_THREAD = "thread";
    private static final String GMAIL = "com.google.android.gm";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            open();
        } catch (RuntimeException e) {
            CrashLog.record(this, "could not open the email", e);
        }
        finish();
    }

    private void open() {
        String thread = getIntent().getStringExtra(EXTRA_THREAD);
        String email = Prefs.get(this).getString(Prefs.KEY_EMAIL, "");
        if (thread == null || thread.isEmpty() || email.isEmpty()) {
            Intent launch = getPackageManager().getLaunchIntentForPackage(GMAIL);
            if (launch != null) {
                startActivity(launch);
            }
            return;
        }
        int mode = Prefs.get(this).getInt(Prefs.KEY_OPEN, Prefs.DEF_OPEN);
        String who = Uri.encode(email, "@");
        String base = "https://mail.google.com/mail/u/0/";
        if (mode == 3) {
            Intent launch = getPackageManager().getLaunchIntentForPackage(GMAIL);
            if (launch != null) {
                startActivity(launch);
            }
            return;
        }
        Uri uri;
        switch (mode) {
            case 0:   // the printable view: the conversation id is in the address, so Gmail's mobile site keeps it
                uri = Uri.parse(base + "?ui=2&view=pt&search=all&th=" + thread + "&authuser=" + who);
                break;
            case 1:
                uri = Uri.parse(base + "#all/" + thread);
                break;
            default:
                uri = Uri.parse("https://mail.google.com/mail/u/" + who + "/#all/" + thread);
                break;
        }
        try {
            if (mode == 0) {
                Intent b = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER);
                b.setData(uri);
                startActivity(b);
            } else {
                Intent v = new Intent(Intent.ACTION_VIEW, uri);
                v.setPackage(GMAIL);
                startActivity(v);
            }
        } catch (ActivityNotFoundException e) {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        }
    }
}
