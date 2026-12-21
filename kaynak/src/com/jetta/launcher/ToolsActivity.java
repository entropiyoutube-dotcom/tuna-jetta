package com.jetta.launcher;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** Araçlar: tanı raporu, mini terminal, kısayollar, APK yükleyici. */
public class ToolsActivity extends Activity {
    static final String AUTOKIT_URL = "http://121.40.123.198:8080/autokit/autokit.apk"; // Carlinkit resmi adresi
    static final String FILES_URL = "https://f-droid.org/repo/me.zhanghai.android.files_40.apk"; // Material Files, GPL-3
    static final String TERM_URL = "https://f-droid.org/repo/jackpal.androidterm_72.apk";        // Android Terminal Emulator, Apache-2
    private static final int PICK_APK = 7, WRITE_REQ = 8, PICK_USB = 9;

    private final Handler h = new Handler();
    private TextView out;
    private EditText cmd;
    private ScrollView outScroll;
    private String lastReport;

    private int dp(float v) { return Ui.dp(this, v); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.screenBg(this));
        root.setPadding(dp(18), dp(96), dp(18), dp(18)); // üstte ses barına yer

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = chip("‹  Geri", 0x14FFFFFF, 0xFFFFFFFF);
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        head.addView(back);
        TextView title = Ui.text(this, "ARAÇLAR", 14, 0xFFFFFFFF, Ui.brand(this));
        title.setLetterSpacing(0.35f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.leftMargin = dp(18);
        head.addView(title, tlp);
        root.addView(head);

        root.addView(row(
                btn("Tanı raporu", new Runnable() { @Override public void run() { report(); } }),
                btn("Raporu kaydet", new Runnable() { @Override public void run() { saveReport(); } }),
                btn("Orijinal uygulamaları USB'ye kopyala", new Runnable() { @Override public void run() { pickUsb(); } }),
                btn("Ses testi", new Runnable() { @Override public void run() { soundTest(); } }),
                btn("Bildirim testi (arama / BT müzik)", new Runnable() { @Override public void run() { callTest(); } }),
                btn("APK yükle", new Runnable() { @Override public void run() { pickApk(); } }),
                btn("AutoKit indir (resmi)", new Runnable() { @Override public void run() { open(new Intent(Intent.ACTION_VIEW, Uri.parse(AUTOKIT_URL))); } }),
                btn("Zip açıcı indir", new Runnable() { @Override public void run() { open(new Intent(Intent.ACTION_VIEW, Uri.parse(FILES_URL))); } }),
                btn("Terminal indir", new Runnable() { @Override public void run() { open(new Intent(Intent.ACTION_VIEW, Uri.parse(TERM_URL))); } })
        ));
        root.addView(row(
                btn("Geliştirici seçenekleri", new Runnable() { @Override public void run() { open(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)); } }),
                btn("Wi-Fi", new Runnable() { @Override public void run() { open(new Intent(Settings.ACTION_WIFI_SETTINGS)); } }),
                btn("Uygulamalar", new Runnable() { @Override public void run() { open(new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)); } }),
                btn("Varsayılan ana ekran", new Runnable() { @Override public void run() { open(new Intent(Settings.ACTION_HOME_SETTINGS)); } }),
                btn("Ayarlar", new Runnable() { @Override public void run() { open(new Intent(Settings.ACTION_SETTINGS)); } })
        ));
        root.addView(row(
                quick("IP adresim", "ip addr 2>/dev/null | grep 'inet ' || ifconfig"),
                quick("Sistem bilgisi", "getprop ro.build.version.release; getprop ro.build.version.sdk; getprop ro.product.manufacturer; getprop ro.product.model; getprop ro.board.platform; getprop ro.build.display.id"),
                quick("ADB durumu", "getprop service.adb.tcp.port; getprop persist.adb.tcp.port; getprop init.svc.adbd; settings get global adb_enabled"),
                quick("Uygulamalar", "pm list packages -3"),
                quick("CarPlay/kamera ara", "pm list packages | grep -iE 'zlink|autokit|carlink|tlink|easyconn|carplay|avin|camera|backcar|radio|canbus|can\\.|syu|fyt|microntek|hct'"),
                quick("Bellek", "cat /proc/meminfo | head -3; df /data")
        ));

        LinearLayout cmdRow = new LinearLayout(this);
        cmdRow.setGravity(Gravity.CENTER_VERTICAL);
        cmd = new EditText(this);
        cmd.setHint("Komut yaz (ör. getprop | grep gps)");
        cmd.setHintTextColor(0x80FFFFFF);
        cmd.setTextColor(0xFFFFFFFF);
        cmd.setTextSize(15);
        cmd.setSingleLine(true);
        cmd.setImeOptions(EditorInfo.IME_ACTION_GO);
        cmd.setBackground(Ui.solid(this, 0x14FFFFFF, 14));
        cmd.setPadding(dp(14), dp(10), dp(14), dp(10));
        cmd.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int a, android.view.KeyEvent e) { run(cmd.getText().toString()); return true; }
        });
        cmdRow.addView(cmd, new LinearLayout.LayoutParams(0, dp(52), 1));
        TextView go = chip("Çalıştır", 0xFFFFFFFF, 0xFF111114);
        go.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { run(cmd.getText().toString()); } });
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-2, dp(52));
        glp.leftMargin = dp(10);
        cmdRow.addView(go, glp);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(12);
        root.addView(cmdRow, clp);

        outScroll = new ScrollView(this);
        out = new TextView(this);
        out.setTypeface(android.graphics.Typeface.MONOSPACE);
        out.setTextSize(13);
        out.setTextColor(0xFFD7E0EE);
        out.setTextIsSelectable(true);
        out.setPadding(dp(14), dp(12), dp(14), dp(12));
        out.setText("Bir düğmeye bas ya da komut yaz.\nNot: Root olmadığı için komutlar normal uygulama yetkisiyle çalışır.");
        outScroll.addView(out);
        outScroll.setBackground(Ui.solid(this, 0x0FFFFFFF, 16));
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(-1, 0, 1);
        olp.topMargin = dp(12);
        root.addView(outScroll, olp);
        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    // ----- arayüz parçaları -----

    private TextView chip(String s, int bg, int fg) {
        TextView t = Ui.text(this, s, 15, fg, Ui.medium());
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(18), dp(12), dp(18), dp(12));
        t.setBackground(Ui.solid(this, bg, 14));
        t.setClickable(true);
        return t;
    }

    private View btn(String s, final Runnable r) {
        TextView t = chip(s, 0x1AFFFFFF, 0xFFFFFFFF);
        t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { r.run(); } });
        return t;
    }

    private View quick(String label, final String command) {
        TextView t = chip(label, 0x2614B8A6, 0xFF9FF3E3);
        t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { cmd.setText(command); run(command); } });
        return t;
    }

    private View row(View... vs) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout l = new LinearLayout(this);
        for (int i = 0; i < vs.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(48));
            if (i > 0) lp.leftMargin = dp(10);
            l.addView(vs[i], lp);
        }
        hs.addView(l);
        hs.setPadding(0, dp(12), 0, 0);
        return hs;
    }

    private void open(Intent i) {
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Throwable e) { Toast.makeText(this, "Bu ekranda bu sayfa yok", Toast.LENGTH_SHORT).show(); }
    }

    private void show(final String s) {
        h.post(new Runnable() { @Override public void run() { out.setText(s); outScroll.scrollTo(0, 0); } });
    }

    // ----- terminal -----

    private void run(final String command) {
        if (command == null || command.trim().isEmpty()) return;
        out.setText("$ " + command + "\n…");
        new Thread(new Runnable() {
            @Override public void run() { show("$ " + command + "\n" + exec(command)); }
        }).start();
    }

    static String exec(String command) {
        try {
            Process p = new ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start();
            StringBuilder sb = new StringBuilder();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            long start = System.currentTimeMillis();
            while ((line = r.readLine()) != null) {
                sb.append(line).append('\n');
                if (sb.length() > 60000 || System.currentTimeMillis() - start > 10000) { sb.append("… (kesildi)\n"); break; }
            }
            if (Build.VERSION.SDK_INT >= 26) { if (!p.waitFor(2, TimeUnit.SECONDS)) p.destroy(); } else p.destroy();
            return sb.length() == 0 ? "(çıktı yok)" : sb.toString();
        } catch (Throwable e) { return "Hata: " + e.getMessage(); }
    }

    // ----- tanı raporu -----

    private void report() {
        out.setText("Rapor hazırlanıyor…");
        new Thread(new Runnable() { @Override public void run() { lastReport = buildReport(); show(lastReport); } }).start();
    }

    private String buildReport() {
        StringBuilder s = new StringBuilder();
        s.append("JETTA TANI RAPORU\n").append(new java.util.Date()).append("\n\n");
        s.append("== Sistem\n");
        s.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        s.append("Üretici/model: ").append(Build.MANUFACTURER).append(" / ").append(Build.MODEL).append(" / ").append(Build.DEVICE).append('\n');
        s.append("İşlemci: ").append(Build.HARDWARE).append(" ").append(Build.BOARD).append(" ").append(join(Build.SUPPORTED_ABIS)).append('\n');
        s.append("Yazılım: ").append(Build.DISPLAY).append('\n');
        DisplayMetrics m = getResources().getDisplayMetrics();
        s.append("Ekran: ").append(m.widthPixels).append("x").append(m.heightPixels).append(" px, yoğunluk ").append(m.densityDpi).append(" dpi (x").append(m.density).append(")\n");
        s.append("RAM: ").append(exec("head -1 /proc/meminfo").trim()).append('\n');

        s.append("\n== Ağ\n");
        s.append("IP: ").append(ips()).append('\n');
        s.append("ADB açık: ").append(Settings.Global.getInt(getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1 ? "evet" : "hayır").append('\n');
        s.append("ADB ağ portu: ").append(exec("getprop service.adb.tcp.port").trim()).append(" / ").append(exec("getprop persist.adb.tcp.port").trim()).append('\n');
        s.append("adbd: ").append(exec("getprop init.svc.adbd").trim()).append('\n');

        s.append("\n== İzinler\n");
        s.append("Diğer uygulamaların üzerinde göster: ").append(Ui.overlayAllowed(this) ? "açık" : "kapalı").append('\n');
        s.append("Müzik (bildirim erişimi): ").append(Ui.listenerAllowed(this) ? "açık" : "kapalı").append('\n');
        boolean loc = Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        s.append("Konum: ").append(loc ? "açık" : "kapalı").append('\n');

        s.append("\n== GPS\n");
        TripStore t = TripStore.get(this);
        long ago = t.lastFixAt == 0 ? -1 : (System.currentTimeMillis() - t.lastFixAt) / 1000;
        s.append("Son konum: ").append(ago < 0 ? "hiç gelmedi" : ago + " sn önce").append('\n');
        s.append("Ölçüm sıklığı: ").append(String.format(Locale.ROOT, "%.1f", t.fixRateHz())).append(" Hz\n");
        s.append("Doğruluk: ").append(t.lastAccuracy < 0 ? "-" : Math.round(t.lastAccuracy) + " m").append('\n');

        s.append("\n== İlgili uygulamalar\n");
        String[] keys = {"zlink", "autokit", "carlink", "tlink", "easyconn", "carplay", "phonelink", "avin", "camera", "backcar", "reverse",
                "radio", "fm", "canbus", "can.", ".can", "syu", "fyt", "microntek", "hct", "ts.", "bt", "bluetooth", "music", "navi", "maps"};
        PackageManager pm = getPackageManager();
        List<PackageInfo> pkgs = pm.getInstalledPackages(0);
        for (PackageInfo p : pkgs) {
            String n = p.packageName.toLowerCase(Locale.ROOT);
            for (String k : keys) if (n.contains(k)) {
                String label = String.valueOf(p.applicationInfo.loadLabel(pm));
                boolean on = p.applicationInfo.enabled;
                s.append("- ").append(label).append("  [").append(p.packageName).append("]").append(on ? "" : "  (devre dışı)").append('\n');
                break;
            }
        }
        s.append("\n== CANBUS izleri (sistem özellikleri)\n");
        String props = exec("getprop | grep -iE 'can|mcu|vehicle|car\\.|speed' | head -40");
        s.append(props.trim().isEmpty() ? "(bulunamadı)\n" : props);
        s.append("\nJetta sürümü: ").append(versionName()).append('\n');
        return s.toString();
    }

    private String versionName() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Throwable e) { return "?"; }
    }

    private static String join(String[] a) {
        StringBuilder sb = new StringBuilder();
        for (String x : a) { if (sb.length() > 0) sb.append(','); sb.append(x); }
        return sb.toString();
    }

    private static String ips() {
        StringBuilder sb = new StringBuilder();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!a.isLoopbackAddress() && a instanceof Inet4Address) {
                        if (sb.length() > 0) sb.append(", ");
                        sb.append(a.getHostAddress()).append(" (").append(ni.getName()).append(')');
                    }
                }
            }
        } catch (Throwable ignored) {}
        return sb.length() == 0 ? "bağlı değil" : sb.toString();
    }

    private void saveReport() {
        if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT < 29
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, WRITE_REQ);
            return;
        }
        new Thread(new Runnable() {
            @Override public void run() {
                if (lastReport == null) lastReport = buildReport();
                File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                File f = new File(dir, "jetta-rapor.txt");
                try {
                    dir.mkdirs();
                    FileOutputStream o = new FileOutputStream(f);
                    o.write(lastReport.getBytes("UTF-8"));
                    o.close();
                    show("Kaydedildi: " + f.getAbsolutePath() + "\n\n" + lastReport);
                } catch (Throwable e) {
                    File g = new File(getExternalFilesDir(null), "jetta-rapor.txt");
                    try {
                        FileOutputStream o = new FileOutputStream(g);
                        o.write(lastReport.getBytes("UTF-8"));
                        o.close();
                        show("Kaydedildi: " + g.getAbsolutePath() + "\n\n" + lastReport);
                    } catch (Throwable e2) { show("Kaydedilemedi: " + e2.getMessage()); }
                }
            }
        }).start();
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (code == WRITE_REQ) saveReport();
    }

    // ----- APK yükleyici -----

    private void pickApk() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try { startActivityForResult(i, PICK_APK); }
        catch (Throwable e) { open(new Intent(Intent.ACTION_GET_CONTENT).setType("*/*")); }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == PICK_USB && res == RESULT_OK && data != null && data.getData() != null) { copySystemApps(data.getData()); return; }
        if (req != PICK_APK || res != RESULT_OK || data == null || data.getData() == null) return;
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(this, "Önce Jetta'ya uygulama yükleme izni ver, sonra tekrar seç", Toast.LENGTH_LONG).show();
            open(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
            return;
        }
        Intent i = new Intent(Intent.ACTION_INSTALL_PACKAGE).setData(data.getData())
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(i); }
        catch (Throwable e) {
            try { startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(data.getData(), "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); }
            catch (Throwable e2) { Toast.makeText(this, "Yükleyici açılamadı", Toast.LENGTH_SHORT).show(); }
        }
    }

    /** Kendini arattırınca ekranın telefon uygulamasının bildirimi gelmiş mi, içinde ne var? */
    private void callTest() {
        StringBuilder b = new StringBuilder();
        b.append("BİLDİRİM TESTİ (arama ve Bluetooth müzik)\n");
        try {
            android.media.session.MediaSessionManager msm = (android.media.session.MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
            java.util.List<android.media.session.MediaController> l = msm.getActiveSessions(new android.content.ComponentName(this, MediaListener.class));
            b.append("Müzik oturumları: ").append(l.isEmpty() ? "YOK (çalan uygulama oturum açmıyor)" : "").append("\n");
            for (android.media.session.MediaController mc : l) b.append("  ").append(mc.getPackageName()).append(mc.getMetadata() != null ? " · " + mc.getMetadata().getString(android.media.MediaMetadata.METADATA_KEY_TITLE) : " · şarkı bilgisi yok").append("\n");
        } catch (Throwable e) { b.append("Müzik oturumları okunamadı (bildirim erişimi kapalı?)\n"); }
        MediaListener.Song g = MediaListener.song();
        b.append("Bildirimden okunan şarkı: ").append(g == null ? "yok" : g.title + " - " + g.artist + " (" + g.pkg + ")").append("\n");
        b.append("Bildirim erişimi: ").append(Ui.listenerAllowed(this) ? "açık" : "KAPALI (Ayarlar > İzinler)").append("\n");
        b.append("Dinleyici bağlı: ").append(MediaListener.connected() ? "evet" : "hayır").append("\n");
        MediaListener.Call c = MediaListener.current();
        b.append("Şu an arama: ").append(c == null ? "yok" : (c.incoming ? "GELEN " : "GÖRÜŞME ") + c.name + " (" + c.pkg + ")"
                + "\n  düğmeler: cevapla=" + (c.answer != null) + " reddet=" + (c.decline != null) + " kapat=" + (c.hangup != null) + " beklet=" + (c.hold != null)).append("\n");
        b.append("\nYapılacak: arama için kendini arat ve açmadan bu düğmeye bas; BT müzik için telefondan şarkı açıp bu düğmeye bas.\nAşağıda son bildirimler var. Telefon uygulamasının satırını bana gönderirsen kartı ona göre ayarlarım.\n\n");
        b.append(MediaListener.log());
        show(b.toString());
    }

    /** Hangi yöntemle hoparlör sesi gerçekten değişiyor? Kullanıcı dinleyip söyler. */
    private void soundTest() {
        final android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        final String[] names = {"A · Tuş gibi kademe", "B · Doğrudan", "C · Kademe + panel", "D · Microntek", "E · Ses tuşu olayı"};
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        box.setPadding(p, p / 2, p, 0);
        final android.widget.TextView info = new android.widget.TextView(this);
        info.setTextColor(0xFFFFFFFF);
        info.setTextSize(14);
        box.addView(info);
        final Runnable refresh = new Runnable() { @Override public void run() {
            String av = "";
            try { av = am.getParameters("av_volume="); } catch (Throwable ignored) {}
            info.setText("Müzik çalarken her harfin + ve - düğmesine bas, hoparlör sesi değişiyor mu dinle.\n"
                    + "Android müzik sesi: " + am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) + "/" + am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
                    + "   av_volume: " + (av == null || av.isEmpty() ? "yok" : av) + "\n");
        } };
        refresh.run();
        for (int i = 0; i < names.length; i++) {
            final int mode = i == 2 ? 2 : i;
            android.widget.LinearLayout row = new android.widget.LinearLayout(this);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            android.widget.TextView l = new android.widget.TextView(this);
            l.setText(names[i]); l.setTextColor(0xFFFFFFFF); l.setTextSize(15);
            row.addView(l, new android.widget.LinearLayout.LayoutParams(0, -2, 1));
            for (final int d : new int[]{-2, 2}) {
                android.widget.Button b = new android.widget.Button(this);
                b.setText(d > 0 ? "+" : "−");
                b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
                    int old = Ui.prefs(ToolsActivity.this).getInt("volMethod", 0);
                    Ui.prefs(ToolsActivity.this).edit().putInt("volMethod", mode).commit();
                    int max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC);
                    VolumeBar.setSystemVolume(ToolsActivity.this, am, Math.max(0, Math.min(max, am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) + d)));
                    Ui.prefs(ToolsActivity.this).edit().putInt("volMethod", old).commit();
                    h.postDelayed(refresh, 300);
                } });
                row.addView(b, new android.widget.LinearLayout.LayoutParams(Ui.dp(this, 64), -2));
            }
            box.addView(row);
        }
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(box);
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Ses testi").setView(sv)
                .setNegativeButton("Kapat", null)
                .setNeutralButton("Ekran bilgisini göster", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) { vendorInfo(); }
                }).show();
    }

    /** Ekranın hangi üreticinin sistemini kullandığını anlamak için. */
    private void vendorInfo() {
        StringBuilder b = new StringBuilder("EKRAN BİLGİSİ (bunun fotoğrafını gönder)\n");
        b.append("Model: ").append(android.os.Build.MANUFACTURER).append(" / ").append(android.os.Build.MODEL).append(" / ").append(android.os.Build.HARDWARE).append("\n");
        b.append("Android: ").append(android.os.Build.VERSION.RELEASE).append("  Ürün: ").append(android.os.Build.PRODUCT).append("\n\nÜretici uygulamaları:\n");
        try {
            for (android.content.pm.ApplicationInfo a : getPackageManager().getInstalledApplications(0)) {
                String n = a.packageName;
                if (n.startsWith("com.android.") || n.startsWith("com.google.") || n.startsWith("android") || n.startsWith("com.jetta.")) continue;
                if ((a.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0) b.append("  ").append(n).append("\n");
            }
        } catch (Throwable e) { b.append("okunamadı\n"); }
        show(b.toString());
    }

    // ----- orijinal (sistem) uygulamaları USB belleğe kopyala -----

    private void pickUsb() {
        show("USB belleği ekrana tak. Açılan pencerede soldaki menüden USB belleği seç, sonra altta \"Bu klasörü kullan\" / \"İzin ver\"e bas.");
        try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), PICK_USB); }
        catch (Throwable e) { show("Klasör seçme penceresi bu ekranda açılamadı."); }
    }

    private void copySystemApps(final android.net.Uri tree) {
        new Thread(new Runnable() { @Override public void run() {
            StringBuilder log = new StringBuilder("ORİJİNAL UYGULAMALAR KOPYALANIYOR\n");
            int ok = 0, fail = 0;
            long bytes = 0;
            try {
                android.content.ContentResolver cr = getContentResolver();
                android.net.Uri root = android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, android.provider.DocumentsContract.getTreeDocumentId(tree));
                android.net.Uri dir = android.provider.DocumentsContract.createDocument(cr, root, android.provider.DocumentsContract.Document.MIME_TYPE_DIR, "jetta-orijinal");
                if (dir == null) dir = root;
                StringBuilder list = new StringBuilder();
                java.util.List<android.content.pm.ApplicationInfo> apps = getPackageManager().getInstalledApplications(0);
                int i = 0;
                for (android.content.pm.ApplicationInfo a : apps) {
                    i++;
                    String n = a.packageName;
                    list.append(n).append(" ").append((a.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 ? "sistem " : "").append(a.sourceDir).append("\n");
                    if ((a.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0) continue;
                    if (n.startsWith("com.google.") || n.equals("android") || n.startsWith("com.android.providers.") || n.startsWith("com.android.inputmethod")) continue;
                    java.io.File src = new java.io.File(a.sourceDir);
                    if (!src.canRead()) { fail++; continue; }
                    show("Kopyalanıyor " + i + "/" + apps.size() + "\n" + n);
                    try {
                        android.net.Uri f = android.provider.DocumentsContract.createDocument(cr, dir, "application/octet-stream", n + ".apk");
                        try (java.io.InputStream in = new java.io.FileInputStream(src); java.io.OutputStream out = cr.openOutputStream(f)) {
                            byte[] buf = new byte[262144]; int r;
                            while ((r = in.read(buf)) > 0) { out.write(buf, 0, r); bytes += r; }
                        }
                        ok++;
                    } catch (Throwable e) { fail++; }
                }
                // ekran bilgisi + tüm paket listesi
                StringBuilder info = new StringBuilder();
                info.append("model=").append(android.os.Build.MANUFACTURER).append(" / ").append(android.os.Build.MODEL).append(" / ").append(android.os.Build.HARDWARE)
                        .append("\nandroid=").append(android.os.Build.VERSION.RELEASE).append(" sdk=").append(android.os.Build.VERSION.SDK_INT)
                        .append("\nproduct=").append(android.os.Build.PRODUCT).append(" display=").append(android.os.Build.DISPLAY)
                        .append("\nfingerprint=").append(android.os.Build.FINGERPRINT).append("\n\n").append(list)
                        .append("\n--- getprop ---\n").append(exec("getprop"));
                android.net.Uri inf = android.provider.DocumentsContract.createDocument(cr, dir, "text/plain", "ekran-bilgisi.txt");
                try (java.io.OutputStream out = cr.openOutputStream(inf)) { out.write(info.toString().getBytes("UTF-8")); }
                log.append("Bitti. Kopyalanan: ").append(ok).append(" uygulama (").append(bytes / 1048576).append(" MB)");
                if (fail > 0) log.append(", okunamayan: ").append(fail);
                log.append("\n\nUSB bellekte \"jetta-orijinal\" klasörü oluştu. Belleği Mac'e tak, bu klasörü Mac'in İndirilenler klasörüne kopyala ve bana haber ver.");
            } catch (Throwable e) {
                log.append("Olmadı: ").append(e.getMessage()).append("\nKopyalanan: ").append(ok);
            }
            show(log.toString());
        } }).start();
    }
}
