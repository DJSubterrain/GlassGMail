package com.glassmail;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

/** The home-screen widget: a glass panel with a header and a scrolling list of emails. */
public class MailWidget extends AppWidgetProvider {
    static final String ACTION_TICK = "com.glassmail.TICK";

    @Override
    public void onUpdate(Context context, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) {
            mgr.updateAppWidget(id, safeBuild(context, mgr, id));
        }
        mgr.notifyAppWidgetViewDataChanged(ids, R.id.list);
        SyncJobService.schedule(context);
        if (System.currentTimeMillis() - MailCache.load(context).synced > 10 * 60_000L) {
            Syncer.async(context, null);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager mgr, int id, Bundle newOptions) {
        mgr.updateAppWidget(id, safeBuild(context, mgr, id));
    }

    @Override
    public void onEnabled(Context context) {
        SyncJobService.schedule(context);
        Syncer.async(context, null);
    }

    @Override
    public void onDisabled(Context context) {
        SyncJobService.cancel(context);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (ACTION_TICK.equals(intent.getAction())) {
            final PendingResult pending = goAsync();
            Syncer.async(context, (error, count) -> {
                SyncJobService.schedule(context);
                pending.finish();
            });
            return;
        }
        super.onReceive(context, intent);
    }

    /**
     * Redraws now and again a few times over the next seconds. Some launchers drop a redraw that arrives
     * while they are busy (for instance right after a pop-up closes), and this makes sure the last
     * one gets through.
     */
    static void refreshSoon(Context context) {
        final Context app = context.getApplicationContext();
        refreshAll(app);
        android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        for (long delay : new long[] {1200, 3000, 6000, 10000}) {
            h.postDelayed(() -> refreshAll(app), delay);
        }
    }

    /** Redraws every copy of the widget with the current settings and emails. */
    static void refreshAll(Context context) {
        Context app = context.getApplicationContext();
        AppWidgetManager mgr = AppWidgetManager.getInstance(app);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(app, MailWidget.class));
        if (ids.length == 0) {
            return;
        }
        for (int id : ids) {
            mgr.updateAppWidget(id, safeBuild(app, mgr, id));
        }
        mgr.notifyAppWidgetViewDataChanged(ids, R.id.list);
        // Some launchers ignore a full redraw that arrives while the list is reloading, so the title
        // (which tab is showing) is also sent on its own.
        try {
            Prefs.Look look = Prefs.Look.load(Prefs.get(app));
            RemoteViews title = new RemoteViews(app.getPackageName(), R.layout.widget_mail);
            title.setTextViewText(R.id.hdr_title, TextStyles.apply(look.boxName + " \u25BE", look.hdrStyle, false));
            title.setViewVisibility(R.id.flare, Syncer.isBusy() ? View.VISIBLE : View.GONE);
            mgr.partiallyUpdateAppWidget(ids, title);
        } catch (RuntimeException e) {
            CrashLog.record(app, "title update", e);
        }
    }

    private static Intent gmailIntent(Context c) {
        Intent launch = c.getPackageManager().getLaunchIntentForPackage("com.google.android.gm");
        if (launch == null) {
            launch = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL);
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return launch;
    }

    private static RemoteViews safeBuild(Context c, AppWidgetManager mgr, int id) {
        try {
            return build(c, mgr, id);
        } catch (Throwable t) {
            CrashLog.record(c, "widget drawing error", t);
            RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget_mail);
            rv.setTextViewText(R.id.empty, "Widget error: " + t.getClass().getSimpleName()
                    + ". Open Glass Mail to see details.");
            rv.setTextColor(R.id.empty, 0xFFFFFFFF);
            return rv;
        }
    }

    private static RemoteViews build(Context c, AppWidgetManager mgr, int id) {
        Prefs.Look look = Prefs.Look.load(Prefs.get(c));
        MailCache.Snapshot snap = MailCache.load(c);
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget_mail);

        Bundle o = mgr.getAppWidgetOptions(id);
        boolean landscape = c.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        int w = o.getInt(landscape ? AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
                : AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300);
        int h = o.getInt(landscape ? AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
                : AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 400);
        rv.setImageViewBitmap(R.id.panel_bg, GlassPainter.panelBitmap(c, w, h, look));

        int col = look.hdrCol;
        String title = look.boxName + " \u25BE";
        if (!snap.error.isEmpty() && !snap.mails.isEmpty()) {
            title += " (not updated)";
        }
        rv.setTextViewText(R.id.hdr_title, TextStyles.apply(title, look.hdrStyle, false));
        rv.setTextColor(R.id.hdr_title, col);
        rv.setTextViewTextSize(R.id.hdr_title, TypedValue.COMPLEX_UNIT_SP, look.hdrSize);
        rv.setInt(R.id.hdr_icon, "setColorFilter", col);
        rv.setInt(R.id.hdr_settings, "setColorFilter", col);
        rv.setInt(R.id.compose_icon, "setColorFilter", col);
        rv.setInt(R.id.compose_bg, "setColorFilter", look.rowTint | 0xFF000000);
        rv.setInt(R.id.compose_bg, "setImageAlpha", Math.round(Math.max(look.rowAlpha, 12) * 2.55f));

        // A light sweeps down the glass while a new tab is loading.
        rv.setViewVisibility(R.id.flare, Syncer.isBusy() ? View.VISIBLE : View.GONE);

        String empty;
        if (!snap.error.isEmpty()) {
            empty = snap.error;
        } else if (snap.synced == 0) {
            empty = "Loading…";
        } else {
            empty = "No emails here.";
        }
        rv.setTextViewText(R.id.empty, empty);
        rv.setTextColor(R.id.empty, look.previewCol);
        rv.setTextViewTextSize(R.id.empty, TypedValue.COMPLEX_UNIT_SP, look.subjectSize);

        Intent svc = new Intent(c, MailListService.class);
        svc.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
        rv.setRemoteAdapter(R.id.list, svc);
        rv.setEmptyView(R.id.list, R.id.empty);

        int imm = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        int mut = PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        // Tapping an email opens the Gmail app on your inbox.
        rv.setPendingIntentTemplate(R.id.list, PendingIntent.getActivity(c, 0, gmailIntent(c), mut));
        Intent picker = new Intent(c, BoxPickerActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        rv.setOnClickPendingIntent(R.id.hdr_title, PendingIntent.getActivity(c, 1, picker, imm));
        rv.setOnClickPendingIntent(R.id.hdr_icon, PendingIntent.getActivity(c, 5, gmailIntent(c), imm));
        Intent settings = new Intent(c, SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        rv.setOnClickPendingIntent(R.id.hdr_settings, PendingIntent.getActivity(c, 2, settings, imm));
        Intent compose = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"));
        compose.setPackage("com.google.android.gm");
        if (compose.resolveActivity(c.getPackageManager()) == null) {
            compose.setPackage(null);
        }
        compose.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        rv.setOnClickPendingIntent(R.id.hdr_compose, PendingIntent.getActivity(c, 4, compose, imm));
        rv.setViewVisibility(R.id.hdr_compose, View.VISIBLE);
        return rv;
    }
}
