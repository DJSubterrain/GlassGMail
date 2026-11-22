package com.glassmail;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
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

    /**
     * Opens the conversation the same way Gmail's own widget does: Gmail's main screen, given a
     * content address that names the account and the conversation (its decimal thread id).
     */
    private boolean openDirect(String email, String threadHex) {
        try {
            String decimal = new java.math.BigInteger(threadHex, 16).toString();
            Uri data = Uri.parse("content://com.google.android.gm.sapi/" + email + "/conversation/%23thread-f%3A"
                    + decimal + "?account_type=com.google");
            Intent d = new Intent(Intent.ACTION_VIEW);
            d.setDataAndType(data, "application/gmail-ls");
            d.setComponent(new ComponentName(GMAIL, "com.google.android.gm.ConversationListActivityGmail"));
            d.setFlags(0x1000c000);   // the same flags Gmail's widget uses
            startActivity(d);
            return true;
        } catch (ActivityNotFoundException | SecurityException | NumberFormatException e) {
            return false;
        }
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
        if (mode == 2) {
            Intent launch = getPackageManager().getLaunchIntentForPackage(GMAIL);
            if (launch != null) {
                startActivity(launch);
            }
            return;
        }
        if (mode == 0 && openDirect(email, thread)) {
            return;
        }
        // The print view in the browser (also the fallback if Gmail would not take the direct request).
        String who = Uri.encode(email, "@");
        Uri uri = Uri.parse("https://mail.google.com/mail/u/0/?ui=2&view=pt&search=all&th=" + thread + "&authuser=" + who);
        try {
            Intent b = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER);
            b.setData(uri);
            startActivity(b);
        } catch (ActivityNotFoundException e) {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        }
    }
}
