package com.jetta.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.DisplayMetrics;
import android.widget.FrameLayout;

/**
 * Gerçek "buzlu cam": duvar kağıdının bulanık kopyasını panelin tam arkasına denk gelecek
 * şekilde çizer, üstüne hafif renk ve ince kenar koyar. Android 8'de canlı blur olmadığı için
 * bulanık görsel bir kere hazırlanır; RAM'e yük olmaz (çok küçük bir bitmap).
 */
final class Glass {
    private Glass() {}

    private static Bitmap blurred;
    private static int srcW, srcH;

    /** Duvar kağıdı değişince çağrılır. */
    static void prepare(Bitmap wall) {
        blurred = null;
        if (wall == null) return;
        srcW = wall.getWidth();
        srcH = wall.getHeight();
        int w = 96, h = Math.max(1, Math.round(96f * srcH / srcW));
        Bitmap small = Bitmap.createScaledBitmap(wall, w, h, true);
        int[] px = new int[w * h];
        small.getPixels(px, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 3; pass++) boxBlur(px, w, h, 3);
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, w, 0, 0, w, h);
        blurred = out;
    }

    static Bitmap blurred() { return blurred; }

    private static void boxBlur(int[] p, int w, int h, int r) {
        int[] tmp = new int[p.length];
        for (int y = 0; y < h; y++) blurLine(p, tmp, y * w, 1, w, r);
        for (int x = 0; x < w; x++) blurLine(tmp, p, x, w, h, r);
    }

    private static void blurLine(int[] in, int[] out, int start, int step, int len, int r) {
        for (int i = 0; i < len; i++) {
            int a = 0, rr = 0, g = 0, b = 0, n = 0;
            for (int k = -r; k <= r; k++) {
                int j = Math.max(0, Math.min(len - 1, i + k));
                int c = in[start + j * step];
                a += (c >>> 24); rr += (c >> 16) & 255; g += (c >> 8) & 255; b += c & 255; n++;
            }
            out[start + i * step] = ((a / n) << 24) | ((rr / n) << 16) | ((g / n) << 8) | (b / n);
        }
    }

    /** Bulanık duvar kağıdını ekrana CENTER_CROP ile yayan dönüşüm (ekran koordinatı). */
    static Matrix screenMatrix(Context c) {
        Matrix m = new Matrix();
        if (blurred == null) return m;
        DisplayMetrics d = c.getResources().getDisplayMetrics();
        float sw = d.widthPixels, sh = d.heightPixels;
        float bw = blurred.getWidth(), bh = blurred.getHeight();
        float s = Math.max(sw / bw, sh / bh);
        m.setScale(s, s);
        m.postTranslate((sw - bw * s) / 2f, (sh - bh * s) / 2f);
        return m;
    }

    /** Arkasını bulanıklaştıran yuvarlak köşeli panel. */
    static class Panel extends FrameLayout {
        private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF rect = new RectF();
        private final int[] loc = new int[2];
        private final float radius;
        private boolean light;

        Panel(Context c, float radiusDp) {
            super(c);
            radius = Ui.dp(c, radiusDp);
            setWillNotDraw(false);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Math.max(1, Ui.dp(c, 1)));
            shine.setStyle(Paint.Style.STROKE);
            shine.setStrokeWidth(Math.max(1, Ui.dp(c, 1)));
            setLight(false);
            setElevation(Ui.dp(c, 8));
            Ui.roundClip(this, radius);
        }

        /** Açık cam (dock) ya da koyu cam (kartlar). */
        Panel setLight(boolean l) {
            light = l;
            boolean n = Ui.isNight();
            if (n) tint.setColor(light ? 0x8C1A1C22 : 0xB30E1014);
            else tint.setColor(light ? 0x38FFFFFF : 0x6116191F);
            stroke.setColor(n ? 0x24FFFFFF : (light ? 0x4DFFFFFF : 0x38FFFFFF));
            shine.setColor(n ? 0x14FFFFFF : 0x40FFFFFF);
            invalidate();
            return this;
        }

        void refreshNight() { setLight(light); }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            rect.set(0, 0, w, h);
            clip.reset();
            clip.addRoundRect(rect, radius, radius, Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            Bitmap b = blurred;
            if (b != null) {
                getLocationOnScreen(loc);
                Matrix m = screenMatrix(getContext());
                m.postTranslate(-loc[0], -loc[1]);
                c.drawBitmap(b, m, bmp);
            }
            c.drawRect(rect, tint);
            c.restore();
            float s = stroke.getStrokeWidth() / 2f;
            rect.set(s, s, w - s, h - s);
            c.drawRoundRect(rect, radius, radius, stroke);
            c.drawLine(radius, s + 1, w - radius, s + 1, shine);
            super.onDraw(c);
        }
    }
}
