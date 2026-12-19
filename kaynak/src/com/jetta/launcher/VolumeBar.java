package com.jetta.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.view.MotionEvent;
import android.view.View;

/** Ekranın üstündeki boydan boya ses barı. Solda sessiz tuşu, sağda sürüklenen çubuk. */
public class VolumeBar extends View {
    private final AudioManager am;
    private final Paint glassFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glassStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint number = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF muteR = new RectF(), barR = new RectF(), colR = new RectF();
    private final Paint chev = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean collapsed, downOnCol;

    /** Küçültme/açma olunca dışarıya haber verir (pencere boyutu değişsin diye). */
    interface Listener { void onCollapsedChanged(boolean collapsed); }
    private Listener listener;
    void setListener(Listener l) { listener = l; }
    boolean isCollapsed() { return collapsed; }

    static int collapsedWidth(Context c) { return Ui.dp(c, 88); }

    void setCollapsed(boolean v) {
        if (collapsed == v) return;
        collapsed = v;
        Ui.prefs(getContext()).edit().putBoolean("barCollapsed", v).apply();
        requestLayout();
        if (listener != null) listener.onCollapsedChanged(v);
        invalidate();
    }

    /** Diğer ekranda değiştiyse kaydı okuyup uyar. */
    void syncCollapsed() {
        boolean v = Ui.prefs(getContext()).getBoolean("barCollapsed", false);
        if (v != collapsed) { collapsed = v; requestLayout(); if (listener != null) listener.onCollapsedChanged(v); invalidate(); }
    }
    private final Path clip = new Path();
    private final Drawable icMute, icLow, icHigh;
    private final float r, gap, muteW;
    private float frac;
    private boolean night;

    private void updateFill() {
        boolean n = Ui.isNight();
        if (n == night && fill.getShader() != null) return;
        night = n;
        int h = Math.max(1, getHeight());
        fill.setShader(n ? new LinearGradient(0, 0, 0, h, 0xFF4A4A57, 0xFF2C2C35, Shader.TileMode.CLAMP)
                : new LinearGradient(0, 0, 0, h, 0xFFFFFFFF, 0xFFDCE3EE, Shader.TileMode.CLAMP));
    }
    private boolean dragging, downOnMute;
    private int lastBeforeMute = -1;

