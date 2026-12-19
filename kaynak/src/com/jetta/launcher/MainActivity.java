package com.jetta.launcher;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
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
import android.media.AudioManager;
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
import android.text.InputType;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** v2 ana ekran: cam paneller, saat + müzik/arama kartı, kayan uygulama sayfaları, dock, hızlı ayarlar. */
public class MainActivity extends Activity {
    static final String[] DOCK_KEYS = {"phone", "mirror", "camera"};
    private static boolean splashDone;
    private static final Locale TR = new Locale("tr", "TR");
    private static final int PICK_WALL = 21, LOC_REQ = 11;

    private final Handler h = new Handler();
    private SharedPreferences prefs;
    private FrameLayout root, splash, quick;
    private ImageView wallView;
    private View dim;
    private VolumeBar inlineBar;
    private Pager pager;
    private LinearLayout dots;
    private final List<Glass.Panel> panels = new ArrayList<>();
    private TextView timeTv, dateTv, tripTv, updateChip;
    private ImageView stWifi, stBt, stGps;
    private Boolean appliedNight;
    private GestureDetector downSwipe;
    private float downY;
    private List<AppPages.Item> appItems = new ArrayList<>();

    // müzik
    private FrameLayout cardHost;
    private View musicView, callView;
    private TextView songTv, artistTv, posTv, durTv, sourceTv;
    private ImageView artIv, playIv;
    private ProgressLine progress;
    private MediaSessionManager msm;
    private MediaController controller;

    // arama
    private TextView callLabel, callName, callSub, callAvatar;
    private View ring1, ring2, incomingBox, activeBox;
    private ImageView muteBtn, speakerBtn, holdBtn;
    private MediaListener.Call call;
    private ObjectAnimator ringAnim1, ringAnim2;

