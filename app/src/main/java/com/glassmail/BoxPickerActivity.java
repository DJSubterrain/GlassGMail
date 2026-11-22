package com.glassmail;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.ListView;

/** A small pop-up opened from the widget title to switch between Primary, Social, Updates and so on. */
public class BoxPickerActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("Show");
        final SharedPreferences real = Prefs.get(this);
        int cur = Prefs.clamp(real.getInt(Prefs.KEY_BOX, 0), 0, Prefs.BOX_NAMES.length - 1);
        ListView list = new ListView(this);
        list.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
        list.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_single_choice, Prefs.BOX_NAMES));
        list.setItemChecked(cur, true);
        list.setOnItemClickListener((parent, view, pos, id) -> {
            boolean changed = pos != cur;
            real.edit().putInt(Prefs.KEY_BOX, pos).apply();
            Prefs.draft(this).edit().putInt(Prefs.KEY_BOX, pos).apply();
            if (changed) {
                MailCache.clear(this);   // never show the old tab's emails under the new tab's name
                Syncer.setBusy(true);   // starts the light sweeping down the widget
                MailWidget.refreshSoon(this);
                final android.content.Context app = getApplicationContext();
                Syncer.asyncManual(app, () -> MailWidget.refreshSoon(app));
            }
            finish();
        });
        setContentView(list);
    }
}
