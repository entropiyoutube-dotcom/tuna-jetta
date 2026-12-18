package com.jetta.launcher;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Yeni sürüm var mı? İndirme sayfasındaki surum.txt'ye bakar (1. satır sürüm kodu, 2. satır sürüm adı).
 * En fazla 6 saatte bir kontrol eder. İnternet yoksa sessizce vazgeçer.
 */
final class Updater {
    private Updater() {}

    static final String PAGE = "https://tuna.vodsdownload.com/";
    private static final String URL_TXT = PAGE + "surum.txt";

    interface Result { void onResult(int code, String name); }

    static int myCode(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode; } catch (Throwable e) { return 0; }
    }

    /** Daha önce bulunan yeni sürüm (internet olmasa da ana ekranda gösterilir). */
    static String pendingName(Context c) {
        int code = Ui.prefs(c).getInt("upd_code", 0);
        return code > myCode(c) ? Ui.prefs(c).getString("upd_name", "") : null;
    }

    static void check(final Context ctx, boolean force, final Result r) {
        final Context c = ctx.getApplicationContext();
        long last = Ui.prefs(c).getLong("upd_last", 0);
        if (!force && System.currentTimeMillis() - last < 6 * 3600_000L) { deliver(c, r); return; }
        new Thread(new Runnable() {
            @Override public void run() {
                int code = -1; String name = "";
                HttpURLConnection h = null;
                try {
                    h = (HttpURLConnection) new URL(URL_TXT + "?t=" + System.currentTimeMillis()).openConnection();
                    h.setConnectTimeout(8000);
                    h.setReadTimeout(8000);
                    BufferedReader br = new BufferedReader(new InputStreamReader(h.getInputStream(), "UTF-8"));
                    code = Integer.parseInt(br.readLine().trim());
                    String n = br.readLine();
                    name = n == null ? "" : n.trim();
                    br.close();
                } catch (Throwable ignored) {
                } finally { if (h != null) h.disconnect(); }
                if (code > 0) Ui.prefs(c).edit().putInt("upd_code", code).putString("upd_name", name)
                        .putLong("upd_last", System.currentTimeMillis()).apply();
                final int fc = code;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override public void run() {
                        if (fc < 0 && r != null) { r.onResult(-1, ""); return; }
                        deliver(c, r);
                    }
                });
            }
        }).start();
    }

    private static void deliver(Context c, Result r) {
        if (r == null) return;
        r.onResult(Ui.prefs(c).getInt("upd_code", 0), Ui.prefs(c).getString("upd_name", ""));
    }
}
