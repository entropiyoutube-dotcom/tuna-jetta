package com.jetta.launcher;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Yolculuk: bugünkü km, süre, ortalama, en yüksek hız, toplam, son 7 gün, sıfırla. */
public class StatsActivity extends Activity {
    private static final Locale TR = new Locale("tr", "TR");
    private final Handler h = new Handler();
    private TextView todayTv, timeTv, avgTv, maxTv, recTv, totalTv, sinceTv, noteTv;
    private Bars bars;

    private int dp(float v) { return Ui.dp(this, v); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        ImageView wall = new ImageView(this);
        wall.setScaleType(ImageView.ScaleType.CENTER_CROP);
        try { wall.setImageBitmap(android.graphics.BitmapFactory.decodeStream(getAssets().open("wall_aurora.jpg"))); } catch (Throwable ignored) {}
        root.addView(wall, new FrameLayout.LayoutParams(-1, -1));
        View dim = new View(this);
        dim.setBackgroundColor(Ui.isNight() ? 0x8C000000 : 0x33000000);
        root.addView(dim, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(18), dp(96), dp(18), dp(18)); // üstte ses barına yer
        root.addView(row, new FrameLayout.LayoutParams(-1, -1));

        // sol kart: bugün
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setBackground(Ui.glass(this, 26));
        left.setPadding(dp(26), dp(20), dp(26), dp(20));
        row.addView(left, new LinearLayout.LayoutParams(dp(420), -1));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = new ImageView(this);
        back.setImageDrawable(Ui.icon(this, R.drawable.ic_back, 0xFFFFFFFF));
        back.setPadding(dp(12), dp(12), dp(12), dp(12));
        back.setBackground(Ui.solid(this, 0x14FFFFFF, 16));
        back.setContentDescription("Geri");
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        head.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView title = Ui.text(this, "YOLCULUK", 13, 0xFFFFFFFF, Ui.brand(this));
        title.setLetterSpacing(0.38f);
        title.setGravity(Gravity.CENTER);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView date = Ui.text(this, new SimpleDateFormat("d MMMM", TR).format(new Date()), 13, 0xB3FFFFFF, Ui.regular());
        head.addView(date);
        left.addView(head);

        left.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
        left.addView(label("BUGÜN", 0xFF7FF5DE));
        LinearLayout big = new LinearLayout(this);
        big.setGravity(Gravity.BOTTOM);
        todayTv = Ui.text(this, "0", 90, 0xFFFFFFFF, Ui.thin());
        big.addView(todayTv);
        TextView km = Ui.text(this, " km", 26, 0xBFFFFFFF, Ui.light());
        km.setPadding(0, 0, 0, dp(12));
        big.addView(km);
        left.addView(big);
        noteTv = Ui.text(this, "00:00'dan beri · gece yarısı kendiliğinden sıfırlanır", 13, 0xA6FFFFFF, Ui.regular());
        noteTv.setSingleLine(false);
        left.addView(noteTv);
        left.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));

        LinearLayout minis = new LinearLayout(this);
        timeTv = new TextView(this); avgTv = new TextView(this);
        minis.addView(mini("SÜRÜŞ SÜRESİ", timeTv), new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams m2 = new LinearLayout.LayoutParams(0, -2, 1);
        m2.leftMargin = dp(12);
        minis.addView(mini("ORTALAMA HIZ", avgTv), m2);
        left.addView(minis);

        // sağ
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, -1, 1);
        rlp.leftMargin = dp(14);
        row.addView(right, rlp);

        LinearLayout top = new LinearLayout(this);
        right.addView(top, new LinearLayout.LayoutParams(-1, dp(150)));
        maxTv = new TextView(this); recTv = new TextView(this); totalTv = new TextView(this); sinceTv = new TextView(this);
        top.addView(bigCard("EN YÜKSEK HIZ · BUGÜN", 0xFFFFB4A3, maxTv, "km/s", recTv), new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout.LayoutParams t2 = new LinearLayout.LayoutParams(0, -1, 1);
        t2.leftMargin = dp(14);
        top.addView(bigCard("TOPLAM", 0xFFB9C6FF, totalTv, "km", sinceTv), t2);

        LinearLayout week = new LinearLayout(this);
        week.setOrientation(LinearLayout.VERTICAL);
        week.setBackground(Ui.glass(this, 26));
        week.setPadding(dp(22), dp(16), dp(22), dp(14));
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-1, 0, 1);
        wlp.topMargin = dp(14);
        right.addView(week, wlp);
        LinearLayout wh = new LinearLayout(this);
        wh.setGravity(Gravity.CENTER_VERTICAL);
        wh.addView(label("SON 7 GÜN · KM", 0xB3FFFFFF), new LinearLayout.LayoutParams(0, -2, 1));
        TextView reset = Ui.text(this, "Sıfırla", 14, 0xFFFFB0A8, Ui.medium());
        reset.setGravity(Gravity.CENTER);
        reset.setPadding(dp(18), dp(10), dp(18), dp(10));
        android.graphics.drawable.GradientDrawable rb = Ui.solid(this, 0x1FFF5A4E, 14);
        rb.setStroke(Math.max(1, dp(1)), 0x8CFF6E64);
        reset.setBackground(rb);
        reset.setClickable(true);
        reset.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { confirmReset(); } });
        wh.addView(reset);
        week.addView(wh);
        bars = new Bars(this);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, 0, 1);
        blp.topMargin = dp(8);
        week.addView(bars, blp);

        setContentView(root);
    }

    private TextView label(String s, int color) {
        TextView t = Ui.text(this, s, 11, color, Ui.medium());
        t.setLetterSpacing(0.2f);
        return t;
    }

    private View mini(String title, TextView value) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(Ui.solid(this, 0x0FFFFFFF, 18));
        l.setPadding(dp(16), dp(14), dp(16), dp(14));
        l.addView(label(title, 0xA6FFFFFF));
        value.setTextSize(24); value.setTextColor(0xFFFFFFFF); value.setTypeface(Ui.light());
        value.setIncludeFontPadding(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = dp(6);
        l.addView(value, lp);
        return l;
    }

    private View bigCard(String title, int color, TextView value, String unit, TextView foot) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(Ui.glass(this, 26));
        l.setPadding(dp(22), dp(18), dp(22), dp(16));
        l.addView(label(title, color));
        l.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
        LinearLayout v = new LinearLayout(this);
        v.setGravity(Gravity.BOTTOM);
        value.setTextSize(48); value.setTextColor(0xFFFFFFFF); value.setTypeface(Ui.thin()); value.setIncludeFontPadding(false);
        v.addView(value);
        TextView u = Ui.text(this, " " + unit, 17, 0xB3FFFFFF, Ui.regular());
        u.setPadding(0, 0, 0, dp(6));
        v.addView(u);
        l.addView(v);
        l.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
        foot.setTextSize(13); foot.setTextColor(0xA6FFFFFF); foot.setTypeface(Ui.regular());
        l.addView(foot);
        return l;
    }

    @Override protected void onResume() {
        super.onResume();
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        h.post(tick);
    }

    @Override protected void onPause() { h.removeCallbacks(tick); super.onPause(); }

    private final Runnable tick = new Runnable() {
        @Override public void run() { render(); h.postDelayed(this, 2000); }
    };

    private static String km1(double v) { return String.format(TR, v < 100 ? "%.1f" : "%.0f", v); }

    private void render() {
        TripStore t = TripStore.get(this);
        todayTv.setText(km1(t.todayKm()));
        long sec = t.todaySeconds();
        timeTv.setText(sec >= 3600 ? (sec / 3600) + " sa " + (sec % 3600) / 60 + " dk" : (sec / 60) + " dk");
        avgTv.setText(Math.round(t.avgKmh()) + " km/s");
        maxTv.setText(String.valueOf(Math.round(t.todayMaxKmh())));
        recTv.setText("Rekor: " + Math.round(t.recordKmh()) + " km/s");
        totalTv.setText(String.format(TR, "%,.0f", t.totalKm()));
        sinceTv.setText(new SimpleDateFormat("d MMMM yyyy", TR).format(new Date(t.totalSinceMs())) + "'den beri");
        boolean loc = Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (!loc) noteTv.setText("Konum izni kapalı. Ana ekranda Jetta menüsünden aç.");
        else if (t.lastFixAt == 0) noteTv.setText("GPS sinyali bekleniyor… 00:00'da kendiliğinden sıfırlanır");
        else noteTv.setText("00:00'dan beri · gece yarısı kendiliğinden sıfırlanır");
        bars.set(t.last7());
    }

    private void confirmReset() {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Tüm kayıtlar silinsin mi?")
                .setMessage("Bugünkü km, son 7 gün, toplam km ve hız rekoru sıfırlanır. Geri alınamaz.")
                .setPositiveButton("Sıfırla", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { TripStore.get(StatsActivity.this).reset(); render(); }
                })
                .setNegativeButton("Vazgeç", null).show();
    }

    /** Son 7 günün çubuk grafiği. */
    static class Bars extends View {
        private List<double[]> data;
        private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG), today = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint num = new Paint(Paint.ANTI_ALIAS_FLAG), lab = new Paint(Paint.ANTI_ALIAS_FLAG);
        private static final String[] DAYS = {"", "Paz", "Pzt", "Sal", "Çar", "Per", "Cum", "Cmt"};

        Bars(Context c) {
            super(c);
            bar.setColor(0x38FFFFFF);
            num.setColor(0xBFFFFFFF); num.setTextSize(Ui.dp(c, 12)); num.setTextAlign(Paint.Align.CENTER);
            lab.setTextSize(Ui.dp(c, 12)); lab.setTextAlign(Paint.Align.CENTER); lab.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }

        void set(List<double[]> d) { data = d; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            if (data == null || data.isEmpty()) return;
            float w = getWidth(), h = getHeight(), gap = Ui.dp(getContext(), 14);
            float labH = Ui.dp(getContext(), 22), numH = Ui.dp(getContext(), 20);
            float cw = (w - gap * (data.size() - 1)) / data.size();
            float bw = Math.min(cw, Ui.dp(getContext(), 38));
            double max = 1;
            for (double[] d : data) max = Math.max(max, d[0]);
            float area = h - labH - numH;
            for (int i = 0; i < data.size(); i++) {
                double km = data.get(i)[0];
                boolean isToday = i == data.size() - 1;
                float cx = i * (cw + gap) + cw / 2f;
                float bh = Math.max(Ui.dp(getContext(), 6), (float) (km / max * area));
                float top = h - labH - bh;
                RectF r = new RectF(cx - bw / 2, top, cx + bw / 2, h - labH);
                Paint p = bar;
                if (isToday) {
                    today.setShader(new LinearGradient(0, top, 0, h - labH, 0xFF5EEAD4, 0xFF0F766E, Shader.TileMode.CLAMP));
                    p = today;
                }
                float rad = Ui.dp(getContext(), 10);
                c.drawRoundRect(r, rad, rad, p);
                c.drawText(String.valueOf(Math.round(km)), cx, top - Ui.dp(getContext(), 6), num);
                lab.setColor(isToday ? 0xFF7FF5DE : 0xB3FFFFFF);
                c.drawText(isToday ? "Bugün" : DAYS[(int) data.get(i)[1]], cx, h - Ui.dp(getContext(), 4), lab);
            }
        }
    }
}
