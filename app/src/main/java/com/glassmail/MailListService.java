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
        return new Factory(getApplicationContext());
    }

    private static final class Factory implements RemoteViewsFactory {
        private final Context context;
        private List<ImapClient.Mail> mails = new ArrayList<>();
        private Prefs.Look look = new Prefs.Look();

        Factory(Context context) {
            this.context = context;
        }

        @Override
        public void onCreate() {
            onDataSetChanged();
        }

        @Override
        public void onDataSetChanged() {
            look = Prefs.Look.load(Prefs.get(context));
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
            float k = look.textSize / 100f;
            int text = look.text;
            int soft = GlassPainter.withAlpha(text, 0.72f);

            rv.setInt(R.id.row_bg, "setColorFilter", look.rowTint | 0xFF000000);
            rv.setInt(R.id.row_bg, "setImageAlpha", Math.round(look.rowAlpha * 2.55f));

            rv.setTextViewText(R.id.row_sender, styled(m.from.isEmpty() ? "(unknown)" : m.from, m.unread));
            rv.setTextViewText(R.id.row_date, formatDate(m.date));
            rv.setTextViewText(R.id.row_subject, styled(m.subject.isEmpty() ? "(no subject)" : m.subject, m.unread));
            rv.setTextViewText(R.id.row_preview, m.preview);
            rv.setTextColor(R.id.row_sender, text);
            rv.setTextColor(R.id.row_subject, text);
            rv.setTextColor(R.id.row_date, soft);
            rv.setTextColor(R.id.row_preview, soft);
            rv.setTextViewTextSize(R.id.row_sender, TypedValue.COMPLEX_UNIT_SP, 16f * k);
            rv.setTextViewTextSize(R.id.row_subject, TypedValue.COMPLEX_UNIT_SP, 14f * k);
            rv.setTextViewTextSize(R.id.row_date, TypedValue.COMPLEX_UNIT_SP, 12f * k);
            rv.setTextViewTextSize(R.id.row_preview, TypedValue.COMPLEX_UNIT_SP, 13f * k);
            rv.setViewVisibility(R.id.row_preview, look.preview && !m.preview.isEmpty() ? View.VISIBLE : View.GONE);
            rv.setViewVisibility(R.id.row_attach, m.attachment ? View.VISIBLE : View.GONE);
            rv.setInt(R.id.row_attach, "setColorFilter", soft);
            rv.setOnClickFillInIntent(R.id.row_root, new Intent());
            return rv;
        }

        private static CharSequence styled(String s, boolean bold) {
            SpannableString sp = new SpannableString(s);
            if (bold) {
                sp.setSpan(new StyleSpan(Typeface.BOLD), 0, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            return sp;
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
