package com.glassmail;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/** Shows roughly how the widget will look, over a colourful backdrop, using the real glass drawing code. */
final class PreviewView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;

    private static final String[][] SAMPLE = {
            {"Billy Reynolds", "09:41", "Dinner on Friday?", "Booked a table for eight, see you there"},
            {"Parcel tracking", "Yesterday", "Your parcel is on its way", "Expected between 2pm and 5pm today"},
            {"me", "20 Nov", "Photos from the weekend", "Here are the ones that turned out well"}};

    PreviewView(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        Prefs.Look look = Prefs.Look.load(Prefs.get(getContext()));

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
        drawContent(canvas, pw, h - 2 * m, look);
        canvas.restore();
    }

    private void drawContent(Canvas canvas, float w, float h, Prefs.Look look) {
        float k = look.textSize / 100f;
        float pad = 12 * density;
        paint.setStyle(Paint.Style.FILL);

        paint.setColor(look.text);
        paint.setTextSize(18 * density * k);
        paint.setTypeface(Typeface.DEFAULT);
        canvas.drawText(look.boxName, pad + 4 * density, pad + 20 * density * k, paint);

        RectF pill = new RectF(w - pad - 46 * density, pad, w - pad, pad + 32 * density);
        paint.setColor(GlassPainter.withAlpha(look.rowTint, Math.max(look.rowAlpha, 12) / 100f));
        canvas.drawRoundRect(pill, 16 * density, 16 * density, paint);

        float y = pad + 42 * density;
        float rowH = 64 * density * Math.max(0.9f, k);
        for (String[] row : SAMPLE) {
            if (y + rowH > h - 4 * density) {
                break;
            }
            RectF r = new RectF(pad, y, w - pad, y + rowH);
            paint.setColor(GlassPainter.withAlpha(look.rowTint, look.rowAlpha / 100f));
            canvas.drawRoundRect(r, 14 * density, 14 * density, paint);

            boolean unread = row == SAMPLE[0] || row == SAMPLE[1];
            paint.setTypeface(unread ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            paint.setColor(look.text);
            paint.setTextSize(15 * density * k);
            canvas.drawText(row[0], r.left + 10 * density, r.top + 20 * density * k, paint);
            paint.setTextSize(14 * density * k);
            canvas.drawText(row[2], r.left + 10 * density, r.top + 38 * density * k, paint);

            paint.setTypeface(Typeface.DEFAULT);
            paint.setColor(GlassPainter.withAlpha(look.text, 0.72f));
            paint.setTextSize(11 * density * k);
            float dw = paint.measureText(row[1]);
            canvas.drawText(row[1], r.right - 10 * density - dw, r.top + 19 * density * k, paint);
            if (look.preview) {
                paint.setTextSize(12.5f * density * k);
                canvas.drawText(row[3], r.left + 10 * density, r.top + 55 * density * k, paint);
            }
            y += rowH + 6 * density;
        }
    }
}
