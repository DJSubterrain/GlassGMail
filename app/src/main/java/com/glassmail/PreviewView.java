package com.glassmail;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.TypedValue;
import android.view.View;

/** Shows roughly how the widget will look, over a colourful backdrop, using the real glass drawing code. */
final class PreviewView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final SharedPreferences source;

    private static final String[][] SAMPLE = {
            {"John Smith", "09:41", "Dinner on Friday?", "Booked a table for eight, see you there"},
            {"Parcel tracking", "Yesterday", "Your parcel is on its way", "Expected between 2pm and 5pm today"},
            {"me", "20 Nov", "Photos from the weekend", "Here are the ones that turned out well, Link"}};

    PreviewView(Context c, SharedPreferences source) {
        super(c);
        this.source = source;
        density = c.getResources().getDisplayMetrics().density;
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        Prefs.Look look = Prefs.Look.load(source);

        paint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xFF1E5AA8, 0xFF2E8B3A, 0xFFB8A21A, 0xFFB03A1E, 0xFF7A1F8F},
                null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        float m = 10 * density;
        float pw = Math.min(w - 2 * m, 420 * density);
        float left = (w - pw) / 2f;
        canvas.save();
        canvas.translate(left, m);
        GlassPainter.drawPanel(canvas, pw, h - 2 * m, look.radiusDp * density, 1.3f * density, look);
        canvas.clipRect(0, 0, pw, h - 2 * m);
        drawContent(canvas, pw, h - 2 * m, look);
        canvas.restore();
    }

    /** The same stacked-rounded-rectangles halo the widget rows use (5 steps, 1 dp apart). */
    private void drawHalo(Canvas canvas, RectF card, int colour, float layerAlpha, boolean shadow) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(GlassPainter.withAlpha(colour, Math.min(1f, layerAlpha)));
        for (int k = 0; k < 5; k++) {
            float left = card.left - (5 - (shadow ? k + 1 : k)) * density;
            float right = card.right + (5 - (shadow ? k + 1 : k)) * density;
            float top = card.top - (5 - (shadow ? k + 2 : k)) * density;
            float bottom = card.bottom + (5 - (shadow ? Math.max(k - 2, 0) : k)) * density;
            float rad = (19 - k) * density;
            canvas.drawRoundRect(new RectF(left, top, right, bottom), rad, rad, paint);
        }
    }

    private void setFace(int style, boolean extraBold) {
        paint.setTypeface(TextStyles.typeface(style, extraBold));
        paint.setUnderlineText((style & Prefs.STYLE_UNDERLINE) != 0);
    }

    private void drawContent(Canvas canvas, float w, float h, Prefs.Look look) {
        float pad = 12 * density;
        paint.setStyle(Paint.Style.FILL);

        paint.setColor(look.hdrCol);
        setFace(look.hdrStyle, false);
        paint.setTextSize(sp(look.hdrSize));
        canvas.drawText(look.boxName + " \u25BE", pad + 4 * density, pad + 10 * density + sp(look.hdrSize) * 0.5f, paint);

        RectF pill = new RectF(w - pad - 46 * density, pad, w - pad, pad + 32 * density);
        paint.setColor(GlassPainter.withAlpha(look.rowTint, Math.max(look.rowAlpha, 12) / 100f));
        canvas.drawRoundRect(pill, 16 * density, 16 * density, paint);
        // a small pencil in the pill
        setFace(0, false);
        paint.setColor(look.hdrCol);
        paint.setStrokeWidth(2.2f * density);
        paint.setStyle(Paint.Style.STROKE);
        float cx = pill.centerX();
        float cy = pill.centerY();
        canvas.drawLine(cx - 6 * density, cy + 6 * density, cx + 5 * density, cy - 5 * density, paint);
        paint.setStyle(Paint.Style.FILL);
        Path tip = new Path();
        tip.moveTo(cx - 8 * density, cy + 8 * density);
        tip.lineTo(cx - 7 * density, cy + 4 * density);
        tip.lineTo(cx - 4 * density, cy + 7 * density);
        tip.close();
        canvas.drawPath(tip, paint);

        float y = pad + 44 * density;
        for (String[] row : SAMPLE) {
            float sS = sp(look.senderSize);
            float sJ = sp(look.subjectSize);
            float sP = sp(look.previewSize);
            float rowH = 18 * density + sS * 1.2f + sJ * 1.25f + (look.preview ? sP * 1.25f : 0);
            if (y + rowH > h - 4 * density) {
                break;
            }
            RectF r = new RectF(pad, y, w - pad, y + rowH);
            boolean unread = row == SAMPLE[0] || row == SAMPLE[1];
            boolean glow = unread && (look.hlStyle & Prefs.HL_GLOW) != 0 && look.hlStrength > 0;
            boolean lift = unread && (look.hlStyle & Prefs.HL_LIFT) != 0 && look.hlStrength > 0;
            boolean frame = unread && (look.hlStyle & Prefs.HL_FRAME) != 0 && look.hlStrength > 0;
            float strength = look.hlStrength / 100f;
            if (frame) {
                int[] ra = {0x0D, 0x1A, 0x2E, 0x4D, 0x80};
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.2f * density);
                for (int i = 0; i < ra.length; i++) {
                    float o = (ra.length - i) * density;
                    paint.setColor(GlassPainter.withAlpha(look.hlCol, Math.min(1f, ra[i] / 255f * 1.25f * strength)));
                    canvas.drawRoundRect(new RectF(r.left - o, r.top - o, r.right + o, r.bottom + o),
                            14 * density + o, 14 * density + o, paint);
                }
                paint.setStyle(Paint.Style.FILL);
            }
            if (lift) {
                drawHalo(canvas, r, 0xFF000000, 0.22f * strength, true);
            }
            if (glow) {
                drawHalo(canvas, r, look.hlCol, 0.30f * strength, false);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(GlassPainter.withAlpha(look.rowTint, look.rowAlpha / 100f));
            canvas.drawRoundRect(r, 14 * density, 14 * density, paint);
            if (glow || lift || frame) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.2f * density);
                paint.setColor(GlassPainter.withAlpha(glow || frame ? look.hlCol : 0xFFFFFFFF, 0.9f * strength));
                canvas.drawRoundRect(r, 14 * density, 14 * density, paint);
                paint.setStyle(Paint.Style.FILL);
            }

            float x = r.left + 12 * density;
            float base = r.top + 9 * density + sS;
            boolean boldUnread = unread && look.unreadBold;
            setFace(look.senderStyle, boldUnread);
            paint.setColor(look.senderCol);
            paint.setTextSize(sS);
            canvas.drawText(row[0], x, base, paint);

            setFace(look.dateStyle, false);
            paint.setColor(look.dateCol);
            paint.setTextSize(sp(look.dateSize));
            float dw = paint.measureText(row[1]);
            canvas.drawText(row[1], r.right - 12 * density - dw, base, paint);

            base += sJ * 1.2f;
            setFace(look.subjectStyle, boldUnread);
            paint.setColor(look.subjectCol);
            paint.setTextSize(sJ);
            canvas.drawText(row[2], x, base, paint);

            if (look.preview) {
                base += sP * 1.25f;
                setFace(look.previewStyle, false);
                paint.setColor(look.previewCol);
                paint.setTextSize(sP);
                canvas.drawText(row[3], x, base, paint);
            }
            y += rowH + 6 * density;
        }
    }
}