    private final BroadcastReceiver pkgRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { loadApps(); }
    };
    private final BroadcastReceiver timeRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { updateTime(); applyNight(false); }
    };

    // ================= yaşam döngüsü =================

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = Ui.prefs(this);
        Ui.init(this);
        setContentView(build());
        IntentFilter pf = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        registerReceiver(pkgRx, pf);
        loadApps();
        if (!splashDone || getIntent().getBooleanExtra("splash", false)) { splashDone = false; runSplash(); }
        else splash.setVisibility(View.GONE);
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (quick.getVisibility() == View.VISIBLE) showQuick(false);
        else if (pager.page() != 0) pager.goTo(0, true);
        if (i.getBooleanExtra("splash", false) && splash.getVisibility() != View.VISIBLE) {
            splashDone = false;
            splash.setAlpha(1f);
            splash.setVisibility(View.VISIBLE);
            runSplash();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        Ui.init(this);
        immersive();
        updateTime();
        applyNight(true);
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(timeRx, f);
        if (prefs.getBoolean("wallChanged", false)) { prefs.edit().remove("wallChanged").apply(); reloadWallpaper(); }
        if (splashDone) afterSplash();
        h.post(tick);
        applyBrightLock();
        MediaListener.setListener(new MediaListener.CallListener() {
            @Override public void onCall(final MediaListener.Call c) { h.post(new Runnable() { @Override public void run() { showCall(c); } }); }
        });
        showCall(MediaListener.current());
        MediaListener.setSongListener(new MediaListener.SongListener() {
            @Override public void onSong(MediaListener.Song s) { h.post(new Runnable() { @Override public void run() { renderMedia(); } }); }
        });
    }

    /** Geri görüşten dönünce: sistem parlaklığını geri yükselt; izin yoksa en azından ana ekranı parlak göster. */
    private void applyBrightLock() {
        android.view.WindowManager.LayoutParams w = getWindow().getAttributes();
        if (prefs.getBoolean("brightLock", true)) {
            OverlayService.enforceBrightnessNow();
            w.screenBrightness = Actions.canWriteSettings(this) ? -1f : prefs.getInt("brightLevel", 255) / 255f;
        } else w.screenBrightness = -1f;
        getWindow().setAttributes(w);
    }

    @Override protected void onPause() {
        try { unregisterReceiver(timeRx); } catch (Throwable ignored) {}
        h.removeCallbacks(tick);
        MediaListener.setListener(null);
        MediaListener.setSongListener(null);
        detachMedia();
        super.onPause();
    }

    @Override protected void onDestroy() {
        try { unregisterReceiver(pkgRx); } catch (Throwable ignored) {}
        super.onDestroy();
    }

    @Override public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) immersive();
    }

    @Override public void onBackPressed() {
        if (quick.getVisibility() == View.VISIBLE) showQuick(false);
        else if (pager.page() != 0) pager.goTo(0, true);
    }

    /** Ana ekran açıkken öğretilmiş direksiyon tuşları (erişilebilirlik izni olmasa da). */
    @Override public boolean onKeyUp(int code, KeyEvent e) {
        if (Actions.keyMap(this).contains(String.valueOf(code))) { Actions.handleKey(this, code); return true; }
        return super.onKeyUp(code, e);
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (Actions.keyMap(this).contains(String.valueOf(code))) return true;
        return super.onKeyDown(code, e);
    }

    /** Ekranın üst kısmından aşağı kaydırınca hızlı ayarlar açılır (ses barının üstünde başlayan hareket sayılmaz). */
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) downY = e.getY();
        boolean splashOn = splash.getVisibility() == View.VISIBLE;
        if (!splashOn && quick.getVisibility() != View.VISIBLE && downY > dp(76) && downY < dp(200)) downSwipe.onTouchEvent(e);
        return super.dispatchTouchEvent(e);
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
        updateStatus();
        askPermissionsOnce();
        Updater.check(this, false, new Updater.Result() {
            @Override public void onResult(int code, String name) { renderUpdate(); }
        });
        renderUpdate();
    }

    private void syncTopBar() {
        inlineBar.syncCollapsed();
        OverlayService.syncCollapsed();
        boolean on = prefs.getBoolean("volBar", true);
        inlineBar.setVisibility(!on ? View.GONE : OverlayService.running() ? View.INVISIBLE : View.VISIBLE);
    }

    private final Runnable tick = new Runnable() {
        int n;
        @Override public void run() {
            if (isPlaying()) renderProgress();
            if (call != null && !call.incoming) renderCallTime();
            if (n++ % 5 == 0) { updateStatus(); updateTrip(); }
            h.postDelayed(this, 1000);
        }
    };

    // ================= izinler =================

    private void askPermissionsOnce() {
        if (!Ui.overlayAllowed(this) && !prefs.getBoolean("askedOverlay", false)) {
            prefs.edit().putBoolean("askedOverlay", true).apply();
            dialog("Ses barı her ekranda görünsün mü?",
                    "CarPlay, harita ya da başka bir uygulama açıkken de ses barının üstte kalması için \"Diğer uygulamaların üzerinde göster\" iznini aç.",
                    new Runnable() { @Override public void run() { Perms.overlay(MainActivity.this); } });
            return;
        }
        if (!Ui.listenerAllowed(this) && !prefs.getBoolean("askedListener", false)) {
            prefs.edit().putBoolean("askedListener", true).apply();
            dialog("Müzik ve arama kartı",
                    "Çalan şarkıyı göstermek ve gelen aramayı ana ekranda kart olarak açmak için listede \"Jetta müzik ve arama\" iznini aç.",
                    new Runnable() { @Override public void run() { Perms.listener(MainActivity.this); } });
            return;
        }
        if (prefs.getBoolean("brightLock", true) && !Actions.canWriteSettings(this) && !prefs.getBoolean("askedWrite", false)) {
            prefs.edit().putBoolean("askedWrite", true).apply();
            dialog("Parlaklık hep yüksek kalsın mı?",
                    "Geri görüş kamerasından dönünce parlaklığın düşmemesi için \"Sistem ayarlarını değiştir\" iznini Jetta'ya ver.",
                    new Runnable() { @Override public void run() { Actions.askWriteSettings(MainActivity.this); } });
            return;
        }
        if (!Perms.location(this) && !prefs.getBoolean("askedLocation", false)) {
            prefs.edit().putBoolean("askedLocation", true).apply();
            if (Build.VERSION.SDK_INT >= 23) requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION}, LOC_REQ);
        }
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

    // ================= arayüz =================

    private int dp(float v) { return Ui.dp(this, v); }

    private Glass.Panel panel(float r, boolean light) {
        Glass.Panel p = new Glass.Panel(this, r);
        p.setLight(light);
        panels.add(p);
        return p;
    }

    private View build() {
        root = new FrameLayout(this);
        wallView = new ImageView(this);
        wallView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(wallView, new FrameLayout.LayoutParams(-1, -1));
        dim = new View(this);
        root.addView(dim, new FrameLayout.LayoutParams(-1, -1));
        reloadWallpaper();

        // kayan sayfalar
        pager = new Pager(this);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-1, -1);
        plp.topMargin = dp(80);
        plp.bottomMargin = dp(150);
        root.addView(pager, plp);
        pager.addView(homePage());
        pager.setListener(new Pager.Listener() {
            @Override public void onPage(int page, int count) { renderDots(); }
        });

        dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(-1, dp(12), Gravity.BOTTOM);
        dlp.bottomMargin = dp(134);
        root.addView(dots, dlp);

        root.addView(dock(), dockLp());
        root.addView(statusRow(), statusLp());

        // ses barı
        inlineBar = new VolumeBar(this);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(inlineBar.isCollapsed() ? VolumeBar.collapsedWidth(this) : -1, dp(56));
        blp.leftMargin = dp(18);
        blp.rightMargin = dp(18 + STATUS_W + 10);
        blp.topMargin = dp(16);
        root.addView(inlineBar, blp);
        inlineBar.setListener(new VolumeBar.Listener() {
            @Override public void onCollapsedChanged(boolean c) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) inlineBar.getLayoutParams();
                lp.width = c ? VolumeBar.collapsedWidth(MainActivity.this) : -1;
                inlineBar.setLayoutParams(lp);
                OverlayService.syncCollapsed();
            }
        });

        quick = quickPanel();
        quick.setVisibility(View.GONE);
        root.addView(quick, new FrameLayout.LayoutParams(-1, -1));

        downSwipe = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (a == null || b == null) return false;
                float dy = b.getY() - a.getY(), dx = b.getX() - a.getX();
                if (dy > dp(90) && dy > Math.abs(dx) * 1.5f && vy > 500) { showQuick(true); return true; }
                return false;
            }
        });

        quick.setElevation(dp(40));
        splash = splashLayer();
        splash.setElevation(dp(60));
        root.addView(splash, new FrameLayout.LayoutParams(-1, -1));
        return root;
    }

    private void reloadWallpaper() {
        Bitmap w = Ui.wallpaper(this);
        wallView.setImageBitmap(w);
        Glass.prepare(w);
        for (Glass.Panel p : panels) p.invalidate();
    }

    // ---------- ana sayfa ----------

    private View homePage() {
        FrameLayout page = new FrameLayout(this);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(dp(460), -2);
        llp.leftMargin = dp(44);
        llp.topMargin = dp(22);
        page.addView(left, llp);

        TextView brand = Ui.text(this, "JETTA", 13, 0xEBFFFFFF, Ui.brand(this));
        brand.setLetterSpacing(0.46f);
        left.addView(brand);
        timeTv = Ui.text(this, "--:--", 112, 0xFFFFFFFF, Ui.thin());
        timeTv.setLetterSpacing(-0.04f);
        timeTv.setShadowLayer(dp(14), 0, dp(3), 0x40000000);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = dp(4);
        left.addView(timeTv, tl);
        timeTv.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, ClockActivity.class)); } });
        dateTv = Ui.text(this, "", 20, 0xFFFFFFFF, Ui.medium());
        dateTv.setShadowLayer(dp(6), 0, dp(1), 0x8C000000);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
        dl.topMargin = dp(6);
        left.addView(dateTv, dl);

        // bugünkü yolculuk
        Glass.Panel tp = panel(16, false);
        tripTv = Ui.text(this, "", 14, 0xFFFFFFFF, Ui.regular());
        Ui.setIconLeft(this, tripTv, R.drawable.ic_gauge, 0xFF7FF5DE, 16);
        tp.addView(tripTv, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_VERTICAL));
        tp.setPadding(dp(18), 0, dp(18), 0);
        tp.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, StatsActivity.class)); } });
        LinearLayout.LayoutParams tpl = new LinearLayout.LayoutParams(-2, dp(44));
        tpl.topMargin = dp(18);
        left.addView(tp, tpl);

        updateTrip();

        // sağ kart: müzik ya da arama
        Glass.Panel card = panel(30, false);
        cardHost = card;
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(dp(432), dp(300), Gravity.END | Gravity.TOP);
        clp.rightMargin = dp(36);
        clp.topMargin = dp(22);
        page.addView(card, clp);
        musicView = musicView();
        callView = callView();
        callView.setVisibility(View.GONE);
        card.addView(musicView, new FrameLayout.LayoutParams(-1, -1));
        card.addView(callView, new FrameLayout.LayoutParams(-1, -1));
        return page;
    }

    private void updateTime() {
        if (timeTv == null) return;
        Date n = new Date();
        timeTv.setText(new SimpleDateFormat("HH:mm", TR).format(n));
        String d = new SimpleDateFormat("d MMMM EEEE", TR).format(n);
        dateTv.setText(d);
    }

    private void updateTrip() {
        if (tripTv == null) return;
        TripStore t = TripStore.get(this);
        tripTv.setText(String.format(TR, "Bugün %.1f km   ·   En yüksek %d km/s", t.todayKm(), Math.round(t.todayMaxKmh())));
    }

    // ---------- müzik kartı ----------

    private View musicView() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(24), dp(22), dp(24), dp(18));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        artIv = new ImageView(this);
        Ui.roundClip(artIv, dp(20));
        artIv.setElevation(dp(6));
        setDefaultArt();
        top.addView(artIv, new LinearLayout.LayoutParams(dp(104), dp(104)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout labRow = new LinearLayout(this);
        labRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView lab = Ui.text(this, "ŞİMDİ ÇALIYOR", 11, 0xBFFFFFFF, Ui.medium());
        lab.setLetterSpacing(0.22f);
        labRow.addView(lab, new LinearLayout.LayoutParams(0, -2, 1));
        sourceTv = Ui.text(this, "Kaynak", 12, 0xFFFFFFFF, Ui.medium());
        sourceTv.setBackground(Ui.solid(this, 0x26FFFFFF, 12));
        sourceTv.setPadding(dp(10), dp(5), dp(8), dp(5));
        android.graphics.drawable.Drawable chev = Ui.icon(this, R.drawable.ic_chev_down, 0xFFFFFFFF);
        chev.setBounds(0, 0, dp(13), dp(13));
        sourceTv.setCompoundDrawables(null, null, chev, null);
        sourceTv.setCompoundDrawablePadding(dp(4));
        sourceTv.setContentDescription("Müzik kaynağını seç");
        sourceTv.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { pickSource(); } });
        labRow.addView(sourceTv);
        texts.addView(labRow);
        songTv = Ui.text(this, "Müzik çalmıyor", 23, 0xFFFFFFFF, Ui.medium());
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = dp(8);
        texts.addView(songTv, slp);
        artistTv = Ui.text(this, "", 16, 0xCCFFFFFF, Ui.regular());
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
        alp.topMargin = dp(3);
        texts.addView(artistTv, alp);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1);
        tlp.leftMargin = dp(18);
        top.addView(texts, tlp);
        c.addView(top);
        top.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!Ui.listenerAllowed(MainActivity.this)) Perms.listener(MainActivity.this);
                else if (controller != null && controller.getSessionActivity() != null) { try { controller.getSessionActivity().send(); } catch (Throwable e) { AppResolver.launch(MainActivity.this, "music"); } }
                else if (MediaListener.song() != null && MediaListener.send(MediaListener.song().open)) { }
                else AppResolver.launch(MainActivity.this, "music");
            }
        });

        c.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
        progress = new ProgressLine(this);
        c.addView(progress, new LinearLayout.LayoutParams(-1, dp(12)));
        LinearLayout times = new LinearLayout(this);
        posTv = Ui.text(this, "0:00", 12, 0xBFFFFFFF, Ui.regular());
        durTv = Ui.text(this, "", 12, 0xBFFFFFFF, Ui.regular());
        times.addView(posTv, new LinearLayout.LayoutParams(0, -2, 1));
        times.addView(durTv);
        LinearLayout.LayoutParams tm = new LinearLayout.LayoutParams(-1, -2);
        tm.topMargin = dp(4);
        c.addView(times, tm);
        c.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));

        FrameLayout ctr = new FrameLayout(this);
        LinearLayout mid = new LinearLayout(this);
        mid.setGravity(Gravity.CENTER);
        ImageView prev = plainBtn(R.drawable.ic_prev, "Önceki");
        prev.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (controller != null) controller.getTransportControls().skipToPrevious(); else if (MediaListener.song() == null || !MediaListener.send(MediaListener.song().prev)) Actions.mediaKey(MainActivity.this, KeyEvent.KEYCODE_MEDIA_PREVIOUS); } });
        playIv = new ImageView(this);
        playIv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        playIv.setPadding(dp(21), dp(21), dp(21), dp(21));
        playIv.setElevation(dp(8));
        playIv.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { playPause(); } });
        ImageView next = plainBtn(R.drawable.ic_next, "Sonraki");
        next.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (controller != null) controller.getTransportControls().skipToNext(); else if (MediaListener.song() == null || !MediaListener.send(MediaListener.song().next)) Actions.mediaKey(MainActivity.this, KeyEvent.KEYCODE_MEDIA_NEXT); } });
        mid.addView(prev, new LinearLayout.LayoutParams(dp(56), dp(56)));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(dp(72), dp(72));
        pl.leftMargin = pl.rightMargin = dp(34);
        mid.addView(playIv, pl);
        mid.addView(next, new LinearLayout.LayoutParams(dp(56), dp(56)));
        ctr.addView(mid, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        ImageView eq = plainBtn(R.drawable.ic_sliders, "Ekolayzer");
        eq.setPadding(dp(13), dp(13), dp(13), dp(13));
        eq.setAlpha(0.8f);
        eq.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { Actions.equalizer(MainActivity.this); } });
        ctr.addView(eq, new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.END | Gravity.CENTER_VERTICAL));
        c.addView(ctr, new LinearLayout.LayoutParams(-1, dp(72)));
        return c;
    }

    private ImageView plainBtn(int icon, String desc) {
        ImageView v = new ImageView(this);
        v.setImageDrawable(Ui.icon(this, icon, 0xFFFFFFFF));
        v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        v.setPadding(dp(14), dp(14), dp(14), dp(14));
        v.setContentDescription(desc);
        v.setClickable(true);
        return v;
    }

    private void setDefaultArt() {
        artIv.setImageDrawable(Ui.icon(this, R.drawable.ic_music, 0xFFFFFFFF));
        artIv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        artIv.setPadding(dp(30), dp(30), dp(30), dp(30));
        artIv.setBackground(Ui.tile(this, 0xFF3FB7AE, 0xFF0E5E63, 20));
    }

    /** Spotify, YouTube Music, Bluetooth müzik, USB, Radyo... tek dokunuşla geçiş. */
    private void pickSource() {
        final android.content.pm.PackageManager pm = getPackageManager();
        final List<android.content.pm.ResolveInfo> all = AppResolver.launchables(this);
        final List<android.content.pm.ResolveInfo> list = new ArrayList<>();
        String[] words = {"spotify", "music", "müzik", "muzik", "youtube", "deezer", "fizy", "tidal", "soundcloud", "bluetooth", "btmusic", "bt.music",
                "a2dp", "usb", "media", "player", "radio", "radyo", "audio", "podcast", "vlc", "poweramp"};
        for (android.content.pm.ResolveInfo r : all) {
            String s = (r.activityInfo.packageName + " " + r.loadLabel(pm)).toLowerCase(TR);
            for (String w : words) if (s.contains(w)) { list.add(r); break; }
        }
        if (list.isEmpty()) list.addAll(all);
        String[] names = new String[list.size()];
        for (int i = 0; i < list.size(); i++) names[i] = String.valueOf(list.get(i).loadLabel(pm));
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Müzik kaynağı")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        android.content.pm.ResolveInfo r = list.get(w);
                        ComponentName cn = new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
                        AppResolver.save(MainActivity.this, "music", cn);
                        Actions.start(MainActivity.this, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn));
                    }
                }).show();
    }

    // ---------- arama kartı ----------

    private View callView() {
        FrameLayout f = new FrameLayout(this);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(24), dp(22), dp(24), dp(20));
        f.addView(c, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout av = new FrameLayout(this);
        av.setClipChildren(false);
        ring1 = ringView(); ring2 = ringView();
        av.addView(ring1, new FrameLayout.LayoutParams(-1, -1));
        av.addView(ring2, new FrameLayout.LayoutParams(-1, -1));
        callAvatar = Ui.text(this, "?", 36, 0xFFFFFFFF, Ui.light());
        callAvatar.setGravity(Gravity.CENTER);
        GradientDrawable ag = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF5EEAD4, 0xFF0F766E});
        ag.setShape(GradientDrawable.OVAL);
        ag.setStroke(Math.max(1, dp(1)), 0x59FFFFFF);
        callAvatar.setBackground(ag);
        callAvatar.setElevation(dp(8));
        av.addView(callAvatar, new FrameLayout.LayoutParams(-1, -1));
        top.addView(av, new LinearLayout.LayoutParams(dp(88), dp(88)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        callLabel = Ui.text(this, "GELEN ARAMA", 11, 0xFFA7F3E6, Ui.medium());
        callLabel.setLetterSpacing(0.22f);
        texts.addView(callLabel);
        callName = Ui.text(this, "", 28, 0xFFFFFFFF, Ui.regular());
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
        nl.topMargin = dp(5);
        texts.addView(callName, nl);
        callSub = Ui.text(this, "", 15, 0xC7FFFFFF, Ui.regular());
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.topMargin = dp(3);
        texts.addView(callSub, sl);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1);
        tl.leftMargin = dp(18);
        top.addView(texts, tl);
        c.addView(top);
        c.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));

        // gelen arama
        LinearLayout in = new LinearLayout(this);
        in.setOrientation(LinearLayout.VERTICAL);
        LinearLayout pills = new LinearLayout(this);
        pills.addView(pill("Zili sustur", R.drawable.ic_bell_off, new Runnable() { public void run() { silenceRinger(); } }), new LinearLayout.LayoutParams(0, dp(40), 1));
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, dp(40), 1);
        p2.leftMargin = dp(8);
        pills.addView(pill("Telefonda aç", R.drawable.ic_open, new Runnable() { public void run() { openPhone(); } }), p2);
        in.addView(pills);
        LinearLayout big = new LinearLayout(this);
        big.addView(bigBtn("Reddet", R.drawable.ic_hangup, 0xFFFF6B6B, 0xFFE11D48, new Runnable() { public void run() { decline(); } }), new LinearLayout.LayoutParams(0, dp(58), 1));
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, dp(58), 1);
        b2.leftMargin = dp(12);
        big.addView(bigBtn("Cevapla", R.drawable.ic_phone, 0xFF5BE38A, 0xFF16A34A, new Runnable() { public void run() { answer(); } }), b2);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
        bl.topMargin = dp(12);
        in.addView(big, bl);
        incomingBox = in;
        c.addView(in);

        // görüşme
        LinearLayout act = new LinearLayout(this);
        act.setOrientation(LinearLayout.VERTICAL);
        LinearLayout ctr = new LinearLayout(this);
        muteBtn = ctrl(ctr, "Sessiz", R.drawable.ic_mic_off, new Runnable() { public void run() { toggleMute(); } });
        speakerBtn = ctrl(ctr, "Hoparlör", R.drawable.ic_speaker, new Runnable() { public void run() { toggleSpeaker(); } });
        holdBtn = ctrl(ctr, "Beklet", R.drawable.ic_hold, new Runnable() { public void run() { hold(); } });
        ctrl(ctr, "Tuşlar", R.drawable.ic_keypad, new Runnable() { public void run() { openPhone(); } });
        act.addView(ctr);
        LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-1, dp(54));
        kl.topMargin = dp(12);
        act.addView(bigBtn("Kapat", R.drawable.ic_hangup, 0xFFFF6B6B, 0xFFE11D48, new Runnable() { public void run() { hangup(); } }), kl);
        activeBox = act;
        c.addView(act);
        return f;
    }

    private View ringView() {
        View v = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setStroke(dp(2), 0xBF7FF5DE);
        v.setBackground(g);
        v.setAlpha(0f);
        return v;
    }

    private ObjectAnimator ring(View v, long delay) {
        ObjectAnimator a = ObjectAnimator.ofPropertyValuesHolder(v,
                PropertyValuesHolder.ofFloat("scaleX", 1f, 1.6f),
                PropertyValuesHolder.ofFloat("scaleY", 1f, 1.6f),
                PropertyValuesHolder.ofFloat("alpha", 0.7f, 0f));
        a.setDuration(2400);
        a.setStartDelay(delay);
        a.setRepeatCount(ValueAnimator.INFINITE);
        a.start();
        return a;
    }

    private View pill(String label, int icon, final Runnable r) {
        LinearLayout t = Ui.iconLabel(this, label, 13, 0xFFFFFFFF, Ui.medium(), icon, 16);
        GradientDrawable g = Ui.solid(this, 0x1FFFFFFF, 14);
        g.setStroke(Math.max(1, dp(1)), 0x33FFFFFF);
        t.setBackground(g);
        t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { r.run(); } });
        return t;
    }

    private View bigBtn(String label, int icon, int c1, int c2, final Runnable r) {
        LinearLayout t = Ui.iconLabel(this, label, 16, 0xFFFFFFFF, Ui.medium(), icon, 22);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{c1, c2});
        g.setCornerRadius(dp(20));
        t.setBackground(g);
        t.setElevation(dp(6));
        t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { r.run(); } });
        return t;
    }

    private ImageView ctrl(LinearLayout row, String label, int icon, final Runnable r) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView b = new ImageView(this);
        b.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        b.setPadding(dp(15), dp(15), dp(15), dp(15));
        b.setTag(icon);
        setCtrl(b, false);
        col.addView(b, new LinearLayout.LayoutParams(dp(54), dp(54)));
        TextView l = Ui.text(this, label, 12, 0xD9FFFFFF, Ui.regular());
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
        ll.topMargin = dp(5);
        col.addView(l, ll);
        col.setContentDescription(label);
        col.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { r.run(); } });
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        return b;
    }

    private void setCtrl(ImageView b, boolean on) {
        b.setImageDrawable(Ui.icon(this, (Integer) b.getTag(), on ? 0xFF111114 : 0xFFFFFFFF));
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(on ? 0xFFFFFFFF : 0x1FFFFFFF);
        g.setStroke(Math.max(1, dp(1)), on ? 0xFFFFFFFF : 0x38FFFFFF);
        b.setBackground(g);
    }

    private void showCall(MediaListener.Call c) {
        if (musicView == null) return;
        boolean was = call != null;
        call = prefs.getBoolean("callCard", true) ? c : null;
        if (call == null) {
            stopRings();
            if (was) crossfade(callView, musicView);
            return;
        }
        if (!was) crossfade(musicView, callView);
        if (pager.page() != 0) pager.goTo(0, true);
        String name = call.name == null || call.name.trim().isEmpty() ? "Bilinmeyen numara" : call.name.trim();
        callName.setText(name);
        callAvatar.setText(initial(name));
        incomingBox.setVisibility(call.incoming ? View.VISIBLE : View.GONE);
        activeBox.setVisibility(call.incoming ? View.GONE : View.VISIBLE);
        callLabel.setText(call.incoming ? "GELEN ARAMA" : "GÖRÜŞME");
        callLabel.setTextColor(call.incoming ? 0xFFA7F3E6 : 0xFF7FF5DE);
        if (call.incoming) {
            callSub.setText(call.number == null || call.number.isEmpty() || call.number.equals(name) ? "Telefon" : call.number);
            if (ringAnim1 == null) { ringAnim1 = ring(ring1, 0); ringAnim2 = ring(ring2, 1200); }
        } else {
            stopRings();
            renderCallTime();
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            setCtrl(muteBtn, am.isMicrophoneMute());
            setCtrl(speakerBtn, am.isSpeakerphoneOn());
            setCtrl(holdBtn, false);
        }
    }

    private static String initial(String n) {
        for (int i = 0; i < n.length(); i++) {
            char ch = n.charAt(i);
            if (Character.isLetter(ch)) return String.valueOf(ch).toUpperCase(TR);
        }
        return "#";
    }

    private void stopRings() {
        if (ringAnim1 != null) { ringAnim1.cancel(); ringAnim2.cancel(); ringAnim1 = ringAnim2 = null; }
        ring1.setAlpha(0f); ring2.setAlpha(0f);
    }

    private void renderCallTime() {
        if (call == null || call.incoming) return;
        long s = Math.max(0, (System.currentTimeMillis() - call.since) / 1000);
        callSub.setText(String.format(Locale.ROOT, "%02d:%02d", s / 60, s % 60));
    }

    private void crossfade(final View out, View in) {
        in.setAlpha(0f);
        in.setVisibility(View.VISIBLE);
        in.animate().alpha(1f).setDuration(260).start();
        out.animate().alpha(0f).setDuration(200).withEndAction(new Runnable() {
            @Override public void run() { out.setVisibility(View.GONE); out.setAlpha(1f); }
        }).start();
    }

    private void answer() {
        if (call != null && MediaListener.send(call.answer)) return;
        openPhone();
    }

    private void decline() {
        if (call != null && (MediaListener.send(call.decline) || MediaListener.send(call.hangup))) return;
        openPhone();
    }

    private void hangup() {
        if (call != null && (MediaListener.send(call.hangup) || MediaListener.send(call.decline))) return;
        openPhone();
    }

    private void hold() {
        if (call != null && MediaListener.send(call.hold)) { setCtrl(holdBtn, true); return; }
        Ui.toast(this, "Telefon uygulaması bekletme düğmesi vermiyor");
    }

    private void openPhone() {
        if (call != null && MediaListener.send(call.open)) return;
        AppResolver.launch(this, "phone");
    }

    private void silenceRinger() {
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            am.adjustStreamVolume(AudioManager.STREAM_RING, AudioManager.ADJUST_MUTE, 0);
        } catch (Throwable e) {
            Ui.toast(this, "Zil bu ekranda susturulamadı");
        }
    }

    private void toggleMute() {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        am.setMicrophoneMute(!am.isMicrophoneMute());
        setCtrl(muteBtn, am.isMicrophoneMute());
    }

    private void toggleSpeaker() {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        am.setSpeakerphoneOn(!am.isSpeakerphoneOn());
        setCtrl(speakerBtn, am.isSpeakerphoneOn());
    }

    // ---------- uygulama sayfaları ----------

    private void loadApps() {
        new Thread(new Runnable() {
            @Override public void run() {
                final List<AppPages.Item> l = AppPages.installed(MainActivity.this);
                h.post(new Runnable() { @Override public void run() { appItems = l; buildAppPages(); } });
            }
        }).start();
    }

    private void buildAppPages() {
        int keep = pager.page();
        while (pager.getChildCount() > 1) pager.removeViewAt(1);
        List<AppPages.Item> all = AppPages.builtIns(this);
        all.addAll(appItems);
        for (int i = 0; i < all.size(); i += AppPages.PER) pager.addView(AppPages.page(this, all, i));
        pager.goTo(Math.min(keep, pager.getChildCount() - 1), false);
        renderDots();
    }

    private void renderDots() {
        dots.removeAllViews();
        int n = pager.getChildCount();
        for (int i = 0; i < n; i++) {
            View v = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(i == pager.page() ? 0xFFFFFFFF : 0x66FFFFFF);
            v.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(8), dp(8));
            if (i > 0) lp.leftMargin = dp(8);
            dots.addView(v, lp);
        }
    }

    // ---------- dock ----------

    private FrameLayout.LayoutParams dockLp() {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, dp(104), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = dp(20);
        return lp;
    }

    private View dock() {
        Glass.Panel p = panel(32, true);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), 0, dp(16), 0);
        p.addView(row, new FrameLayout.LayoutParams(-2, -1));
        ImageView trip = dockBtn(R.drawable.ic_gauge, 0xFF5EEAD4, 0xFF0F766E);
        trip.setContentDescription("Yolculuk");
        trip.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { bounce(v); startActivity(new Intent(MainActivity.this, StatsActivity.class)); } });
        row.addView(trip, dockItemLp(false));
        int[] icons = {R.drawable.ic_phone, R.drawable.ic_mirror, R.drawable.ic_camera};
        int[][] cols = {{0xFF5BE38A, 0xFF16A34A}, {0xFF8B8AFF, 0xFF4338CA}, {0xFF6EE0FF, 0xFF0891B2}};
        for (int i = 0; i < DOCK_KEYS.length; i++) {
            final String key = DOCK_KEYS[i];
            ImageView b = dockBtn(icons[i], cols[i][0], cols[i][1]);
            b.setContentDescription(AppResolver.title(key));
            b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { bounce(v); AppResolver.launch(MainActivity.this, key); } });
            b.setOnLongClickListener(new View.OnLongClickListener() { @Override public boolean onLongClick(View v) { AppResolver.pick(MainActivity.this, key); return true; } });
            row.addView(b, dockItemLp(true));
        }
        View sep = new View(this);
        sep.setBackgroundColor(0x59FFFFFF);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(Math.max(1, dp(1)), dp(58));
        sl.leftMargin = sl.rightMargin = dp(16);
        row.addView(sep, sl);
        ImageView mic = dockBtn(R.drawable.ic_mic, 0x33FFFFFF, 0x1FFFFFFF);
        mic.setContentDescription("Sesli asistan");
        mic.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { bounce(v); Actions.assistant(MainActivity.this); } });
        row.addView(mic, dockItemLp(false));
        ImageView grid = dockBtn(R.drawable.ic_grid, 0x33FFFFFF, 0x1FFFFFFF);
        grid.setContentDescription("Tüm uygulamalar");
        grid.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { bounce(v); pager.goTo(pager.page() == 0 ? 1 : 0, true); }
        });
        row.addView(grid, dockItemLp(true));
        return p;
    }

    private LinearLayout.LayoutParams dockItemLp(boolean gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(70), dp(70));
        if (gap) lp.leftMargin = dp(14);
        return lp;
    }

    private ImageView dockBtn(int icon, int c1, int c2) {
        ImageView v = new ImageView(this);
        v.setImageDrawable(Ui.icon(this, icon, 0xFFFFFFFF));
        v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        v.setPadding(dp(19), dp(19), dp(19), dp(19));
        v.setBackground(Ui.tile(this, c1, c2, 18));
        v.setElevation(dp(5));
        v.setClickable(true);
        return v;
    }

    private static void bounce(View v) {
        v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(80).withEndAction(new Runnable() {
            @Override public void run() { }
        }).start();
        final View t = v;
        v.postDelayed(new Runnable() { @Override public void run() { t.animate().scaleX(1f).scaleY(1f).setDuration(140).start(); } }, 90);
    }

    // ---------- durum simgeleri + güncelleme ----------

    private FrameLayout.LayoutParams statusLp() {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(STATUS_W), dp(56), Gravity.END | Gravity.TOP);
        lp.topMargin = dp(16);
        lp.rightMargin = dp(18);
        return lp;
    }

    /** Ses barının sağında ayrılan yer (dp). OverlayService de aynı değeri kullanır. */
    static final int STATUS_W = 128;

    private View statusRow() {
        Glass.Panel box = panel(18, false);
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER);
        box.addView(r, new FrameLayout.LayoutParams(-1, -1));
        box.setContentDescription("Hızlı ayarlar");
        box.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { showQuick(true); } });
        updateChip = Ui.text(this, "", 12, 0xFF0B0B0F, Ui.medium());
        updateChip.setBackground(Ui.solid(this, 0xFF7FF5DE, 12));
        updateChip.setPadding(dp(10), dp(4), dp(10), dp(4));
        Ui.setIconLeft(this, updateChip, R.drawable.ic_download, 0xFF0B0B0F, 13);
        updateChip.setVisibility(View.GONE);
        updateChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { Actions.start(MainActivity.this, new Intent(Intent.ACTION_VIEW, Uri.parse(Updater.PAGE))); }
        });
        FrameLayout.LayoutParams ul = new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.TOP);
        ul.topMargin = dp(80);
        ul.rightMargin = dp(18);
        root.addView(updateChip, ul);
        stWifi = stIcon(R.drawable.ic_wifi, "Wi-Fi");
        stBt = stIcon(R.drawable.ic_bt, "Bluetooth");
        stGps = stIcon(R.drawable.ic_gps, "GPS");
        r.addView(stWifi, stLp());
        r.addView(stBt, stLp());
        r.addView(stGps, stLp());
        return box;
    }

    private ImageView stIcon(int res, String desc) {
        ImageView v = new ImageView(this);
        v.setImageDrawable(Ui.icon(this, res, 0xFFFFFFFF));
        v.setContentDescription(desc);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { showQuick(true); } });
        return v;
    }

    private LinearLayout.LayoutParams stLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(21), dp(21));
        lp.leftMargin = lp.rightMargin = dp(8);
        return lp;
    }

    private void updateStatus() {
        if (stWifi == null) return;
        stWifi.setAlpha(Actions.wifiConnected(this) ? 1f : Actions.wifiOn(this) ? 0.55f : 0.22f);
        stBt.setAlpha(Actions.btConnected() ? 1f : Actions.btOn() ? 0.55f : 0.22f);
        TripStore t = TripStore.get(this);
        boolean fix = System.currentTimeMillis() - t.lastFixAt < 5000;
        stGps.setAlpha(fix ? 1f : Perms.location(this) ? 0.55f : 0.22f);
        if (quick != null && quick.getVisibility() == View.VISIBLE) renderQuick();
    }

    private void renderUpdate() {
        String n = Updater.pendingName(this);
        if (n == null) { updateChip.setVisibility(View.GONE); return; }
        updateChip.setText("Yeni sürüm " + n);
        updateChip.setVisibility(View.VISIBLE);
    }

    // ---------- hızlı ayarlar ----------

    private TextView qWifi, qBt;
    private SeekBar qBright;

    private FrameLayout quickPanel() {
        FrameLayout layer = new FrameLayout(this);
        layer.setBackgroundColor(0x66000000);
        layer.setClickable(true);
        layer.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showQuick(false); } });

        Glass.Panel p = panel(30, false);
        p.setClickable(true);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(640), -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = dp(84);
        layer.addView(p, lp);
        p.setTag("qpanel");
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(24), dp(20), dp(24), dp(22));
        p.addView(c);

        TextView t = Ui.text(this, "HIZLI AYARLAR", 12, 0xD9FFFFFF, Ui.brand(this));
        t.setLetterSpacing(0.3f);
        c.addView(t);

        // parlaklık
        LinearLayout br = new LinearLayout(this);
        br.setGravity(Gravity.CENTER_VERTICAL);
        br.setBackground(Ui.solid(this, 0x1FFFFFFF, 18));
        br.setPadding(dp(16), 0, dp(10), 0);
        ImageView sun = new ImageView(this);
        sun.setImageDrawable(Ui.icon(this, R.drawable.ic_sun, 0xFFFFFFFF));
        br.addView(sun, new LinearLayout.LayoutParams(dp(24), dp(24)));
        qBright = new SeekBar(this);
        qBright.setMax(100);
        qBright.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                if (!user) return;
                if (!Actions.setBrightness(MainActivity.this, v / 100f)) { askBrightnessPerm(); return; }
                prefs.edit().putInt("brightLevel", Math.max(5, Math.round(v * 2.55f))).apply();
                android.view.WindowManager.LayoutParams w = getWindow().getAttributes();
                w.screenBrightness = -1f;
                getWindow().setAttributes(w);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { if (!Actions.canWriteSettings(MainActivity.this)) askBrightnessPerm(); }
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, dp(56), 1);
        sl.leftMargin = dp(6);
        br.addView(qBright, sl);
        LinearLayout.LayoutParams brl = new LinearLayout.LayoutParams(-1, dp(56));
        brl.topMargin = dp(16);
        c.addView(br, brl);

        // düğmeler
        LinearLayout row = new LinearLayout(this);
        qWifi = qBtn(row, "Wi-Fi", R.drawable.ic_wifi, new Runnable() { public void run() { Actions.toggleWifi(MainActivity.this); h.postDelayed(new Runnable() { public void run() { renderQuick(); updateStatus(); } }, 900); } });
        qBt = qBtn(row, "Bluetooth", R.drawable.ic_bt, new Runnable() { public void run() { Actions.toggleBt(MainActivity.this); h.postDelayed(new Runnable() { public void run() { renderQuick(); updateStatus(); } }, 1200); } });
        qBtn(row, "Hotspot", R.drawable.ic_hotspot, new Runnable() { public void run() { showQuick(false); Actions.hotspot(MainActivity.this); } });
        qBtn(row, "Ekolayzer", R.drawable.ic_sliders, new Runnable() { public void run() { showQuick(false); Actions.equalizer(MainActivity.this); } });
        qBtn(row, "Ekranı kapat", R.drawable.ic_power, new Runnable() { public void run() { showQuick(false); Actions.screenOff(MainActivity.this); } });
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, dp(92));
        rl.topMargin = dp(14);
        c.addView(row, rl);

        LinearLayout row2 = new LinearLayout(this);
        qBtn(row2, "CarPlay", R.drawable.ic_mirror, new Runnable() { public void run() { showQuick(false); Actions.openCarPlay(MainActivity.this); } });
        qBtn(row2, "Saat", R.drawable.ic_clock, new Runnable() { public void run() { showQuick(false); startActivity(new Intent(MainActivity.this, ClockActivity.class)); } });
        qBtn(row2, "Gece modu", R.drawable.ic_moon, new Runnable() { public void run() { cycleNight(); } });
        qBtn(row2, "Asistan", R.drawable.ic_mic, new Runnable() { public void run() { showQuick(false); Actions.assistant(MainActivity.this); } });
        qBtn(row2, "Ayarlar", R.drawable.ic_gear, new Runnable() { public void run() { showQuick(false); startActivity(new Intent(MainActivity.this, SettingsActivity.class)); } });
        LinearLayout.LayoutParams r2 = new LinearLayout.LayoutParams(-1, dp(92));
        r2.topMargin = dp(10);
        c.addView(row2, r2);
        return layer;
    }

    private TextView qBtn(LinearLayout row, String label, int icon, final Runnable r) {
        TextView t = Ui.text(this, label, 12, 0xFFFFFFFF, Ui.medium());
        t.setGravity(Gravity.CENTER);
        t.setTag(icon);
        android.graphics.drawable.Drawable d = Ui.icon(this, icon, 0xFFFFFFFF);
        d.setBounds(0, 0, dp(26), dp(26));
        t.setCompoundDrawables(null, d, null, null);
        t.setCompoundDrawablePadding(dp(8));
        t.setPadding(dp(4), dp(16), dp(4), dp(10));
        t.setBackground(Ui.solid(this, 0x1FFFFFFF, 18));
        t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { r.run(); } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
        if (row.getChildCount() > 0) lp.leftMargin = dp(10);
        row.addView(t, lp);
        return t;
    }

    private void setQOn(TextView t, boolean on) {
        t.setBackground(Ui.solid(this, on ? 0xFFFFFFFF : 0x1FFFFFFF, 18));
        t.setTextColor(on ? 0xFF111114 : 0xFFFFFFFF);
        android.graphics.drawable.Drawable d = Ui.icon(this, (Integer) t.getTag(), on ? 0xFF111114 : 0xFFFFFFFF);
        d.setBounds(0, 0, dp(26), dp(26));
        t.setCompoundDrawables(null, d, null, null);
    }

    private void renderQuick() {
        setQOn(qWifi, Actions.wifiOn(this));
        setQOn(qBt, Actions.btOn());
        qBright.setProgress(Math.round(Actions.brightness(this) * 100));
    }

    private void askBrightnessPerm() {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Parlaklık izni")
                .setMessage("Parlaklığı buradan ayarlamak için \"Sistem ayarlarını değiştir\" iznini Jetta'ya ver.")
                .setPositiveButton("İzin ver", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { Actions.askWriteSettings(MainActivity.this); }
                })
                .setNegativeButton("Vazgeç", null).show();
    }

    private void cycleNight() {
        int m = (prefs.getInt("nightMode", 0) + 1) % 3;
        prefs.edit().putInt("nightMode", m).apply();
        Ui.init(this);
        applyNight(true);
        Ui.toast(this, m == 0 ? "Gece modu: otomatik (20:00 - 07:00)" : m == 1 ? "Gece modu: hep açık" : "Gece modu: kapalı");
    }

    private void showQuick(boolean open) {
        final View p = quick.findViewWithTag("qpanel");
        if (open) {
            renderQuick();
            quick.setVisibility(View.VISIBLE);
            quick.setAlpha(0f);
            quick.animate().alpha(1f).setDuration(200).start();
            p.setTranslationY(-dp(40));
            p.animate().translationY(0).setDuration(260).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        } else {
            quick.animate().alpha(0f).setDuration(180).withEndAction(new Runnable() {
                @Override public void run() { quick.setVisibility(View.GONE); }
            }).start();
        }
    }

    // ---------- gece modu ----------

    private void applyNight(boolean force) {
        boolean n = Ui.isNight();
        if (!force && appliedNight != null && appliedNight == n) return;
        appliedNight = n;
        if (dim == null) return;
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, n
                ? new int[]{0xA8000000, 0x85000000, 0xB3000000}
                : new int[]{0x61000000, 0x1F000000, 0x6B000000});
        dim.setBackground(g);
        for (Glass.Panel p : panels) p.refreshNight();
        if (playIv != null) renderMedia();
        progress.setNight(n);
        inlineBar.invalidate();
    }

    // ---------- karşılama ----------

    private Bitmap asset(String name) {
        try (InputStream in = getAssets().open(name)) { return BitmapFactory.decodeStream(in); }
        catch (Throwable e) { return null; }
    }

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

    // ---------- müzik oturumu ----------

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
        if (controller == null) { MediaListener.Song g = MediaListener.song(); return g != null && g.playing; }
        PlaybackState s = controller.getPlaybackState();
        return s != null && s.getState() == PlaybackState.STATE_PLAYING;
    }

    private void playPause() {
        if (controller == null) {
            MediaListener.Song g = MediaListener.song();
            if (g != null && MediaListener.send(g.play)) return;
            // çalışan bir şey yoksa: önce medya tuşu (BT müzik dahil son çalan uygulamaya gider)
            Actions.mediaKey(this, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
            return;
        }
        if (isPlaying()) controller.getTransportControls().pause();
        else controller.getTransportControls().play();
    }

    private void renderMedia() {
        if (songTv == null) return;
        String src = null;
        if (!Ui.listenerAllowed(this)) {
            songTv.setText("Müzik izni gerekli");
            artistTv.setText("Dokun ve \"Jetta müzik ve arama\" iznini aç");
            setDefaultArt();
        } else if ((controller == null || controller.getMetadata() == null) && MediaListener.song() != null) {
            MediaListener.Song g = MediaListener.song();
            songTv.setText(g.title);
            artistTv.setText(g.artist);
            if (g.art != null) {
                artIv.setPadding(0, 0, 0, 0);
                artIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                artIv.setBackground(null);
                artIv.setImageBitmap(g.art);
            } else setDefaultArt();
            src = appLabel(g.pkg);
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
            src = appLabel(controller.getPackageName());
        }
        if (src == null) src = appLabel(AppResolver.savedPackage(this, "music"));
        sourceTv.setText(src == null ? "Kaynak" : src);
        boolean n = Ui.isNight(), playing = isPlaying();
        playIv.setImageDrawable(Ui.icon(this, playing ? R.drawable.ic_pause : R.drawable.ic_play, n ? 0xFFFFFFFF : 0xFF111114));
        GradientDrawable pb = new GradientDrawable();
        pb.setShape(GradientDrawable.OVAL);
        pb.setColor(n ? 0xFF0B0B0F : 0xFFFFFFFF);
        if (n) pb.setStroke(Math.max(1, dp(1)), 0x4DFFFFFF);
        playIv.setBackground(pb);
        playIv.setContentDescription(playing ? "Duraklat" : "Oynat");
        renderProgress();
    }

    private String appLabel(String pkg) {
        if (pkg == null) return null;
        try {
            String l = String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)));
            return l.length() > 14 ? l.substring(0, 13) + "…" : l;
        } catch (Throwable e) { return null; }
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
                if (s.getState() == PlaybackState.STATE_PLAYING && s.getLastPositionUpdateTime() > 0)
                    pos += (long) ((SystemClock.elapsedRealtime() - s.getLastPositionUpdateTime()) * s.getPlaybackSpeed());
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

    // ---------- duvar kağıdı (Ayarlar'dan çağrılır) ----------

    static void pickWallpaper(Activity a, int req) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        try { a.startActivityForResult(i, req); }
        catch (Throwable e) {
            try { a.startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), req); } catch (Throwable ignored) {}
        }
    }

    /** Seçilen görseli olduğu gibi (orijinal boyutunda) kopyalar. Arka planda çalışır. */
    static boolean copyWallpaper(Context c, Uri u) {
        java.io.File tmp = new java.io.File(c.getFilesDir(), "wallpaper.tmp");
        try (InputStream in = c.getContentResolver().openInputStream(u);
             java.io.FileOutputStream out = new java.io.FileOutputStream(tmp)) {
            byte[] buf = new byte[65536]; int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } catch (Throwable e) { return false; }
        boolean ok = tmp.renameTo(new java.io.File(c.getFilesDir(), "wallpaper.img"));
        if (ok) Ui.prefs(c).edit().putBoolean("wallChanged", true).apply();
        return ok;
    }

    /** İnce ilerleme çizgisi + tutamaç. */
    static class ProgressLine extends View {
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float f;
        ProgressLine(Context c) {
            super(c);
            track.setColor(0x40FFFFFF);
            fill.setColor(0xFFFFFFFF);
        }
        void set(float v) { if (Math.abs(v - f) > 0.0005f) { f = v; invalidate(); } }
        void setNight(boolean n) { fill.setColor(n ? 0xFF9A9AA8 : 0xFFFFFFFF); invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float hh = getHeight(), w = getWidth(), cy = hh / 2f, t = Ui.dp(getContext(), 5), k = Ui.dp(getContext(), 6);
            c.drawRoundRect(0, cy - t / 2, w, cy + t / 2, t / 2, t / 2, track);
            float x = Math.max(k, Math.min(w - k, w * f));
            c.drawRoundRect(0, cy - t / 2, x, cy + t / 2, t / 2, t / 2, fill);
            c.drawCircle(x, cy, k, fill);
        }
    }
}
