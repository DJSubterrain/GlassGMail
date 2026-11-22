package com.glassmail;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;

/**
 * Draws the "glass" panel: a tinted translucent rounded rectangle with a soft light sheen from above
 * and a bright edge that fades toward the bottom. (Android widgets cannot blur what is behind them,
 * so this imitates glass rather than truly frosting it.)
 */
final class GlassPainter {
    private GlassPainter() { }

    static int withAlpha(int colour, float fraction) {
        int a = Math.round(Math.max(0f, Math.min(1f, fraction)) * 255f);
        return (colour & 0x00FFFFFF) | (a << 24);
    }

    static void drawPanel(Canvas canvas, float w, float h, float radiusPx, float strokePx, Prefs.Look look) {
        float half = strokePx / 2f;
        RectF r = new RectF(half, half, w - half, h - half);
        float rad = Math.max(0f, Math.min(radiusPx, Math.min(r.width(), r.height()) / 2f));

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(withAlpha(look.tint, look.panelAlpha / 100f));
        canvas.drawRoundRect(r, rad, rad, fill);

        if (look.sheen > 0) {
            Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
            sheen.setShader(new LinearGradient(0, 0, w * 0.35f, h * 0.7f,
                    withAlpha(Color.WHITE, 0.30f * look.sheen / 100f), withAlpha(Color.WHITE, 0f),
                    Shader.TileMode.CLAMP));
            canvas.drawRoundRect(r, rad, rad, sheen);
        }

        if (look.edge > 0) {
            Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(strokePx);
            float a = 0.75f * look.edge / 100f;
            edge.setShader(new LinearGradient(0, 0, w * 0.4f, h,
                    withAlpha(Color.WHITE, a), withAlpha(Color.WHITE, a * 0.25f), Shader.TileMode.CLAMP));
            canvas.drawRoundRect(r, rad, rad, edge);
        }
    }

    /** A panel bitmap for a widget of the given size, shrunk if large (it is stretched back to fit). */
    static Bitmap panelBitmap(Context c, float widthDp, float heightDp, Prefs.Look look) {
        float density = c.getResources().getDisplayMetrics().density;
        float w = Math.max(40f, widthDp) * density;
        float h = Math.max(40f, heightDp) * density;
        float scale = Math.min(1f, 800f / Math.max(w, h));
        int bw = Math.max(1, Math.round(w * scale));
        int bh = Math.max(1, Math.round(h * scale));
        Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        float stroke = Math.max(1.5f, 1.3f * density * scale);
        drawPanel(canvas, bw, bh, look.radiusDp * density * scale, stroke, look);
        return bmp;
    }

    private static final int[] RING_ALPHA = {0x0D, 0x1A, 0x2E, 0x4D, 0x80};

    /** A hollow coloured halo for an unread email; the email itself sits 5dp inside the edges. */
    static Bitmap ringBitmap(float density, int wDp, int hDp, int colour, float strength) {
        int w = Math.max(1, Math.round(wDp * density));
        int h = Math.max(1, Math.round(hDp * density));
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f * density);
        float m = 5 * density;
        for (int i = 0; i < RING_ALPHA.length; i++) {
            float o = (RING_ALPHA.length - i) * density;
            p.setColor(withAlpha(colour, Math.min(1f, RING_ALPHA[i] / 255f * 1.25f * strength)));
            RectF r = new RectF(m - o, m - o, w - m + o, h - m + o);
            canvas.drawRoundRect(r, 14 * density + o, 14 * density + o, p);
        }
        return bmp;
    }
}
