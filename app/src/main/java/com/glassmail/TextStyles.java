package com.glassmail;

import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;

/** Applies bold / italic / underline to text for the widget. */
final class TextStyles {
    private TextStyles() { }

    static CharSequence apply(String text, int style, boolean extraBold) {
        SpannableString sp = new SpannableString(text);
        int n = text.length();
        if (n == 0) {
            return sp;
        }
        boolean bold = (style & Prefs.STYLE_BOLD) != 0 || extraBold;
        boolean italic = (style & Prefs.STYLE_ITALIC) != 0;
        if (bold && italic) {
            sp.setSpan(new StyleSpan(Typeface.BOLD_ITALIC), 0, n, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        } else if (bold) {
            sp.setSpan(new StyleSpan(Typeface.BOLD), 0, n, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        } else if (italic) {
            sp.setSpan(new StyleSpan(Typeface.ITALIC), 0, n, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if ((style & Prefs.STYLE_UNDERLINE) != 0) {
            sp.setSpan(new UnderlineSpan(), 0, n, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sp;
    }

    /** The typeface for a style, for the preview drawing. */
    static Typeface typeface(int style, boolean extraBold) {
        boolean bold = (style & Prefs.STYLE_BOLD) != 0 || extraBold;
        boolean italic = (style & Prefs.STYLE_ITALIC) != 0;
        int face = bold && italic ? Typeface.BOLD_ITALIC : bold ? Typeface.BOLD : italic ? Typeface.ITALIC : Typeface.NORMAL;
        return Typeface.create(Typeface.DEFAULT, face);
    }
}
