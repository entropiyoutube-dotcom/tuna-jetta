package com.jetta.launcher;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.TextView;

final class Ui {
    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** Yarı saydam "cam" panel: blur yok, sadece renk geçişi + ince kenar. */
    static GradientDrawable glass(Context c, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x6B2A2D36, 0x5C14161B});
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(Math.max(1, dp(c, 1)), 0x33FFFFFF);
        return g;
    }

    static GradientDrawable solid(Context c, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    static GradientDrawable tile(Context c, int top, int bottom, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{top, bottom});
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(Math.max(1, dp(c, 1)), 0x29FFFFFF);
        return g;
    }

    static Drawable icon(Context c, int res, int tint) {
        Drawable d;
        if (Build.VERSION.SDK_INT >= 21) d = c.getDrawable(res).mutate();
        else d = c.getResources().getDrawable(res).mutate();
        d.setTint(tint);
        return d;
    }

    static void roundClip(View v, final float radiusPx) {
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
            }
        });
        v.setClipToOutline(true);
    }

    static TextView text(Context c, String s, float sp, int color, Typeface tf) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(tf);
        t.setIncludeFontPadding(false);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    static Typeface light() { return Typeface.create("sans-serif-light", Typeface.NORMAL); }
    static Typeface thin() { return Typeface.create("sans-serif-thin", Typeface.NORMAL); }
    static Typeface regular() { return Typeface.create("sans-serif", Typeface.NORMAL); }
    static Typeface medium() { return Typeface.create("sans-serif-medium", Typeface.NORMAL); }

    private static Typeface montserrat;

    /** Montserrat (OFL) değişken font, kalınlık 800. Olmazsa sistem kalın fontu. */
    static Typeface brand(Context c) {
        if (montserrat != null) return montserrat;
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                montserrat = new Typeface.Builder(c.getAssets(), "Montserrat.ttf")
                        .setFontVariationSettings("'wght' 800").build();
            } else {
                montserrat = Typeface.createFromAsset(c.getAssets(), "Montserrat.ttf");
            }
        } catch (Throwable e) {
            montserrat = null;
        }
        if (montserrat == null) montserrat = Typeface.create("sans-serif-black", Typeface.BOLD);
        return montserrat;
    }

    static int alpha(int color, float a) {
        return Color.argb(Math.round(255 * a), Color.red(color), Color.green(color), Color.blue(color));
    }

    static boolean overlayAllowed(Context c) {
        if (Build.VERSION.SDK_INT < 23) return true;
        return android.provider.Settings.canDrawOverlays(c);
    }

    static boolean listenerAllowed(Context c) {
        String s = android.provider.Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(c.getPackageName());
    }

    static float density(Context c) { return Resources.getSystem().getDisplayMetrics().density; }

    static android.content.SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("main", Context.MODE_PRIVATE);
    }

    /** Kullanıcının seçtiği duvar kağıdı (yoksa yerleşik olan). Ekran çözünürlüğünde yüklenir, oranı bozulmaz. */
    static android.graphics.Bitmap wallpaper(Context c) {
        try {
            java.io.File f = new java.io.File(c.getFilesDir(), "wallpaper.img");
            android.util.DisplayMetrics m = c.getResources().getDisplayMetrics();
            int need = Math.max(m.widthPixels, m.heightPixels);
            if (f.exists()) {
                android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(), o);
                int big = Math.max(o.outWidth, o.outHeight), sample = 1;
                while (big / (sample * 2) >= need) sample *= 2;
                o = new android.graphics.BitmapFactory.Options();
                o.inSampleSize = sample;
                android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(), o);
                if (b != null) return b;
            }
            return android.graphics.BitmapFactory.decodeStream(c.getAssets().open("wall_aurora.jpg"));
        } catch (Throwable e) { return null; }
    }

    /** Gece modu: 20:00 - 07:00 arası. */
    static boolean isNight() {
        if (nightMode == 1) return true;
        if (nightMode == 2) return false;
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        return h >= 20 || h < 7;
    }

    /** 0 otomatik (20:00-07:00), 1 hep gece, 2 hep gündüz. */
    static int nightMode;

    static void init(Context c) { nightMode = prefs(c).getInt("nightMode", 0); }

    /** Yolculuk, Araçlar, Ayarlar gibi ekranların arkası: bulanık duvar kağıdı + koyu perde. */
    static android.graphics.drawable.Drawable screenBg(Context c) {
        if (Glass.blurred() == null) Glass.prepare(wallpaper(c));
        android.graphics.Bitmap b = Glass.blurred();
        android.graphics.drawable.Drawable shade = new android.graphics.drawable.ColorDrawable(isNight() ? 0xD9000000 : 0x8C000000);
        if (b == null) return new android.graphics.drawable.ColorDrawable(0xFF0D0F17);
        android.graphics.drawable.BitmapDrawable bd = new android.graphics.drawable.BitmapDrawable(c.getResources(), b);
        bd.setFilterBitmap(true);
        return new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{bd, shade});
    }

    static void setIconLeft(Context c, TextView t, int res, int tint, float sizeDp) {
        Drawable d = icon(c, res, tint);
        int s = dp(c, sizeDp);
        d.setBounds(0, 0, s, s);
        t.setCompoundDrawables(d, null, null, null);
        t.setCompoundDrawablePadding(dp(c, 8));
    }

    /** Ortalanmış simge + yazı (geniş düğmeler için). */
    static android.widget.LinearLayout iconLabel(Context c, String text, float sp, int color, Typeface tf, int res, float iconDp) {
        android.widget.LinearLayout l = new android.widget.LinearLayout(c);
        l.setGravity(android.view.Gravity.CENTER);
        android.widget.ImageView iv = new android.widget.ImageView(c);
        iv.setImageDrawable(icon(c, res, color));
        int s = dp(c, iconDp);
        l.addView(iv, new android.widget.LinearLayout.LayoutParams(s, s));
        TextView t = text(c, text, sp, color, tf);
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = dp(c, 8);
        l.addView(t, lp);
        l.setContentDescription(text);
        l.setClickable(true);
        return l;
    }

    static void toast(Context c, String s) { android.widget.Toast.makeText(c, s, android.widget.Toast.LENGTH_SHORT).show(); }
}
