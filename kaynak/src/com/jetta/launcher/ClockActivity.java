package com.jetta.launcher;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowManager;

import java.util.Calendar;

/** Siyah zeminde sade analog saat. Dokununca kapanır. */
public class ClockActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        ClockView v = new ClockView(this);
        v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { finish(); } });
        setContentView(v);
        hideBars();
    }

    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override protected void onResume() { super.onResume(); hideBars(); OverlayService.setVisible(false); }
    @Override protected void onPause() { OverlayService.setVisible(true); super.onPause(); }

    static class ClockView extends View {
        private final Paint big = new Paint(Paint.ANTI_ALIAS_FLAG), small = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint hand = new Paint(Paint.ANTI_ALIAS_FLAG), sec = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cap = new Paint(Paint.ANTI_ALIAS_FLAG), capRing = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Handler h = new Handler();
        private final Runnable tick = new Runnable() {
            @Override public void run() {
                invalidate();
                long now = SystemClock.uptimeMillis();
                h.postAtTime(this, now + (1000 - System.currentTimeMillis() % 1000));
            }
        };

        ClockView(Context c) {
            super(c);
            setBackgroundColor(0xFF000000);
            for (Paint p : new Paint[]{big, small, hand, sec}) { p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); }
            big.setColor(0xFFFFFFFF);
            small.setColor(0x73FFFFFF);
            hand.setColor(0xFFFFFFFF);
            sec.setColor(0xFFFF9F0A);
            cap.setColor(0xFFFFFFFF);
            capRing.setColor(0xFFFF9F0A); capRing.setStyle(Paint.Style.STROKE);
            setContentDescription("Saat");
        }

        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); h.post(tick); }
        @Override protected void onDetachedFromWindow() { h.removeCallbacks(tick); super.onDetachedFromWindow(); }

        @Override protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float R = Math.min(getWidth(), getHeight()) * 0.25f;
            float u = R / 150f; // tasarımdaki 300px kadrana göre ölçek
            big.setStrokeWidth(4 * u); small.setStrokeWidth(2 * u);
            for (int i = 0; i < 60; i++) {
                boolean b = i % 5 == 0;
                double a = Math.toRadians(i * 6);
                float len = (b ? 22 : 10) * u;
                float sx = (float) Math.sin(a), sy = (float) -Math.cos(a);
                c.drawLine(cx + sx * (R - len), cy + sy * (R - len), cx + sx * R, cy + sy * R, b ? big : small);
            }
            Calendar k = Calendar.getInstance();
            int hr = k.get(Calendar.HOUR), mi = k.get(Calendar.MINUTE), se = k.get(Calendar.SECOND);
            drawHand(c, cx, cy, hr * 30 + mi * 0.5f, 78 * u, 4 * u, 8 * u, hand);
            drawHand(c, cx, cy, mi * 6 + se * 0.1f, 114 * u, 4 * u, 6 * u, hand);
            sec.setStrokeWidth(2 * u);
            drawHand(c, cx, cy, se * 6, 124 * u, 24 * u, 2 * u, sec);
            c.drawCircle(cx, cy, 7 * u, cap);
            capRing.setStrokeWidth(3 * u);
            c.drawCircle(cx, cy, 5.5f * u, capRing);
        }

        private void drawHand(Canvas c, float cx, float cy, float deg, float len, float tail, float w, Paint p) {
            double a = Math.toRadians(deg);
            float sx = (float) Math.sin(a), sy = (float) -Math.cos(a);
            p.setStrokeWidth(w);
            c.drawLine(cx - sx * tail, cy - sy * tail, cx + sx * len, cy + sy * len, p);
        }
    }
}
