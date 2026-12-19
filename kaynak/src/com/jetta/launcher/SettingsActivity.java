package com.jetta.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** v2 Ayarlar: solda bölümler, sağda satırlar. */
public class SettingsActivity extends Activity {
    private static final int PICK_WALL = 31, SAVE_BACKUP = 32, OPEN_BACKUP = 33;
    private static final String[] SECTIONS = {"Görünüm", "Ses", "Telefon ve CarPlay", "Tuşlar", "İzinler", "Yedekleme", "Hakkında"};
    private static final int[] ICONS = {R.drawable.ic_sun, R.drawable.ic_vol_high, R.drawable.ic_mirror,
            R.drawable.ic_keypad, R.drawable.ic_gear, R.drawable.ic_backup, R.drawable.ic_tool};
    private static final int[] COLORS = {0xFF0A84FF, 0xFFFF375F, 0xFF30D158, 0xFFFF9F0A, 0xFF8E8E93, 0xFFBF5AF2, 0xFF5E5CE6};

    private final Handler h = new Handler();
    private SharedPreferences prefs;
    private LinearLayout side, list;
    private TextView title;
    private int section;
    private AlertDialog learnDialog;

    private int dp(float v) { return Ui.dp(this, v); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = Ui.prefs(this);
        Ui.init(this);
        section = b == null ? getIntent().getIntExtra("section", 0) : b.getInt("section", 0);
        FrameLayout root = new FrameLayout(this);
        root.setBackground(Ui.screenBg(this));
        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(18), dp(18), dp(18), dp(18));
        root.addView(row, new FrameLayout.LayoutParams(-1, -1));

