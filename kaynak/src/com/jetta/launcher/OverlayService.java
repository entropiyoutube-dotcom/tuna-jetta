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
                applyStartVolume();
                h.postDelayed(enforceBright, 1500);
                h.postDelayed(new Runnable() { @Override public void run() { scanUsb(true); } }, 6500);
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

    private final android.os.Handler h = new android.os.Handler();
    private View edge;
    private boolean edgeShown;
    private final java.util.Set<String> seenUsb = new java.util.HashSet<>();
    private long lastAutoOpen;

    /** USB'ye iPhone ya da CarPlay adaptörü takılınca, seçilen BT telefon bağlanınca. */
    private final BroadcastReceiver connRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (android.hardware.usb.UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(a)) {
                android.hardware.usb.UsbDevice d = i.getParcelableExtra(android.hardware.usb.UsbManager.EXTRA_DEVICE);
                if (d != null && isCarPlayUsb(d)) autoOpen("usb");
                h.postDelayed(new Runnable() { @Override public void run() { scanUsb(false); } }, 500);
            } else if (android.hardware.usb.UsbManager.ACTION_USB_DEVICE_DETACHED.equals(a)) {
                scanUsb(false);
            } else if (android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED.equals(a)) {
                android.bluetooth.BluetoothDevice d = i.getParcelableExtra(android.bluetooth.BluetoothDevice.EXTRA_DEVICE);
                String want = Ui.prefs(c).getString("cpBt", "");
                if (d != null && !want.isEmpty() && want.equalsIgnoreCase(d.getAddress())) autoOpen("bt");
            }
        }
    };

    /** Apple (05AC) ya da bilinen CarPlay adaptörleri (Carlinkit 1314, eski 08E4). */
    static boolean isCarPlayUsb(android.hardware.usb.UsbDevice d) {
        int v = d.getVendorId();
        return v == 0x05AC || v == 0x1314 || v == 0x08E4;
    }

    /** Takılı cihazlara bakar. wake=true: ekran yeni açıldı, takılıysa CarPlay'i aç. */
    private void scanUsb(boolean wake) {
        try {
            android.hardware.usb.UsbManager um = (android.hardware.usb.UsbManager) getSystemService(USB_SERVICE);
            java.util.Set<String> now = new java.util.HashSet<>();
            boolean fresh = false, present = false;
            for (android.hardware.usb.UsbDevice d : um.getDeviceList().values()) {
                if (!isCarPlayUsb(d)) continue;
                String k = d.getVendorId() + ":" + d.getProductId() + ":" + d.getDeviceName();
                now.add(k);
                present = true;
                if (!seenUsb.contains(k)) fresh = true;
            }
            seenUsb.clear();
            seenUsb.addAll(now);
            if ((wake && present) || fresh) autoOpen("usb");
        } catch (Throwable ignored) {}
    }

    private void autoOpen(String why) {
        if (!Ui.prefs(this).getBoolean("autoCarPlay", true)) return;
        long t = System.currentTimeMillis();
        if (t - lastAutoOpen < 20000) return;
        lastAutoOpen = t;
        h.postDelayed(new Runnable() { @Override public void run() {
            Intent i = AppResolver.intentFor(OverlayService.this, "mirror", false);
            if (i != null) Actions.start(OverlayService.this, i);
        } }, "bt".equals(why) ? 1500 : 800);
    }

    /** Geri görüş kamerası ya da başka bir uygulama parlaklığı düşürürse geri yükseltir. */
    private final Runnable enforceBright = new Runnable() {
        @Override public void run() {
            if (!Ui.prefs(OverlayService.this).getBoolean("brightLock", true)) return;
            if (!Actions.canWriteSettings(OverlayService.this)) return;
            int want = Ui.prefs(OverlayService.this).getInt("brightLevel", 255);
            try {
                android.content.ContentResolver cr = getContentResolver();
                int mode = android.provider.Settings.System.getInt(cr, android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE, 0);
                int cur = android.provider.Settings.System.getInt(cr, android.provider.Settings.System.SCREEN_BRIGHTNESS, 255);
                if (mode != android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL || cur != want) Actions.setBrightness(OverlayService.this, want / 255f);
            } catch (Throwable ignored) {}
        }
    };

    private final android.database.ContentObserver brightObs = new android.database.ContentObserver(new android.os.Handler()) {
        @Override public void onChange(boolean self) {
            h.removeCallbacks(enforceBright);
            h.postDelayed(enforceBright, 800);
        }
    };

    static void enforceBrightnessNow() {
        if (instance != null) { instance.h.removeCallbacks(instance.enforceBright); instance.h.post(instance.enforceBright); }
    }

    private void applyStartVolume() {
        if (Ui.prefs(this).getBoolean("startVolOn", false)) Actions.setVolumePct(this, Ui.prefs(this).getInt("startVol", 35));
    }

    /** Sağ kenarda küçük tutamaç: dokun geri, basılı tut son uygulamalar, çift dokun ana ekran. */
    private void syncEdge() {
        boolean want = Ui.overlayAllowed(this) && Ui.prefs(this).getBoolean("edgeOn", false);
        if (want && !edgeShown) {
            edge = new View(this);
            edge.setBackground(Ui.solid(this, 0x66FFFFFF, 6));
            edge.setContentDescription("Geri");
            final android.view.GestureDetector g = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(android.view.MotionEvent e) { return true; }
                @Override public boolean onSingleTapConfirmed(android.view.MotionEvent e) { edgeAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK); return true; }
                @Override public boolean onDoubleTap(android.view.MotionEvent e) { Actions.home(OverlayService.this); return true; }
                @Override public void onLongPress(android.view.MotionEvent e) { edgeAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS); }
            });
            edge.setOnTouchListener(new View.OnTouchListener() {
                @Override public boolean onTouch(View v, android.view.MotionEvent e) { return g.onTouchEvent(e); }
            });
            int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE;
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(Ui.dp(this, 14), Ui.dp(this, 110), type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
            lp.x = Ui.dp(this, 3);
            try { wm.addView(edge, lp); edgeShown = true; } catch (Throwable e) { edgeShown = false; }
        } else if (!want && edgeShown) {
            try { wm.removeView(edge); } catch (Throwable ignored) {}
            edgeShown = false;
        }
    }

    private void edgeAction(int a) {
        if (!KeyService.global(a)) Ui.toast(this, "Geri tuşu için Ayarlar > Tuşlar'dan Jetta tuşlar iznini aç");
    }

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
        instance.syncEdge();
        instance.startGps();
    }

    static void setVisible(boolean v) {
        if (instance != null && instance.bar != null) instance.bar.setVisibility(v ? View.VISIBLE : View.GONE);
        if (instance != null && instance.edge != null) instance.edge.setVisibility(v ? View.VISIBLE : View.GONE);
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
        IntentFilter cf = new IntentFilter(android.hardware.usb.UsbManager.ACTION_USB_DEVICE_ATTACHED);
        cf.addAction(android.hardware.usb.UsbManager.ACTION_USB_DEVICE_DETACHED);
        cf.addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED);
        registerReceiver(connRx, cf);
        Ui.init(this);
        applyStartVolume();
        try {
            getContentResolver().registerContentObserver(android.provider.Settings.System.getUriFor(android.provider.Settings.System.SCREEN_BRIGHTNESS), false, brightObs);
            getContentResolver().registerContentObserver(android.provider.Settings.System.getUriFor(android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE), false, brightObs);
        } catch (Throwable ignored) {}
        h.postDelayed(enforceBright, 2000);
        h.postDelayed(new Runnable() { @Override public void run() { scanUsb(true); } }, 8000);
        syncBar();
        syncEdge();
        startGps();
    }

    private void syncBar() {
        boolean want = Ui.overlayAllowed(this) && Ui.prefs(this).getBoolean("volBar", true) && Ui.prefs(this).getBoolean("barOn", true);
        if (want && !shown) addBar();
        else if (!want && shown) { try { wm.removeView(bar); } catch (Throwable ignored) {} shown = false; }
    }

    private void addBar() {
        bar = new VolumeBar(this);
        int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        final WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                barWidth(bar.isCollapsed()), Ui.dp(this, 56), type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = Ui.dp(this, 18);
        lp.y = Ui.dp(this, 16);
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
        return collapsed ? VolumeBar.collapsedWidth(this) : sw - Ui.dp(this, 18 + 18 + MainActivity.STATUS_W + 10);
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
        try { unregisterReceiver(connRx); } catch (Throwable ignored) {}
        try { getContentResolver().unregisterContentObserver(brightObs); } catch (Throwable ignored) {}
        if (edgeShown) { try { wm.removeView(edge); } catch (Throwable ignored) {} }
        h.removeCallbacksAndMessages(null);
        if (gpsOn) { try { lm.removeUpdates(gps); } catch (Throwable ignored) {} }
        if (shown) { try { wm.removeView(bar); } catch (Throwable ignored) {} }
        shown = false;
        instance = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
