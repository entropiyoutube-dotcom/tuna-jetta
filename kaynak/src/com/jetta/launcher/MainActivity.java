package com.jetta.launcher;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static boolean splashDone;
    private static final Locale TR = new Locale("tr", "TR");

    private final Handler h = new Handler();
    private FrameLayout topSlot, splash;
    private VolumeBar inlineBar;
    private TextView timeTv, dateTv, songTv, artistTv, posTv, durTv;
    private ImageView artIv, playIv;
    private ProgressLine progress;
    private MediaSessionManager msm;
    private MediaController controller;
    private SharedPreferences prefs;
    private View nightDim;
    private ImageView homeBtn, wallView;
    private static final int PICK_WALL = 21;
    private TextView nightChip;
    private Boolean appliedNight;
    private static final int LOC_REQ = 11;
    private FrameLayout pages;
    private View homePage, dot1, dot2;
    private AppDrawer drawer;
    private boolean drawerOpen;
    private android.view.GestureDetector swipe;
    private float downY;
    private final BroadcastReceiver pkgRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { if (drawer != null) drawer.reload(); }
    };

    private final BroadcastReceiver timeRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { updateTime(); applyNight(false); }
    };

    // ---------- yaşam döngüsü ----------

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("main", MODE_PRIVATE);
        setContentView(build());
        if (!splashDone || getIntent().getBooleanExtra("splash", false)) { splashDone = false; runSplash(); }
        else splash.setVisibility(View.GONE);
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (drawerOpen) showDrawer(false);
        if (i.getBooleanExtra("splash", false) && splash.getVisibility() != View.VISIBLE) {
            splashDone = false;
            splash.setAlpha(1f);
            splash.setVisibility(View.VISIBLE);
            runSplash();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        immersive();
        updateTime();
        applyNight(true);
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(timeRx, f);
        if (splashDone) afterSplash();
        h.post(progressTick);
    }

    @Override protected void onPause() {
        try { unregisterReceiver(timeRx); } catch (Throwable ignored) {}
        h.removeCallbacks(progressTick);
        detachMedia();
        super.onPause();
    }

    @Override public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) immersive();
    }

    @Override public void onBackPressed() { if (drawerOpen) showDrawer(false); /* ana ekranda geri tuşu bir şey yapmaz */ }

    @Override protected void onDestroy() {
        try { unregisterReceiver(pkgRx); } catch (Throwable ignored) {}
        super.onDestroy();
    }

    /** Yatay kaydırmayı yakalar; üstteki ses barında başlayan hareketler sayılmaz (orada ses ayarlanıyor). */
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) downY = e.getY();
        boolean overBar = downY < dp(18 + 64 + 7);
        boolean splashOn = splash != null && splash.getVisibility() == View.VISIBLE;
        if (swipe != null && !overBar && !splashOn && swipe.onTouchEvent(e)) {
            android.view.MotionEvent c = android.view.MotionEvent.obtain(e);
            c.setAction(android.view.MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(c);
            c.recycle();
            return true;
        }
        return super.dispatchTouchEvent(e);
    }

    private View dotView() {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(7), dp(7)));
        return v;
    }

    private void updateDots() {
        GradientDrawable on = new GradientDrawable(); on.setShape(GradientDrawable.OVAL); on.setColor(0xE6FFFFFF);
        GradientDrawable off = new GradientDrawable(); off.setShape(GradientDrawable.OVAL); off.setColor(0x59FFFFFF);
        dot1.setBackground(drawerOpen ? off : on);
        dot2.setBackground(drawerOpen ? on : off);
    }

    private void showDrawer(boolean open) {
        if (drawerOpen == open) return;
        drawerOpen = open;
        float w = pages.getWidth();
        if (open) {
            drawer.setTranslationX(w);
            drawer.setVisibility(View.VISIBLE);
            drawer.animate().translationX(0).setDuration(260).start();
            homePage.animate().translationX(-w).setDuration(260).withEndAction(new Runnable() {
                @Override public void run() { homePage.setVisibility(View.INVISIBLE); }
            }).start();
        } else {
            homePage.setVisibility(View.VISIBLE);
            homePage.animate().translationX(0).setDuration(260).start();
            drawer.animate().translationX(w).setDuration(260).withEndAction(new Runnable() {
                @Override public void run() { drawer.setVisibility(View.INVISIBLE); }
            }).start();
        }
        updateDots();
    }

    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    private void afterSplash() {
        OverlayService.start(this);
        h.postDelayed(new Runnable() { @Override public void run() { syncTopBar(); } }, 700);
        syncTopBar();
        attachMedia();
        askPermissionsOnce();
    }

    /** Overlay çalışıyorsa üstteki yer boş kalır (bar zaten orada), çalışmıyorsa ana ekrana kendi barını koyar. */
    private void syncTopBar() {
        inlineBar.syncCollapsed();
        OverlayService.syncCollapsed();
        boolean overlay = OverlayService.running();
        inlineBar.setVisibility(overlay ? View.INVISIBLE : View.VISIBLE);
    }

    // ---------- izinler ----------

    private void askPermissionsOnce() {
        if (!Ui.overlayAllowed(this) && !prefs.getBoolean("askedOverlay", false)) {
            prefs.edit().putBoolean("askedOverlay", true).apply();
            dialog("Ses barı her ekranda görünsün mü?",
                    "Harita, ZLink ya da başka bir uygulama açıkken de ses barının üstte kalması için \"Diğer uygulamaların üzerinde göster\" iznini aç.",
                    new Runnable() { @Override public void run() { openOverlaySettings(); } });
            return;
        }
        if (!Ui.listenerAllowed(this) && !prefs.getBoolean("askedListener", false)) {
            prefs.edit().putBoolean("askedListener", true).apply();
            dialog("Çalan şarkı görünsün mü?",
                    "Müzik kartında şarkı adını göstermek ve çalmayı kontrol etmek için listede \"Jetta müzik\" iznini aç.",
                    new Runnable() { @Override public void run() { openListenerSettings(); } });
            return;
        }
        if (!locationAllowed() && !prefs.getBoolean("askedLocation", false)) {
            prefs.edit().putBoolean("askedLocation", true).apply();
            askLocation();
        }
    }

    private boolean locationAllowed() {
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private void askLocation() {
        if (Build.VERSION.SDK_INT >= 23) requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION}, LOC_REQ);
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (code == LOC_REQ) OverlayService.refresh(this);
    }

    private void dialog(String title, String msg, final Runnable ok) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(title).setMessage(msg)
                .setPositiveButton("İzin ver", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { ok.run(); }
                })
                .setNegativeButton("Şimdi değil", null).show();
    }

    private void openOverlaySettings() {
        if (Build.VERSION.SDK_INT < 23) return;
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        } catch (Throwable e) {
            try { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)); } catch (Throwable ignored) {}
        }
    }

    private void openListenerSettings() {
        try { startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); } catch (Throwable ignored) {}
    }

    private void openHomeSettings() {
        try { startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); }
        catch (Throwable e) { try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Throwable ignored) {} }
    }

    // ---------- arayüz ----------

    private int dp(float v) { return Ui.dp(this, v); }

    private View build() {
        FrameLayout root = new FrameLayout(this);
        ImageView wall = new ImageView(this);
        wall.setScaleType(ImageView.ScaleType.CENTER_CROP);
        wallView = wall;
        wall.setImageBitmap(Ui.wallpaper(this));
        root.addView(wall, new FrameLayout.LayoutParams(-1, -1));
        nightDim = new View(this);
        nightDim.setBackgroundColor(0x73000000);
        root.addView(nightDim, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(18), dp(18), dp(18), dp(18));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        topSlot = new FrameLayout(this);
        inlineBar = new VolumeBar(this);
        topSlot.addView(inlineBar, new FrameLayout.LayoutParams(inlineBar.isCollapsed() ? VolumeBar.collapsedWidth(this) : -1, -1));
        inlineBar.setListener(new VolumeBar.Listener() {
            @Override public void onCollapsedChanged(boolean c) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) inlineBar.getLayoutParams();
                lp.width = c ? VolumeBar.collapsedWidth(MainActivity.this) : -1;
                inlineBar.setLayoutParams(lp);
                OverlayService.syncCollapsed();
            }
        });
        col.addView(topSlot, new LinearLayout.LayoutParams(-1, dp(64)));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        pages = new FrameLayout(this);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, 0, 1);
        rlp.topMargin = dp(14);
        col.addView(pages, rlp);
        homePage = row;
        pages.addView(row, new FrameLayout.LayoutParams(-1, -1));
        drawer = new AppDrawer(this);
        drawer.setVisibility(View.INVISIBLE);
        pages.addView(drawer, new FrameLayout.LayoutParams(-1, -1));

        // sayfa noktaları
        LinearLayout dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        dot1 = dotView(); dot2 = dotView();
        dots.addView(dot1);
        LinearLayout.LayoutParams d2 = new LinearLayout.LayoutParams(dp(7), dp(7));
        d2.leftMargin = dp(8);
        dots.addView(dot2, d2);
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(-2, dp(10), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        dlp.bottomMargin = dp(5);
        root.addView(dots, dlp);
        updateDots();

        swipe = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onFling(android.view.MotionEvent e1, android.view.MotionEvent e2, float vx, float vy) {
                if (e1 == null || e2 == null) return false;
                float dx = e2.getX() - e1.getX(), dy = e2.getY() - e1.getY();
                if (Math.abs(dx) < dp(80) || Math.abs(dx) < Math.abs(dy) * 1.5f || Math.abs(vx) < 600) return false;
                if (dx < 0 && !drawerOpen) { showDrawer(true); return true; }
                if (dx > 0 && drawerOpen) { showDrawer(false); return true; }
                return false;
            }
        });

        row.addView(dock(), new LinearLayout.LayoutParams(dp(88), -1));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(dp(392), -1);
        llp.leftMargin = dp(14);
        row.addView(left, llp);
        left.addView(clockCard(), new LinearLayout.LayoutParams(-1, dp(196)));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, 0, 1);
        mlp.topMargin = dp(14);
        left.addView(musicCard(), mlp);

        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(0, -1, 1);
        alp.leftMargin = dp(14);
        row.addView(appsPanel(), alp);

        splash = splashLayer();
        IntentFilter pf = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        registerReceiver(pkgRx, pf);
        root.addView(splash, new FrameLayout.LayoutParams(-1, -1));
        return root;
    }

    private Bitmap asset(String name) {
        try (InputStream in = getAssets().open(name)) { return BitmapFactory.decodeStream(in); }
        catch (Throwable e) { return null; }
    }

    private View dock() {
        LinearLayout d = new LinearLayout(this);
        d.setOrientation(LinearLayout.VERTICAL);
        d.setGravity(Gravity.CENTER_HORIZONTAL);
        d.setBackground(Ui.glass(this, 26));
        d.setPadding(0, dp(14), 0, dp(14));

        homeBtn = dockBtn(R.drawable.ic_grid, 0xFF111114, Ui.solid(this, 0xFFFFFFFF, 20));
        homeBtn.setContentDescription("Ana ekran");
        homeBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showDrawer(false); } });
        d.addView(homeBtn, dockLp(false));
        addDock(d, R.drawable.ic_nav, 0xFF7DB7FF, "maps");
        addDock(d, R.drawable.ic_music, 0xFFFF8FA8, "music");
        addDock(d, R.drawable.ic_phone, 0xFF7FE3A0, "phone");
        d.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
        ImageView set = dockBtn(R.drawable.ic_sliders, 0xFFFFFFFF, Ui.solid(this, 0x12FFFFFF, 20));
        set.setContentDescription("Jetta ayarları");
        set.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { jettaMenu(); } });
        d.addView(set, dockLp(false));
        return d;
    }

    private void addDock(LinearLayout d, int icon, int tint, final String key) {
        ImageView b = dockBtn(icon, tint, Ui.solid(this, 0x12FFFFFF, 20));
        b.setContentDescription(AppResolver.title(key));
        b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { AppResolver.launch(MainActivity.this, key); } });
        b.setOnLongClickListener(new View.OnLongClickListener() { @Override public boolean onLongClick(View v) { AppResolver.pick(MainActivity.this, key); return true; } });
        d.addView(b, dockLp(true));
    }

    private LinearLayout.LayoutParams dockLp(boolean gapTop) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(60), dp(60));
        if (gapTop) lp.topMargin = dp(12);
        return lp;
    }

    private ImageView dockBtn(int icon, int tint, GradientDrawable bg) {
        ImageView v = new ImageView(this);
        v.setImageDrawable(Ui.icon(this, icon, tint));
        v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        v.setPadding(dp(17), dp(17), dp(17), dp(17));
        v.setBackground(bg);
        v.setClickable(true);
        return v;
    }

    private void jettaMenu() {
        final boolean barOn = prefs.getBoolean("barOn", true);
        final boolean wake = prefs.getBoolean("splashOnWake", true);
        String[] items = {"Yolculuk", "Araçlar", "Saat ekranı",
                "Ses barı (her ekranda): " + (barOn ? "Açık" : "Kapalı"),
                "Uyanınca karşılama: " + (wake ? "Açık" : "Kapalı"),
                "Ses barı izni", "Müzik izni", "Konum izni (Yolculuk)", "Varsayılan ana ekran", "Telefon ayarları",
                "Duvar kağıdı seç", "Varsayılan duvar kağıdı"};
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Jetta " + versionName())
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        switch (w) {
                            case 0: startActivity(new Intent(MainActivity.this, StatsActivity.class)); break;
                            case 1: startActivity(new Intent(MainActivity.this, ToolsActivity.class)); break;
                            case 2: startActivity(new Intent(MainActivity.this, ClockActivity.class)); break;
                            case 3: prefs.edit().putBoolean("barOn", !barOn).apply(); OverlayService.refresh(MainActivity.this);
                                h.postDelayed(new Runnable() { @Override public void run() { syncTopBar(); } }, 400); break;
                            case 4: prefs.edit().putBoolean("splashOnWake", !wake).apply(); break;
                            case 5: openOverlaySettings(); break;
                            case 6: openListenerSettings(); break;
                            case 7: if (locationAllowed()) android.widget.Toast.makeText(MainActivity.this, "Konum izni zaten açık", android.widget.Toast.LENGTH_SHORT).show(); else askLocation(); break;
                            case 8: openHomeSettings(); break;
                            case 10: pickWallpaper(); break;
                            case 11: new java.io.File(getFilesDir(), "wallpaper.img").delete(); wallView.setImageBitmap(Ui.wallpaper(MainActivity.this)); break;
                            default: AppResolver.launch(MainActivity.this, "settings");
                        }
                    }
                }).show();
    }

    private void pickWallpaper() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        try { startActivityForResult(i, PICK_WALL); }
        catch (Throwable e) {
            try { startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), PICK_WALL); } catch (Throwable ignored) {}
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req != PICK_WALL || res != RESULT_OK || data == null || data.getData() == null) return;
        final android.net.Uri u = data.getData();
        new Thread(new Runnable() {
            @Override public void run() {
                // seçilen dosyayı olduğu gibi (orijinal boyutunda) kopyalar
                java.io.File tmp = new java.io.File(getFilesDir(), "wallpaper.tmp");
                boolean ok = false;
                try (InputStream in = getContentResolver().openInputStream(u);
                     java.io.FileOutputStream out = new java.io.FileOutputStream(tmp)) {
                    byte[] buf = new byte[65536]; int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    ok = true;
                } catch (Throwable ignored) {}
                final boolean done = ok && tmp.renameTo(new java.io.File(getFilesDir(), "wallpaper.img"));
                h.post(new Runnable() { @Override public void run() {
                    if (done) wallView.setImageBitmap(Ui.wallpaper(MainActivity.this));
                    android.widget.Toast.makeText(MainActivity.this, done ? "Duvar kağıdı değişti" : "Görsel açılamadı", android.widget.Toast.LENGTH_SHORT).show();
                } });
            }
        }).start();
    }

    private String versionName() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Throwable e) { return ""; }
    }

    private View clockCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.glass(this, 26));
        c.setPadding(dp(26), dp(20), dp(26), dp(20));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand = Ui.text(this, "JETTA", 13, 0xFFFFFFFF, Ui.brand(this));
        brand.setLetterSpacing(0.38f);
        head.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        nightChip = Ui.text(this, "Gece modu", 13, 0xB8FFFFFF, Ui.regular());
        android.graphics.drawable.Drawable moon = Ui.icon(this, R.drawable.ic_moon, 0xFFC7CEFF);
        moon.setBounds(0, 0, dp(14), dp(14));
        nightChip.setCompoundDrawables(moon, null, null, null);
        nightChip.setCompoundDrawablePadding(dp(6));
        head.addView(nightChip);
        c.addView(head);
        c.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
        timeTv = Ui.text(this, "--:--", 82, 0xFFFFFFFF, Ui.thin());
        timeTv.setLetterSpacing(-0.03f);
        c.addView(timeTv);
        dateTv = Ui.text(this, "", 17, 0xB8FFFFFF, Ui.regular());
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.topMargin = dp(8);
        c.addView(dateTv, dlp);
        c.setClickable(true);
        c.setContentDescription("Saat ekranını aç");
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, ClockActivity.class)); }
        });
        return c;
    }

    private void updateTime() {
        if (timeTv == null) return;
        Date n = new Date();
        timeTv.setText(new SimpleDateFormat("HH:mm", TR).format(n));
        dateTv.setText(new SimpleDateFormat("d MMMM EEEE", TR).format(n));
    }

    private View musicCard() {
        FrameLayout card = new FrameLayout(this);
        card.setBackground(Ui.glass(this, 26));
        Ui.roundClip(card, dp(26));

        View glow = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setColors(new int[]{0x52FF5082, 0x00FF5082});
        g.setGradientRadius(dp(160));
        glow.setBackground(g);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(dp(320), dp(260));
        glp.leftMargin = -dp(60); glp.topMargin = -dp(80);
        card.addView(glow, glp);

        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(26), dp(20), dp(26), dp(18));
        card.addView(c, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        artIv = new ImageView(this);
        artIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Ui.roundClip(artIv, dp(18));
        setDefaultArt();
        top.addView(artIv, new LinearLayout.LayoutParams(dp(92), dp(92)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView lab = Ui.text(this, "ŞİMDİ ÇALIYOR", 11, 0xFFFF9DB4, Ui.medium());
        lab.setLetterSpacing(0.22f);
        texts.addView(lab);
        songTv = Ui.text(this, "Müzik çalmıyor", 23, 0xFFFFFFFF, Ui.medium());
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = dp(6);
        texts.addView(songTv, slp);
        artistTv = Ui.text(this, "", 16, 0xB3FFFFFF, Ui.regular());
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
        alp.topMargin = dp(3);
        texts.addView(artistTv, alp);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1);
        tlp.leftMargin = dp(18);
        top.addView(texts, tlp);
        c.addView(top);

        c.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
        progress = new ProgressLine(this);
        c.addView(progress, new LinearLayout.LayoutParams(-1, dp(14)));
        LinearLayout times = new LinearLayout(this);
        posTv = Ui.text(this, "0:00", 12, 0xA6FFFFFF, Ui.regular());
        durTv = Ui.text(this, "", 12, 0xA6FFFFFF, Ui.regular());
        times.addView(posTv, new LinearLayout.LayoutParams(0, -2, 1));
        times.addView(durTv);
        LinearLayout.LayoutParams tmlp = new LinearLayout.LayoutParams(-1, -2);
        tmlp.topMargin = dp(6);
        c.addView(times, tmlp);
        c.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));

        LinearLayout ctr = new LinearLayout(this);
        ctr.setGravity(Gravity.CENTER);
        ImageView prev = roundBtn(R.drawable.ic_prev, 58, false);
        prev.setContentDescription("Önceki");
        prev.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (controller != null) controller.getTransportControls().skipToPrevious(); } });
        playIv = roundBtn(R.drawable.ic_play, 74, true);
        playIv.setContentDescription("Oynat");
        playIv.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { playPause(); } });
        ImageView next = roundBtn(R.drawable.ic_next, 58, false);
        next.setContentDescription("Sonraki");
        next.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (controller != null) controller.getTransportControls().skipToNext(); } });
        ctr.addView(prev, new LinearLayout.LayoutParams(dp(58), dp(58)));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(74), dp(74));
        plp.leftMargin = dp(34); plp.rightMargin = dp(34);
        ctr.addView(playIv, plp);
        ctr.addView(next, new LinearLayout.LayoutParams(dp(58), dp(58)));
        c.addView(ctr, new LinearLayout.LayoutParams(-1, -2));

        top.setClickable(true);
        top.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!Ui.listenerAllowed(MainActivity.this)) openListenerSettings();
                else AppResolver.launch(MainActivity.this, "music");
            }
        });
        return card;
    }

    private void applyNight(boolean force) {
        boolean n = Ui.isNight();
        if (!force && appliedNight != null && appliedNight == n) return;
        appliedNight = n;
        if (nightDim == null) return;
        nightDim.setVisibility(n ? View.VISIBLE : View.GONE);
        nightChip.setVisibility(n ? View.VISIBLE : View.INVISIBLE);
        homeBtn.setImageDrawable(Ui.icon(this, R.drawable.ic_grid, n ? 0xFFFFFFFF : 0xFF111114));
        android.graphics.drawable.GradientDrawable hb = Ui.solid(this, n ? 0xFF0B0B0F : 0xFFFFFFFF, 20);
        if (n) hb.setStroke(Math.max(1, dp(1)), 0x38FFFFFF);
        homeBtn.setBackground(hb);
        GradientDrawable pb = new GradientDrawable();
        pb.setShape(GradientDrawable.OVAL);
        pb.setColor(n ? 0xFF0B0B0F : 0xFFFFFFFF);
        if (n) pb.setStroke(Math.max(1, dp(1)), 0x40FFFFFF);
        playIv.setBackground(pb);
        progress.setNight(n);
        inlineBar.invalidate();
        renderMedia();
    }

    private void setDefaultArt() {
        artIv.setImageDrawable(Ui.icon(this, R.drawable.ic_music, 0xFFFFFFFF));
        artIv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        artIv.setPadding(dp(25), dp(25), dp(25), dp(25));
        artIv.setBackground(Ui.tile(this, 0xFFFF6B8E, 0xFFC2185B, 18));
    }

    private ImageView roundBtn(int icon, int sizeDp, boolean primary) {
        ImageView v = new ImageView(this);
        v.setImageDrawable(Ui.icon(this, icon, primary ? 0xFF111114 : 0xFFFFFFFF));
        v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int p = dp(primary ? 22 : 16);
        v.setPadding(p, p, p, p);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(primary ? 0xFFFFFFFF : 0x12FFFFFF);
        if (!primary) g.setStroke(Math.max(1, dp(1)), 0x24FFFFFF);
        v.setBackground(g);
        v.setClickable(true);
        return v;
    }

    private View appsPanel() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setBackground(Ui.glass(this, 26));
        p.setPadding(dp(10), dp(10), dp(10), dp(10));
        int[][] colors = {
                {0xFF4DA3FF, 0xFF0A5BD6}, {0xFFFF6B8E, 0xFFC2185B}, {0xFF5BE38A, 0xFF16A34A},
                {0xFFFFB547, 0xFFE06A00}, {0xFF8B8AFF, 0xFF4338CA}, {0xFF6EE0FF, 0xFF0891B2},
                {0xFFD98BFF, 0xFF9333EA}, {0xFF5EEAD4, 0xFF0F766E}, {0xFF9CA3AF, 0xFF4B5563}};
        int[] icons = {R.drawable.ic_nav, R.drawable.ic_music, R.drawable.ic_phone, R.drawable.ic_radio,
                R.drawable.ic_mirror, R.drawable.ic_camera, R.drawable.ic_video, R.drawable.ic_gauge, R.drawable.ic_sliders};
        for (int r = 0; r < 3; r++) {
            LinearLayout row = new LinearLayout(this);
            p.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));
            for (int k = 0; k < 3; k++) {
                int i = r * 3 + k;
                row.addView(tile(AppResolver.KEYS[i], icons[i], colors[i]), new LinearLayout.LayoutParams(0, -1, 1));
            }
        }
        return p;
    }

    private View tile(final String key, int icon, int[] col) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        t.setClipChildren(false);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(Ui.icon(this, icon, 0xFFFFFFFF));
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iv.setPadding(dp(20), dp(20), dp(20), dp(20));
        iv.setBackground(Ui.tile(this, col[0], col[1], 24));
        iv.setElevation(dp(6));
        t.addView(iv, new LinearLayout.LayoutParams(dp(76), dp(76)));
        TextView l = Ui.text(this, AppResolver.title(key), 13, 0xE0FFFFFF, Ui.medium());
        l.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = dp(9);
        t.addView(l, lp);
        t.setClickable(true);
        t.setContentDescription(AppResolver.title(key));
        if ("trip".equals(key)) {
            t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, StatsActivity.class)); } });
            return t;
        }
        t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { AppResolver.launch(MainActivity.this, key); } });
        t.setOnLongClickListener(new View.OnLongClickListener() { @Override public boolean onLongClick(View v) { AppResolver.pick(MainActivity.this, key); return true; } });
        return t;
    }

    // ---------- karşılama ----------

    private FrameLayout splashLayer() {
        FrameLayout s = new FrameLayout(this);
        s.setBackgroundColor(0xFF000000);
        s.setClickable(true);
        ImageView logo = new ImageView(this);
        logo.setImageBitmap(asset("logo.png"));
        logo.setTag("logo");
        s.addView(logo, new FrameLayout.LayoutParams(dp(220), dp(220), Gravity.CENTER));
        TextView name = Ui.text(this, "JETTA", 88, 0xFFFFFFFF, Ui.brand(this));
        name.setLetterSpacing(0.14f);
        name.setTag("name");
        s.addView(name, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        return s;
    }

    private void runSplash() {
        final View logo = splash.findViewWithTag("logo");
        final TextView name = (TextView) splash.findViewWithTag("name");
        logo.setAlpha(0f); logo.setScaleX(0.9f); logo.setScaleY(0.9f);
        name.setAlpha(0f);
        logo.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(200).setDuration(900).start();
        h.postDelayed(new Runnable() { @Override public void run() {
            logo.animate().alpha(0f).scaleX(1.04f).scaleY(1.04f).setStartDelay(0).setDuration(900).start();
        } }, 2300);
        h.postDelayed(new Runnable() { @Override public void run() {
            name.animate().alpha(1f).setDuration(1000).start();
            ValueAnimator va = ValueAnimator.ofFloat(0.25f, 0.14f);
            va.setDuration(1000);
            va.setInterpolator(new android.view.animation.DecelerateInterpolator());
            va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(ValueAnimator a) { name.setLetterSpacing((Float) a.getAnimatedValue()); }
            });
            va.start();
        } }, 3100);
        h.postDelayed(new Runnable() { @Override public void run() {
            splash.animate().alpha(0f).setDuration(600).withEndAction(new Runnable() {
                @Override public void run() {
                    splash.setVisibility(View.GONE);
                    splashDone = true;
                    afterSplash();
                }
            }).start();
        } }, 5200);
    }

    // ---------- müzik ----------

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsChanged =
            new MediaSessionManager.OnActiveSessionsChangedListener() {
                @Override public void onActiveSessionsChanged(List<MediaController> list) { pickController(list); }
            };

    private final MediaController.Callback mediaCb = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata m) { renderMedia(); }
        @Override public void onPlaybackStateChanged(PlaybackState s) { renderMedia(); }
        @Override public void onSessionDestroyed() { controller = null; renderMedia(); }
    };

    private void attachMedia() {
        if (!Ui.listenerAllowed(this)) { renderMedia(); return; }
        try {
            msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            ComponentName cn = new ComponentName(this, MediaListener.class);
            msm.addOnActiveSessionsChangedListener(sessionsChanged, cn);
            pickController(msm.getActiveSessions(cn));
        } catch (Throwable e) { renderMedia(); }
    }

    private void detachMedia() {
        try { if (msm != null) msm.removeOnActiveSessionsChangedListener(sessionsChanged); } catch (Throwable ignored) {}
        if (controller != null) { try { controller.unregisterCallback(mediaCb); } catch (Throwable ignored) {} }
        controller = null;
    }

    private void pickController(List<MediaController> list) {
        MediaController best = null;
        if (list != null) {
            for (MediaController m : list) {
                PlaybackState s = m.getPlaybackState();
                if (s != null && s.getState() == PlaybackState.STATE_PLAYING) { best = m; break; }
            }
            if (best == null && !list.isEmpty()) best = list.get(0);
        }
        if (controller != null) { try { controller.unregisterCallback(mediaCb); } catch (Throwable ignored) {} }
        controller = best;
        if (controller != null) controller.registerCallback(mediaCb, h);
        renderMedia();
    }

    private boolean isPlaying() {
        if (controller == null) return false;
        PlaybackState s = controller.getPlaybackState();
        return s != null && s.getState() == PlaybackState.STATE_PLAYING;
    }

    private void playPause() {
        if (controller == null) { AppResolver.launch(this, "music"); return; }
        if (isPlaying()) controller.getTransportControls().pause();
        else controller.getTransportControls().play();
    }

    private void renderMedia() {
        if (songTv == null) return;
        if (!Ui.listenerAllowed(this)) {
            songTv.setText("Müzik izni gerekli");
            artistTv.setText("Dokun ve \"Jetta müzik\" iznini aç");
            setDefaultArt();
        } else if (controller == null || controller.getMetadata() == null) {
            songTv.setText("Müzik çalmıyor");
            artistTv.setText("Oynat'a bas, müzik uygulaması açılsın");
            setDefaultArt();
        } else {
            MediaMetadata m = controller.getMetadata();
            String t = m.getString(MediaMetadata.METADATA_KEY_TITLE);
            String a = m.getString(MediaMetadata.METADATA_KEY_ARTIST);
            songTv.setText(t != null ? t : "Bilinmeyen şarkı");
            artistTv.setText(a != null ? a : "");
            Bitmap art = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (art == null) art = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
            if (art != null) {
                artIv.setPadding(0, 0, 0, 0);
                artIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                artIv.setBackground(null);
                artIv.setImageBitmap(art);
            } else setDefaultArt();
        }
        boolean playing = isPlaying();
        playIv.setImageDrawable(Ui.icon(this, playing ? R.drawable.ic_pause : R.drawable.ic_play, Ui.isNight() ? 0xFFFFFFFF : 0xFF111114));
        playIv.setContentDescription(playing ? "Duraklat" : "Oynat");
        renderProgress();
    }

    private void renderProgress() {
        if (progress == null) return;
        long dur = 0, pos = 0;
        if (controller != null) {
            MediaMetadata m = controller.getMetadata();
            if (m != null) dur = m.getLong(MediaMetadata.METADATA_KEY_DURATION);
            PlaybackState s = controller.getPlaybackState();
            if (s != null) {
                pos = s.getPosition();
                if (s.getState() == PlaybackState.STATE_PLAYING && s.getLastPositionUpdateTime() > 0) {
                    pos += (long) ((SystemClock.elapsedRealtime() - s.getLastPositionUpdateTime()) * s.getPlaybackSpeed());
                }
            }
        }
        if (dur > 0) pos = Math.max(0, Math.min(pos, dur));
        progress.set(dur > 0 ? pos / (float) dur : 0f);
        posTv.setText(fmt(pos));
        durTv.setText(dur > 0 ? "-" + fmt(dur - pos) : "");
    }

    private static String fmt(long ms) {
        long s = ms / 1000;
        return (s / 60) + ":" + String.format(Locale.ROOT, "%02d", s % 60);
    }

    private final Runnable progressTick = new Runnable() {
        @Override public void run() {
            if (isPlaying()) renderProgress();
            h.postDelayed(this, 1000);
        }
    };

    /** İnce ilerleme çizgisi + tutamaç. */
    static class ProgressLine extends View {
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float f;
        ProgressLine(Context c) {
            super(c);
            track.setColor(0x2EFFFFFF);
            fill.setColor(0xFFFFFFFF);
        }
        void set(float v) { if (Math.abs(v - f) > 0.0005f) { f = v; invalidate(); } }
        void setNight(boolean n) { fill.setColor(n ? 0xFF9A9AA8 : 0xFFFFFFFF); invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float h = getHeight(), w = getWidth(), cy = h / 2f, t = Ui.dp(getContext(), 4), k = Ui.dp(getContext(), 7);
            c.drawRoundRect(0, cy - t / 2, w, cy + t / 2, t / 2, t / 2, track);
            float x = Math.max(k, Math.min(w - k, w * f));
            c.drawRoundRect(0, cy - t / 2, x, cy + t / 2, t / 2, t / 2, fill);
            c.drawCircle(x, cy, k, fill);
        }
    }
}