        // sol: bölümler
        LinearLayout sideBox = new LinearLayout(this);
        sideBox.setOrientation(LinearLayout.VERTICAL);
        sideBox.setBackground(Ui.glass(this, 26));
        sideBox.setPadding(dp(12), dp(14), dp(12), dp(12));
        row.addView(sideBox, new LinearLayout.LayoutParams(dp(292), -1));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = new ImageView(this);
        back.setImageDrawable(Ui.icon(this, R.drawable.ic_back, 0xFFFFFFFF));
        back.setPadding(dp(12), dp(12), dp(12), dp(12));
        back.setBackground(Ui.solid(this, 0x1FFFFFFF, 14));
        back.setContentDescription("Geri");
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        head.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView t = Ui.text(this, "Ayarlar", 26, 0xFFFFFFFF, Ui.medium());
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.leftMargin = dp(14);
        head.addView(t, tl);
        sideBox.addView(head);
        ScrollView ss = new ScrollView(this);
        side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        ss.addView(side);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, 0, 1);
        sl.topMargin = dp(12);
        sideBox.addView(ss, sl);

        // sağ: satırlar
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setBackground(Ui.glass(this, 26));
        right.setPadding(dp(26), dp(20), dp(26), dp(10));
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, -1, 1);
        rl.leftMargin = dp(14);
        row.addView(right, rl);
        title = Ui.text(this, "", 28, 0xFFFFFFFF, Ui.medium());
        right.addView(title);
        ScrollView rs = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, 0, 0, dp(16));
        rs.addView(list);
        LinearLayout.LayoutParams rsl = new LinearLayout.LayoutParams(-1, 0, 1);
        rsl.topMargin = dp(14);
        right.addView(rs, rsl);
        setContentView(root);
        render();
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("section", section); }

    @Override protected void onResume() {
        super.onResume();
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        render(); // izin ekranından dönünce durumlar güncellensin
    }

    private void render() {
        side.removeAllViews();
        for (int i = 0; i < SECTIONS.length; i++) {
            final int idx = i;
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(dp(10), 0, dp(10), 0);
            r.setBackground(i == section ? Ui.solid(this, 0x2EFFFFFF, 14) : null);
            ImageView ic = new ImageView(this);
            ic.setImageDrawable(Ui.icon(this, ICONS[i], 0xFFFFFFFF));
            ic.setPadding(dp(7), dp(7), dp(7), dp(7));
            ic.setBackground(Ui.solid(this, COLORS[i], 9));
            r.addView(ic, new LinearLayout.LayoutParams(dp(34), dp(34)));
            TextView l = Ui.text(this, SECTIONS[i], 16, 0xFFFFFFFF, i == section ? Ui.medium() : Ui.regular());
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
            ll.leftMargin = dp(14);
            r.addView(l, ll);
            r.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { section = idx; render(); } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(52));
            lp.topMargin = dp(4);
            side.addView(r, lp);
        }
        title.setText(SECTIONS[section]);
        list.removeAllViews();
        switch (section) {
            case 0: appearance(); break;
            case 1: sound(); break;
            case 2: phone(); break;
            case 3: keys(); break;
            case 4: permissions(); break;
            case 5: backup(); break;
            default: about();
        }
    }

    // ---------- satır yapıcılar ----------

    private LinearLayout group() {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setBackground(Ui.solid(this, 0x14FFFFFF, 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(12);
        list.addView(g, lp);
        return g;
    }

    private void note(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(13);
        t.setTextColor(0x99FFFFFF);
        t.setPadding(dp(6), dp(8), dp(6), dp(2));
        list.addView(t);
    }

    private LinearLayout row(LinearLayout g, String label, String sub) {
        if (g.getChildCount() > 0) {
            View sep = new View(this);
            sep.setBackgroundColor(0x1AFFFFFF);
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1)));
            sl.leftMargin = dp(18);
            g.addView(sep, sl);
        }
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(18), dp(12), dp(14), dp(12));
        r.setMinimumHeight(dp(60));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(Ui.text(this, label, 17, 0xFFFFFFFF, Ui.regular()));
        if (sub != null && !sub.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(sub);
            s.setTextSize(13);
            s.setTextColor(0x99FFFFFF);
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
            sp.topMargin = dp(3);
            texts.addView(s, sp);
        }
        r.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        g.addView(r);
        return r;
    }

    private void toggle(LinearLayout g, String label, String sub, final String key, boolean def, final Runnable after) {
        LinearLayout r = row(g, label, sub);
        final Switch s = new Switch(this);
        s.setChecked(prefs.getBoolean(key, def));
        s.setClickable(false);
        r.addView(s);
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean n = !s.isChecked();
                s.setChecked(n);
                prefs.edit().putBoolean(key, n).apply();
                if (after != null) after.run();
            }
        });
    }

    private void action(LinearLayout g, String label, String value, final Runnable r) {
        LinearLayout row = row(g, label, null);
        if (value != null) {
            TextView v = Ui.text(this, value, 15, 0x99FFFFFF, Ui.regular());
            v.setMaxWidth(dp(260));
            row.addView(v);
        }
        ImageView ch = new ImageView(this);
        ch.setImageDrawable(Ui.icon(this, R.drawable.ic_next, 0x66FFFFFF));
        ch.setRotation(0);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(dp(16), dp(16));
        cl.leftMargin = dp(10);
        row.addView(ch, cl);
        row.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { r.run(); } });
    }

    private void status(LinearLayout g, String label, boolean ok, final Runnable fix) {
        LinearLayout row = row(g, label, null);
        TextView v = Ui.text(this, ok ? "Açık" : "Kapalı · Aç", 15, ok ? 0xFF30D158 : 0xFFFF9F0A, Ui.medium());
        row.addView(v);
        row.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { fix.run(); } });
    }

    private String appName(String key) {
        String pkg = AppResolver.savedPackage(this, key);
        if (pkg == null) return "Otomatik";
        try { return String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0))); }
        catch (Throwable e) { return "Otomatik"; }
    }

    // ---------- bölümler ----------

    private void appearance() {
        LinearLayout g = group();
        action(g, "Duvar kağıdı seç", null, new Runnable() { public void run() { MainActivity.pickWallpaper(SettingsActivity.this, PICK_WALL); } });
        action(g, "Varsayılan duvar kağıdına dön", null, new Runnable() { public void run() {
            new java.io.File(getFilesDir(), "wallpaper.img").delete();
            prefs.edit().putBoolean("wallChanged", true).apply();
            Glass.prepare(Ui.wallpaper(SettingsActivity.this));
            Ui.toast(SettingsActivity.this, "Varsayılan duvar kağıdı");
        } });
        LinearLayout g2 = group();
        int m = prefs.getInt("nightMode", 0);
        action(g2, "Gece modu", m == 0 ? "Otomatik (20:00 - 07:00)" : m == 1 ? "Hep açık" : "Kapalı", new Runnable() { public void run() {
            choose("Gece modu", new String[]{"Otomatik (20:00 - 07:00)", "Hep açık", "Kapalı"}, new Chosen() { public void on(int w) {
                prefs.edit().putInt("nightMode", w).apply(); Ui.init(SettingsActivity.this); render();
            } });
        } });
        note("Gece modunda parlaklık değişmez, sadece beyaz yerler koyulaşır.");
        LinearLayout gb = group();
        toggle(gb, "Parlaklığı sabit tut", "Geri görüş kamerası ya da başka bir uygulama kısarsa geri açar", "brightLock", true, new Runnable() { public void run() {
            if (!Actions.canWriteSettings(SettingsActivity.this)) Actions.askWriteSettings(SettingsActivity.this);
            OverlayService.enforceBrightnessNow();
        } });
        if (!Actions.canWriteSettings(this)) status(gb, "Gerekli izin: Sistem ayarlarını değiştir", false, new Runnable() { public void run() { Actions.askWriteSettings(SettingsActivity.this); } });
        int lvl = prefs.getInt("brightLevel", 255);
        action(gb, "Sabit seviye", lvl >= 250 ? "En yüksek" : Math.round(lvl / 2.55f) + "%", new Runnable() { public void run() {
            choose("Parlaklık seviyesi", new String[]{"En yüksek", "%80", "%60", "%40"}, new Chosen() { public void on(int w) {
                int[] v = {255, 204, 153, 102};
                prefs.edit().putInt("brightLevel", v[w]).apply();
                OverlayService.enforceBrightnessNow();
                render();
            } });
        } });
        note("Ekran farlar yanınca donanımdan kararıyorsa (aydınlatma kablosu) bunu Android'den aşamayız. O zaman ekranın kendi ayarlarında \"far açıkken karart\" benzeri seçeneği kapat.");
        LinearLayout g3 = group();
        toggle(g3, "Uyanınca karşılama", "Ekran açılınca VW logosu ve JETTA yazısı", "splashOnWake", true, null);
    }

    private void sound() {
        LinearLayout g = group();
        toggle(g, "Ekrandan ses ayarı", "Kapalıysa ses barı hiç görünmez, ses ekrandan değiştirilemez", "volBar", true, new Runnable() { public void run() { OverlayService.refresh(SettingsActivity.this); render(); } });
        if (prefs.getBoolean("volBar", true))
            toggle(g, "Her ekranda göster", "CarPlay ve harita açıkken de üstte kalır (kapalıysa sadece ana ekranda)", "barOn", true, new Runnable() { public void run() { OverlayService.refresh(SettingsActivity.this); } });
        if (prefs.getBoolean("volBar", true)) {
            int vm = prefs.getInt("volMethod", 0);
            final String[] vms = {"A · Tuş gibi kademe", "B · Doğrudan", "C · Kademe + sistem paneli", "D · Microntek (av_volume)", "E · Ses tuşu olayı"};
            action(g, "Ses barı yöntemi", vms[Math.min(vm, vms.length - 1)], new Runnable() { public void run() {
                choose("Ses barı yöntemi", vms, new Chosen() { public void on(int w) {
                    prefs.edit().putInt("volMethod", w).apply(); render();
                } });
            } });
        }
        note("Bardan sesi değiştirince hoparlör sesi değişmiyorsa Araçlar > Ses testi ile hangi harfin çalıştığını bul, buradan onu seç.");
        LinearLayout g2 = group();
        toggle(g2, "Açılış ses seviyesi", "Kontak açılınca ses hep bu seviyeden başlar", "startVolOn", false, new Runnable() { public void run() { render(); } });
        if (prefs.getBoolean("startVolOn", false)) {
            LinearLayout r = row(g2, "Seviye", null);
            final TextView val = Ui.text(this, prefs.getInt("startVol", 35) + "%", 15, 0xFFFFFFFF, Ui.medium());
            SeekBar sb = new SeekBar(this);
            sb.setMax(100);
            sb.setProgress(prefs.getInt("startVol", 35));
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar s, int v, boolean u) { val.setText(v + "%"); if (u) prefs.edit().putInt("startVol", v).apply(); }
                @Override public void onStartTrackingTouch(SeekBar s) {}
                @Override public void onStopTrackingTouch(SeekBar s) {}
            });
            r.addView(sb, new LinearLayout.LayoutParams(dp(300), dp(40)));
            r.addView(val, new LinearLayout.LayoutParams(dp(54), -2));
        }
        LinearLayout g3 = group();
        action(g3, "Ekolayzer", appName("eq"), new Runnable() { public void run() { Actions.equalizer(SettingsActivity.this); } });
        action(g3, "Ekolayzer uygulamasını seç", null, new Runnable() { public void run() { AppResolver.pick(SettingsActivity.this, "eq"); } });
        action(g3, "Müzik uygulaması", appName("music"), new Runnable() { public void run() { AppResolver.pick(SettingsActivity.this, "music"); } });
    }

    private void phone() {
        LinearLayout g = group();
        action(g, "CarPlay uygulaması", appName("mirror"), new Runnable() { public void run() { AppResolver.pick(SettingsActivity.this, "mirror"); } });
        toggle(g, "Telefon bağlanınca CarPlay'i aç", "iPhone USB'ye takılınca ya da CarPlay adaptörü görününce", "autoCarPlay", true, new Runnable() { public void run() { OverlayService.refresh(SettingsActivity.this); } });
        String bt = prefs.getString("cpBtName", "");
        action(g, "Bluetooth ile de aç", bt.isEmpty() ? "Kapalı" : bt, new Runnable() { public void run() { pickBtDevice(); } });
        note("Kablosuz CarPlay adaptörü (AutoKit dongle) takılıysa ekran açılınca CarPlay uygulaması kendiliğinden açılır. Bluetooth yolu ancak ekran telefonu Android'in kendi Bluetooth'uyla görüyorsa çalışır.");
        LinearLayout g2 = group();
        toggle(g2, "Ana ekranda arama kartı", "Gelen arama müzik kartının yerinde görünür", "callCard", true, null);
        action(g2, "Harita uygulaması", appName("maps"), new Runnable() { public void run() { AppResolver.pick(SettingsActivity.this, "maps"); } });
        action(g2, "Telefon uygulaması", appName("phone"), new Runnable() { public void run() { AppResolver.pick(SettingsActivity.this, "phone"); } });
        note("Arama kartı, ekranın telefon uygulamasının bildirimini okur. Çalışıp çalışmadığını Araçlar > Arama bildirimi testi ile görebilirsin.");
    }

    private void keys() {
        LinearLayout g = group();
        status(g, "Jetta tuşlar izni (erişilebilirlik)", KeyService.enabled(), new Runnable() { public void run() { Perms.accessibility(SettingsActivity.this); } });
        toggle(g, "Kenarda geri tuşu", "Dokun: geri · Basılı tut: son uygulamalar · Çift dokun: ana ekran", "edgeOn", false, new Runnable() { public void run() { OverlayService.refresh(SettingsActivity.this); } });
        note("Geri tuşu ve direksiyon tuşları her uygulamada çalışsın diye erişilebilirlik listesinde \"Jetta\" iznini açman gerekiyor.");
        LinearLayout g2 = group();
        action(g2, "Direksiyon tuşu öğret", null, new Runnable() { public void run() { learnKey(); } });
        Map<String, ?> all = Actions.keyMap(this).getAll();
        for (final Map.Entry<String, ?> e : all.entrySet()) {
            String name = KeyEvent.keyCodeToString(Integer.parseInt(e.getKey())).replace("KEYCODE_", "");
            action(g2, "Tuş " + name, Actions.keyActionTitle(String.valueOf(e.getValue())) + " · sil", new Runnable() { public void run() {
                Actions.keyMap(SettingsActivity.this).edit().remove(e.getKey()).apply(); render();
            } });
        }
    }

    private void permissions() {
        LinearLayout g = group();
        status(g, "Diğer uygulamaların üzerinde göster", Ui.overlayAllowed(this), new Runnable() { public void run() { Perms.overlay(SettingsActivity.this); } });
        status(g, "Bildirim erişimi (müzik ve arama)", Ui.listenerAllowed(this), new Runnable() { public void run() { Perms.listener(SettingsActivity.this); } });
        status(g, "Konum (Yolculuk)", Perms.location(this), new Runnable() { public void run() {
            if (android.os.Build.VERSION.SDK_INT >= 23) requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION}, 9);
        } });
        status(g, "Sistem ayarlarını değiştir (parlaklık)", Actions.canWriteSettings(this), new Runnable() { public void run() { Actions.askWriteSettings(SettingsActivity.this); } });
        status(g, "Jetta tuşlar (erişilebilirlik)", KeyService.enabled(), new Runnable() { public void run() { Perms.accessibility(SettingsActivity.this); } });
        LinearLayout g2 = group();
        action(g2, "Varsayılan ana ekran", null, new Runnable() { public void run() { Perms.home(SettingsActivity.this); } });
        action(g2, "Android ayarları", null, new Runnable() { public void run() { Actions.start(SettingsActivity.this, new Intent(android.provider.Settings.ACTION_SETTINGS)); } });
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        OverlayService.refresh(this);
        render();
    }

    private void backup() {
        LinearLayout g = group();
        action(g, "Yedekle", null, new Runnable() { public void run() {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE, "jetta-yedek-" + new SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(new Date()) + ".json");
            try { startActivityForResult(i, SAVE_BACKUP); } catch (Throwable e) { Ui.toast(SettingsActivity.this, "Dosya kaydetme ekranı açılamadı"); }
        } });
        action(g, "Yedekten geri yükle", null, new Runnable() { public void run() {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            try { startActivityForResult(i, OPEN_BACKUP); } catch (Throwable e) { Ui.toast(SettingsActivity.this, "Dosya seçme ekranı açılamadı"); }
        } });
        note("Yedekte: ayarlar, dock ve tuş eşlemeleri, öğretilen direksiyon tuşları, Yolculuk kayıtları ve duvar kağıdı. Ekranı değiştirince ya da sıfırlayınca geri yüklersin.");
    }

    private void about() {
        LinearLayout g = group();
        String v = "";
        try { v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Throwable ignored) {}
        row(g, "Jetta Launcher", "Sürüm " + v);
        String pend = Updater.pendingName(this);
        action(g, "Güncellemeleri denetle", pend != null ? "Yeni: " + pend : null, new Runnable() { public void run() {
            Ui.toast(SettingsActivity.this, "Bakılıyor…");
            Updater.check(SettingsActivity.this, true, new Updater.Result() {
                @Override public void onResult(int code, String name) {
                    if (code < 0) Ui.toast(SettingsActivity.this, "İnternete ulaşılamadı");
                    else if (code > Updater.myCode(SettingsActivity.this)) Ui.toast(SettingsActivity.this, "Yeni sürüm var: " + name);
                    else Ui.toast(SettingsActivity.this, "En son sürüm yüklü");
                    render();
                }
            });
        } });
        action(g, "İndirme sayfası", "tuna.vodsdownload.com", new Runnable() { public void run() { Actions.start(SettingsActivity.this, new Intent(Intent.ACTION_VIEW, Uri.parse(Updater.PAGE))); } });
        LinearLayout g2 = group();
        action(g2, "Yolculuk", null, new Runnable() { public void run() { startActivity(new Intent(SettingsActivity.this, StatsActivity.class)); } });
        action(g2, "Araçlar", null, new Runnable() { public void run() { startActivity(new Intent(SettingsActivity.this, ToolsActivity.class)); } });
    }

    // ---------- yardımcılar ----------

    interface Chosen { void on(int which); }

    private void choose(String t, String[] items, final Chosen c) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert).setTitle(t)
                .setItems(items, new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface d, int w) { c.on(w); } }).show();
    }

    private void pickBtDevice() {
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        final List<BluetoothDevice> devs = new ArrayList<>();
        try { if (a != null) { Set<BluetoothDevice> b = a.getBondedDevices(); if (b != null) devs.addAll(b); } } catch (Throwable ignored) {}
        String[] names = new String[devs.size() + 1];
        names[0] = "Kapalı";
        for (int i = 0; i < devs.size(); i++) { String n = devs.get(i).getName(); names[i + 1] = n == null ? devs.get(i).getAddress() : n; }
        if (devs.isEmpty()) Ui.toast(this, "Eşleşmiş cihaz bulunamadı. Ekran kendi Bluetooth modülünü kullanıyor olabilir.");
        final String[] fn = names;
        choose("Hangi telefon bağlanınca?", names, new Chosen() { public void on(int w) {
            if (w == 0) prefs.edit().remove("cpBt").remove("cpBtName").apply();
            else prefs.edit().putString("cpBt", devs.get(w - 1).getAddress()).putString("cpBtName", fn[w]).apply();
            OverlayService.refresh(SettingsActivity.this);
            render();
        } });
    }

    private void learnKey() {
        final int[] got = {-1};
        final TextView msg = new TextView(this);
        msg.setText("Şimdi direksiyondaki tuşa bas.\n\n(Jetta tuşlar izni kapalıysa sadece bu ekran açıkken yakalanır.)");
        msg.setTextSize(17);
        msg.setTextColor(0xFFFFFFFF);
        msg.setPadding(dp(24), dp(16), dp(24), dp(8));
        learnDialog = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Tuş öğret").setView(msg)
                .setNegativeButton("Vazgeç", null).create();
        final KeyService.KeyLearner l = new KeyService.KeyLearner() {
            @Override public void onKey(final int k) {
                h.post(new Runnable() { @Override public void run() { gotKey(k); } });
            }
        };
        KeyService.learner = l;
        learnDialog.setOnKeyListener(new DialogInterface.OnKeyListener() {
            @Override public boolean onKey(DialogInterface d, int k, KeyEvent e) {
                if (k == KeyEvent.KEYCODE_BACK) return false;
                if (e.getAction() == KeyEvent.ACTION_UP) gotKey(k);
                return true;
            }
        });
        learnDialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) { if (KeyService.learner == l) KeyService.learner = null; }
        });
        learnDialog.show();
    }

    private void gotKey(final int k) {
        if (learnDialog == null || !learnDialog.isShowing()) return;
        KeyService.learner = null;
        learnDialog.dismiss();
        final String[] acts = Actions.KEY_ACTIONS;
        String[] names = new String[acts.length];
        for (int i = 0; i < acts.length; i++) names[i] = Actions.keyActionTitle(acts[i]);
        choose("Tuş " + KeyEvent.keyCodeToString(k).replace("KEYCODE_", "") + " ne yapsın?", names, new Chosen() { public void on(int w) {
            Actions.keyMap(SettingsActivity.this).edit().putString(String.valueOf(k), acts[w]).apply();
            render();
        } });
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri u = data.getData();
        final int r = req;
        new Thread(new Runnable() {
            @Override public void run() {
                String msg;
                try {
                    if (r == PICK_WALL) {
                        msg = MainActivity.copyWallpaper(SettingsActivity.this, u) ? "Duvar kağıdı değişti" : "Görsel açılamadı";
                        Glass.prepare(Ui.wallpaper(SettingsActivity.this));
                    } else if (r == SAVE_BACKUP) { Backup.write(SettingsActivity.this, u); msg = "Yedek kaydedildi"; }
                    else if (r == OPEN_BACKUP) {
                        Backup.restore(SettingsActivity.this, u);
                        Ui.prefs(SettingsActivity.this).edit().putBoolean("wallChanged", true).apply();
                        Glass.prepare(Ui.wallpaper(SettingsActivity.this));
                        msg = "Yedek geri yüklendi";
                    } else return;
                } catch (Throwable e) { msg = "Olmadı: " + e.getMessage(); }
                final String m = msg;
                h.post(new Runnable() { @Override public void run() {
                    Ui.toast(SettingsActivity.this, m);
                    Ui.init(SettingsActivity.this);
                    OverlayService.refresh(SettingsActivity.this);
                    render();
                } });
            }
        }).start();
    }
}
