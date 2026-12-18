package com.jetta.launcher;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.PixelFormat;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/**
 * Hep açık kalan servis: ses barını her uygulamanın üstünde tutar (izin ve ayar açıksa),
 * GPS ile yolculuğu kaydeder, ekran uyanınca karşılama ekranını açar.
 */
public class OverlayService extends Service {
    private static OverlayService instance;
    private WindowManager wm;
    private VolumeBar bar;
    private boolean shown, gpsOn;
    private LocationManager lm;

    private final LocationListener gps = new LocationListener() {
        @Override public void onLocationChanged(Location l) { TripStore.get(OverlayService.this).onLocation(l); }
        @Override public void onStatusChanged(String p, int s, Bundle b) {}
        @Override public void onProviderEnabled(String p) {}
        @Override public void onProviderDisabled(String p) {}
    };

    private final BroadcastReceiver screenRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_ON.equals(i.getAction())) {
                if (Ui.prefs(c).getBoolean("splashOnWake", true)) {
                    Intent m = new Intent(c, MainActivity.class).putExtra("splash", true)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    try { startActivity(m); } catch (Throwable ignored) {}
                }
            } else if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                TripStore.get(c).flush();
            }
        }
    };

    static void start(Context c) {
        Intent i = new Intent(c, OverlayService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Throwable ignored) {}
    }

    /** Ayar ya da izin değişince barı ekler/kaldırır, GPS'i yeniden dener. */
    static void refresh(Context c) {
        if (instance == null) { start(c); return; }
        instance.syncBar();
        instance.startGps();
    }

    static void setVisible(boolean v) {
        if (instance != null && instance.bar != null) instance.bar.setVisibility(v ? View.VISIBLE : View.GONE);
    }

    static boolean running() { return instance != null && instance.shown; }

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        goForeground();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screenRx, f);
        syncBar();
        startGps();
    }

    private void syncBar() {
        boolean want = Ui.overlayAllowed(this) && Ui.prefs(this).getBoolean("barOn", true);
        if (want && !shown) addBar();
        else if (!want && shown) { try { wm.removeView(bar); } catch (Throwable ignored) {} shown = false; }
    }

    private void addBar() {
        bar = new VolumeBar(this);
        int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        final WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                barWidth(bar.isCollapsed()), Ui.dp(this, 64), type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = Ui.dp(this, 18);
        lp.y = Ui.dp(this, 18);
        bar.setListener(new VolumeBar.Listener() {
            @Override public void onCollapsedChanged(boolean c) {
                lp.width = barWidth(c);
                try { wm.updateViewLayout(bar, lp); } catch (Throwable ignored) {}
            }
        });
        try { wm.addView(bar, lp); shown = true; } catch (Throwable e) { shown = false; }
    }

    private int barWidth(boolean collapsed) {
        int sw = getResources().getDisplayMetrics().widthPixels;
        return collapsed ? VolumeBar.collapsedWidth(this) : sw - 2 * Ui.dp(this, 18);
    }

    /** Ana ekrandaki barla aynı durumda kalsın. */
    static void syncCollapsed() {
        if (instance != null && instance.bar != null) instance.bar.syncCollapsed();
    }

    private void startGps() {
        if (gpsOn) return;
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        try {
            lm = (LocationManager) getSystemService(LOCATION_SERVICE);
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0, 0, gps, Looper.getMainLooper());
            gpsOn = true;
        } catch (Throwable ignored) {}
    }

    private void goForeground() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel("bar", "Jetta", NotificationManager.IMPORTANCE_MIN);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
        Notification n = new Notification.Builder(this, "bar")
                .setSmallIcon(R.drawable.ic_gauge)
                .setContentTitle("Jetta çalışıyor")
                .setOngoing(true).build();
        startForeground(1, n);
    }

    @Override public int onStartCommand(Intent i, int f, int id) { return START_STICKY; }

    @Override public void onDestroy() {
        TripStore.get(this).flush();
        try { unregisterReceiver(screenRx); } catch (Throwable ignored) {}
        if (gpsOn) { try { lm.removeUpdates(gps); } catch (Throwable ignored) {} }
        if (shown) { try { wm.removeView(bar); } catch (Throwable ignored) {} }
        shown = false;
        instance = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
