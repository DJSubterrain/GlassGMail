package com.glassmail;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.format.DateFormat;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Supplies the scrolling list of email rows to the widget. */
public class MailListService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new Factory(getApplicationContext(),
                intent.getIntExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, 0));
    }

    private static final class Factory implements RemoteViewsFactory {
        private final Context context;
        private List<ImapClient.Mail> mails = new ArrayList<>();
        private Prefs.Look look = new Prefs.Look();

        private final int widgetId;
        private int widthDp = 300;

        Factory(Context context, int widgetId) {
            this.context = context;
            this.widgetId = widgetId;
        }

        @Override
        public void onCreate() {
            onDataSetChanged();
        }

        @Override
        public void onDataSetChanged() {
            look = Prefs.Look.load(Prefs.get(context));
            try {
                android.os.Bundle o = android.appwidget.AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId);
                boolean land = context.getResources().getConfiguration().orientation
                        == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
                widthDp = o.getInt(land ? android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
                        : android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300) - 10;
            } catch (RuntimeException ignored) {
                widthDp = 300;
            }
            mails = MailCache.load(context).mails;
        }

        @Override
        public void onDestroy() {
            mails = new ArrayList<>();
        }

        @Override
        public int getCount() {
            return mails.size();
        }

        @Override
        public RemoteViews getViewAt(int position) {
            RemoteViews rv = new RemoteViews(context.getPackageName(), R.layout.widget_row);
            if (position < 0 || position >= mails.size()) {
                return rv;
            }
            ImapClient.Mail m = mails.get(position);
            String subject = MailParser.maskLinks(m.subject);
            String preview = MailParser.maskLinks(m.preview);

            rv.setInt(R.id.row_bg, "setColorFilter", look.rowTint | 0xFF000000);
            rv.setInt(R.id.row_bg, "setImageAlpha", Math.round(look.rowAlpha * 2.55f));

            rv.setTextViewText(R.id.row_sender, TextStyles.apply(m.from.isEmpty() ? "(unknown)" : m.from, look.senderStyle, m.unread && look.unreadBold));
            rv.setTextViewText(R.id.row_date, TextStyles.apply(formatDate(m.date), look.dateStyle, false));
            rv.setTextViewText(R.id.row_subject, TextStyles.apply(subject.isEmpty() ? "(no subject)" : subject, look.subjectStyle, m.unread && look.unreadBold));
            rv.setTextViewText(R.id.row_preview, TextStyles.apply(preview, look.previewStyle, false));
            rv.setTextColor(R.id.row_sender, look.senderCol);
            rv.setTextColor(R.id.row_subject, look.subjectCol);
            rv.setTextColor(R.id.row_date, look.dateCol);
            rv.setTextColor(R.id.row_preview, look.previewCol);
            rv.setTextViewTextSize(R.id.row_sender, TypedValue.COMPLEX_UNIT_SP, look.senderSize);
            rv.setTextViewTextSize(R.id.row_subject, TypedValue.COMPLEX_UNIT_SP, look.subjectSize);
            rv.setTextViewTextSize(R.id.row_date, TypedValue.COMPLEX_UNIT_SP, look.dateSize);
            rv.setTextViewTextSize(R.id.row_preview, TypedValue.COMPLEX_UNIT_SP, look.previewSize);
            rv.setViewVisibility(R.id.row_preview, look.preview && !preview.isEmpty() ? View.VISIBLE : View.GONE);
            rv.setViewVisibility(R.id.row_attach, m.attachment ? View.VISIBLE : View.GONE);
            rv.setInt(R.id.row_attach, "setColorFilter", look.dateCol);
            // Unread emails can glow and/or lift off the panel.
            boolean glow = m.unread && (look.hlStyle & Prefs.HL_GLOW) != 0 && look.hlStrength > 0;
            boolean lift = m.unread && (look.hlStyle & Prefs.HL_LIFT) != 0 && look.hlStrength > 0;
            boolean frame = m.unread && (look.hlStyle & Prefs.HL_FRAME) != 0 && look.hlStrength > 0;
            int alpha = Math.round(look.hlStrength * 2.55f);
            rv.setViewVisibility(R.id.row_ring, frame ? View.VISIBLE : View.GONE);
            if (frame) {
                float h = 10 + 18 + look.senderSize * 1.2f + look.subjectSize * 1.25f
                        + (look.preview && !preview.isEmpty() ? look.previewSize * 1.25f : 0);
                rv.setImageViewBitmap(R.id.row_ring, GlassPainter.ringBitmap(
                        context.getResources().getDisplayMetrics().density,
                        Math.max(60, widthDp), Math.round(h), look.hlCol, look.hlStrength / 100f));
            }
            rv.setViewVisibility(R.id.row_glow, glow ? View.VISIBLE : View.GONE);
            rv.setViewVisibility(R.id.row_shadow, lift ? View.VISIBLE : View.GONE);
            rv.setViewVisibility(R.id.row_edge, glow || lift || frame ? View.VISIBLE : View.GONE);
            if (glow) {
                rv.setInt(R.id.row_glow, "setColorFilter", look.hlCol);
                rv.setInt(R.id.row_glow, "setImageAlpha", alpha);
            }
            if (lift) {
                rv.setInt(R.id.row_shadow, "setColorFilter", 0xFF000000);
                rv.setInt(R.id.row_shadow, "setImageAlpha", alpha);
            }
            if (glow || lift || frame) {
                rv.setInt(R.id.row_edge, "setColorFilter", glow || frame ? look.hlCol : 0xFFFFFFFF);
                rv.setInt(R.id.row_edge, "setImageAlpha", Math.round(alpha * 0.9f));
            }
            rv.setOnClickFillInIntent(R.id.row_root, new Intent());
            return rv;
        }

        private String formatDate(long when) {
            if (when <= 0) {
                return "";
            }
            Calendar now = Calendar.getInstance();
            Calendar then = Calendar.getInstance();
            then.setTimeInMillis(when);
            if (now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
                    && now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)) {
                return DateFormat.getTimeFormat(context).format(then.getTime());
            }
            String pattern = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) ? "d MMM" : "d MMM yyyy";
            return new java.text.SimpleDateFormat(pattern, Locale.getDefault()).format(then.getTime());
        }

        @Override
        public RemoteViews getLoadingView() {
            return null;
        }

        @Override
        public int getViewTypeCount() {
            return 1;
        }

        @Override
        public long getItemId(int position) {
            return position >= 0 && position < mails.size() ? mails.get(position).uid : position;
        }

        @Override
        public boolean hasStableIds() {
            return true;
        }
    }
}