    private final BroadcastReceiver volRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { if (!dragging) readVolume(); }
    };

    public VolumeBar(Context c) {
        super(c);
        am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        r = Ui.dp(c, 22);
        gap = Ui.dp(c, 14);
        muteW = Ui.dp(c, 88);
        glassStroke.setStyle(Paint.Style.STROKE);
        glassStroke.setStrokeWidth(Math.max(1, Ui.dp(c, 1)));
        glassStroke.setColor(0x22FFFFFF);
        label.setTypeface(Ui.medium());
        label.setTextSize(Ui.dp(c, 13));
        label.setLetterSpacing(0.2f);
        number.setTypeface(Ui.light());
        number.setTextSize(Ui.dp(c, 24));
        number.setTextAlign(Paint.Align.RIGHT);
        icMute = Ui.icon(c, R.drawable.ic_vol_mute, 0xFFFFFFFF);
        icLow = Ui.icon(c, R.drawable.ic_vol_low, 0xFFFFFFFF);
        icHigh = Ui.icon(c, R.drawable.ic_vol_high, 0xFFFFFFFF);
        chev.setStyle(Paint.Style.STROKE);
        chev.setStrokeWidth(Ui.dp(c, 2));
        chev.setStrokeCap(Paint.Cap.ROUND);
        chev.setStrokeJoin(Paint.Join.ROUND);
        chev.setColor(0xFFFFFFFF);
        collapsed = Ui.prefs(c).getBoolean("barCollapsed", false);
        setContentDescription("Ses seviyesi");
        readVolume();
    }

    private int max() { return Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)); }

    void readVolume() {
        frac = am.getStreamVolume(AudioManager.STREAM_MUSIC) / (float) max();
        invalidate();
    }

    private void apply(float f) {
        frac = Math.max(0f, Math.min(1f, f));
        int v = Math.round(frac * max());
        setSystemVolume(getContext(), am, v);
        invalidate();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getContext().registerReceiver(volRx, new IntentFilter("android.media.VOLUME_CHANGED_ACTION"));
        readVolume();
    }

    @Override protected void onDetachedFromWindow() {
        try { getContext().unregisterReceiver(volRx); } catch (Throwable ignored) {}
        super.onDetachedFromWindow();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float cw = Ui.dp(getContext(), 64);
        muteR.set(0, 0, muteW, h);
        colR.set(w - cw, 0, w, h);
        barR.set(muteW + gap, 0, Math.max(muteW + gap + 1, w - cw - gap), h);
        glassFill.setShader(new LinearGradient(0, 0, 0, h, 0x9A3A3A42, 0x911E1E26, Shader.TileMode.CLAMP));
        fill.setShader(null);
        updateFill();
        clip.reset();
        clip.addRoundRect(barR, r, r, Path.Direction.CW);
    }

    @Override protected void onDraw(Canvas c) {
        int h = getHeight();
        updateFill();
        if (collapsed) {
            // küçük hali: hoparlör + "aç" oku
            RectF all = new RectF(0, 0, Math.min(getWidth(), collapsedWidth(getContext())), h);
            c.drawRoundRect(all, r, r, glassFill);
            c.drawRoundRect(all, r, r, glassStroke);
            Drawable ci = frac <= 0.001f ? icMute : (frac < 0.5f ? icLow : icHigh);
            int s = Ui.dp(getContext(), 26);
            int x0 = (int) (all.left + Ui.dp(getContext(), 18)), y0 = (int) (h / 2f - s / 2f);
            ci.setBounds(x0, y0, x0 + s, y0 + s);
            ci.draw(c);
            float cx = all.right - Ui.dp(getContext(), 20), cy = h / 2f, d = Ui.dp(getContext(), 5);
            Path p = new Path();
            p.moveTo(cx - d / 2, cy - d); p.lineTo(cx + d / 2, cy); p.lineTo(cx - d / 2, cy + d);
            c.drawPath(p, chev);
            return;
        }
        // sessiz tuşu
        c.drawRoundRect(muteR, r, r, glassFill);
        c.drawRoundRect(muteR, r, r, glassStroke);
        Drawable ic = frac <= 0.001f ? icMute : (frac < 0.5f ? icLow : icHigh);
        int is = Ui.dp(getContext(), 28);
        int ix = (int) (muteR.centerX() - is / 2f), iy = (int) (muteR.centerY() - is / 2f);
        ic.setBounds(ix, iy, ix + is, iy + is);
        ic.draw(c);
        // çubuk
        c.drawRoundRect(barR, r, r, glassFill);
        float fw = barR.width() * frac;
        c.save();
        c.clipPath(clip);
        if (fw > 0) c.drawRect(barR.left, 0, barR.left + fw, h, fill);
        c.restore();
        c.drawRoundRect(barR, r, r, glassStroke);
        float base = h / 2f - (label.descent() + label.ascent()) / 2f;
        label.setColor(!night && fw > Ui.dp(getContext(), 64) ? 0xFF111114 : 0xFFFFFFFF);
        c.drawText("SES", barR.left + Ui.dp(getContext(), 26), base, label);
        float nb = h / 2f - (number.descent() + number.ascent()) / 2f;
        number.setColor(!night && frac > 0.9f ? 0xFF111114 : 0xFFFFFFFF);
        c.drawText(String.valueOf(Math.round(frac * 100)), barR.right - Ui.dp(getContext(), 26), nb, number);
        // küçültme tuşu
        c.drawRoundRect(colR, r, r, glassFill);
        c.drawRoundRect(colR, r, r, glassStroke);
        float cx = colR.centerX(), cy = colR.centerY(), d = Ui.dp(getContext(), 6);
        Path p = new Path();
        p.moveTo(cx + d / 2, cy - d); p.lineTo(cx - d / 2, cy); p.lineTo(cx + d / 2, cy + d);
        c.drawPath(p, chev);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (collapsed) { downOnCol = true; return true; }
                if (colR.contains(x, e.getY())) { downOnCol = true; return true; }
                if (muteR.contains(x, e.getY())) { downOnMute = true; return true; }
                if (x >= barR.left) {
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    apply((x - barR.left) / barR.width());
                    return true;
                }
                return false;
            case MotionEvent.ACTION_MOVE:
                if (dragging) apply((x - barR.left) / barR.width());
                return true;
            case MotionEvent.ACTION_UP:
                if (downOnCol) { setCollapsed(!collapsed); }
                else if (downOnMute && muteR.contains(x, e.getY())) toggleMute();
                dragging = false; downOnMute = false; downOnCol = false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                dragging = false; downOnMute = false; downOnCol = false;
                return true;
        }
        return super.onTouchEvent(e);
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    private void toggleMute() {
        int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (cur > 0) { lastBeforeMute = cur; apply(0); }
        else apply((lastBeforeMute > 0 ? lastBeforeMute : max() / 2) / (float) max());
    }

    /**
     * Bazı araç ekranlarında ses, Android'in "ses seviyesini doğrudan ayarla" komutunu dinlemiyor;
     * sadece ses tuşlarının kullandığı "bir kademe artır/azalt" yolunu dinliyor. Varsayılan yöntem
     * tuşlar gibi kademe kademe gider. Ayarlar > Ses > Ses barı yöntemi ile değiştirilebilir.
     * 0: tuş gibi kademe (önerilen), 1: doğrudan, 2: kademe + sistem ses paneli
     */
    static void setSystemVolume(Context c, AudioManager am, int target) {
        int mode = Ui.prefs(c).getInt("volMethod", 0);
        try {
            if (mode == 1) { am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0); return; }
            if (mode == 3) { // Microntek (MTCB/MTCD) ekranlar: ses çipe parametreyle gider
                int max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                am.setParameters("av_volume=" + Math.round(target * 30f / max));
                am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
                return;
            }
            if (mode == 4) { // ses tuşu olayı gönder (sistem tuşu gibi)
                int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC), guard = 0;
                while (cur != target && guard++ < 60) {
                    keyEvent(am, cur < target ? android.view.KeyEvent.KEYCODE_VOLUME_UP : android.view.KeyEvent.KEYCODE_VOLUME_DOWN);
                    int now = am.getStreamVolume(AudioManager.STREAM_MUSIC);
                    if (now == cur) break;
                    cur = now;
                }
                return;
            }
            int flags = mode == 2 ? AudioManager.FLAG_SHOW_UI : 0;
            int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
            int guard = 0;
            while (cur != target && guard++ < 60) {
                am.adjustSuggestedStreamVolume(cur < target ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, AudioManager.STREAM_MUSIC, flags);
                int now = am.getStreamVolume(AudioManager.STREAM_MUSIC);
                if (now == cur) { // kademe yolu tepki vermedi: doğrudan dene
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, target, flags);
                    break;
                }
                cur = now;
            }
        } catch (Throwable ignored) {}
    }

    static void keyEvent(AudioManager am, int code) {
        try {
            am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code));
            am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code));
        } catch (Throwable ignored) {}
    }
}
