package com.jetta.launcher;

import android.bluetooth.BluetoothAdapter;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.media.audiofx.AudioEffect;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.view.KeyEvent;

/** Ana ekranın, hızlı ayarların, direksiyon tuşlarının ve servisin ortak kullandığı işler. */
final class Actions {
    private Actions() {}

    static boolean start(Context c, Intent i) {
        if (i == null) return false;
        try {
            c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Throwable e) { return false; }
    }

    // ---------- asistan / ekolayzer ----------

    static void assistant(Context c) {
        if (start(c, new Intent(Intent.ACTION_VOICE_COMMAND))) return;
        if (start(c, new Intent("android.intent.action.ASSIST"))) return;
        if (start(c, new Intent(RecognizerIntent.ACTION_WEB_SEARCH))) return;
        if (start(c, c.getPackageManager().getLaunchIntentForPackage("com.google.android.googlequicksearchbox"))) return;
        Ui.toast(c, "Sesli asistan bulunamadı (Google uygulaması yüklü değil)");
    }

    static void equalizer(Context c) {
        Intent saved = AppResolver.savedPackage(c, "eq") != null ? AppResolver.intentFor(c, "eq", false) : null;
        if (start(c, saved)) return;
        Intent fx = new Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
                .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
                .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC);
        if (c.getPackageManager().resolveActivity(fx, 0) != null && start(c, fx)) return;
        if (start(c, AppResolver.intentFor(c, "eq", false))) return;
        if (start(c, new Intent(Settings.ACTION_SOUND_SETTINGS))) return;
        Ui.toast(c, "Ekolayzer bulunamadı");
    }

    // ---------- navigasyon ----------

    static String address(Context c, String which) { return Ui.prefs(c).getString("addr_" + which, ""); }

    /** "home" ya da "work". Adres yoksa false döner (çağıran ayar sorar). */
    static boolean navigate(Context c, String which) {
        String a = address(c, which).trim();
        if (a.isEmpty()) return false;
        String mapsPkg = AppResolver.savedPackage(c, "maps");
        String q = Uri.encode(a);
        if (mapsPkg != null && mapsPkg.contains("yandex")) {
            Intent y = new Intent(Intent.ACTION_VIEW, Uri.parse("yandexnavi://map_search?text=" + q)).setPackage(mapsPkg);
            if (start(c, y)) return true;
        }
        Intent g = new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + q));
        if (mapsPkg != null) g.setPackage(mapsPkg);
        if (c.getPackageManager().resolveActivity(g, 0) != null && start(c, g)) return true;
        Intent geo = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + q));
        if (mapsPkg != null && c.getPackageManager().resolveActivity(new Intent(geo).setPackage(mapsPkg), 0) != null) geo.setPackage(mapsPkg);
        if (start(c, geo)) return true;
        Ui.toast(c, "Harita uygulaması rotayı açamadı");
        return true;
    }

    // ---------- CarPlay ----------

    static boolean openCarPlay(Context c) {
        Intent i = AppResolver.intentFor(c, "mirror", false);
        if (i != null && start(c, i)) return true;
        Ui.toast(c, "CarPlay uygulaması bulunamadı (AutoKit/ZLink yükle ya da Ayarlar'dan seç)");
        return false;
    }

    // ---------- ekran / parlaklık ----------

    static void screenOff(Context c) {
        start(c, new Intent(c, BlackActivity.class));
    }

    static boolean canWriteSettings(Context c) {
        return Build.VERSION.SDK_INT < 23 || Settings.System.canWrite(c);
    }

    static void askWriteSettings(Context c) {
        if (Build.VERSION.SDK_INT >= 23) {
            if (!start(c, new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + c.getPackageName()))))
                start(c, new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS));
        }
    }

    /** 0..1 */
    static float brightness(Context c) {
        try { return Settings.System.getInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS) / 255f; }
        catch (Throwable e) { return 0.6f; }
    }

    static boolean setBrightness(Context c, float f) {
        if (!canWriteSettings(c)) return false;
        try {
            Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, Math.max(5, Math.min(255, Math.round(f * 255))));
            return true;
        } catch (Throwable e) { return false; }
    }

    // ---------- bağlantılar ----------

    @SuppressWarnings("deprecation")
    static boolean wifiOn(Context c) {
        try { return ((WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE)).isWifiEnabled(); }
        catch (Throwable e) { return false; }
    }

    @SuppressWarnings("deprecation")
    static boolean wifiConnected(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo n = cm.getNetworkInfo(ConnectivityManager.TYPE_WIFI);
            return n != null && n.isConnected();
        } catch (Throwable e) { return false; }
    }

    @SuppressWarnings("deprecation")
    static void toggleWifi(Context c) {
        try {
            WifiManager w = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (!w.setWifiEnabled(!w.isWifiEnabled())) start(c, new Intent(Settings.ACTION_WIFI_SETTINGS));
        } catch (Throwable e) { start(c, new Intent(Settings.ACTION_WIFI_SETTINGS)); }
    }

    static boolean btOn() {
        try { BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter(); return a != null && a.isEnabled(); }
        catch (Throwable e) { return false; }
    }

    /** Telefon (ses ya da arama profili) bağlı mı? Ekran kendi BT modülünü kullanıyorsa görünmeyebilir. */
    static boolean btConnected() {
        try {
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            if (a == null || !a.isEnabled()) return false;
            return a.getProfileConnectionState(android.bluetooth.BluetoothProfile.A2DP) == android.bluetooth.BluetoothProfile.STATE_CONNECTED
                    || a.getProfileConnectionState(android.bluetooth.BluetoothProfile.HEADSET) == android.bluetooth.BluetoothProfile.STATE_CONNECTED;
        } catch (Throwable e) { return false; }
    }

    static void toggleBt(Context c) {
        try {
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            if (a == null) { start(c, new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); return; }
            boolean ok = a.isEnabled() ? a.disable() : a.enable();
            if (!ok) start(c, new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        } catch (Throwable e) { start(c, new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); }
    }

    static void hotspot(Context c) {
        Intent t = new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName("com.android.settings", "com.android.settings.TetherSettings"));
        if (start(c, t)) return;
        if (start(c, new Intent(Settings.ACTION_WIRELESS_SETTINGS))) return;
        start(c, new Intent(Settings.ACTION_SETTINGS));
    }

    // ---------- ses ----------

    static void setVolumePct(Context c, int pct) {
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(max * pct / 100f), 0);
        } catch (Throwable ignored) {}
    }

    static void mediaKey(Context c, int code) {
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        } catch (Throwable ignored) {}
    }

    static void home(Context c) {
        start(c, new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }

    // ---------- direksiyon tuşu işleri ----------

    static final String[] KEY_ACTIONS = {"carplay", "home", "maps", "assistant", "playpause", "next", "screenoff", "back", "music"};

    static String keyActionTitle(String a) {
        switch (a) {
            case "carplay": return "CarPlay'i aç";
            case "home": return "Ana ekran";
            case "maps": return "Harita";
            case "assistant": return "Sesli asistan";
            case "playpause": return "Oynat / duraklat";
            case "next": return "Sonraki şarkı";
            case "screenoff": return "Ekranı kapat";
            case "back": return "Geri";
            default: return "Müzik uygulaması";
        }
    }

    static void runKeyAction(Context c, String a) {
        switch (a) {
            case "carplay": openCarPlay(c); break;
            case "home": home(c); break;
            case "maps": start(c, AppResolver.intentFor(c, "maps", true)); break;
            case "assistant": assistant(c); break;
            case "playpause": mediaKey(c, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); break;
            case "next": mediaKey(c, KeyEvent.KEYCODE_MEDIA_NEXT); break;
            case "screenoff": screenOff(c); break;
            case "back": if (!KeyService.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)) Ui.toast(c, "Geri için Jetta tuşlar iznini aç"); break;
            default: start(c, AppResolver.intentFor(c, "music", true));
        }
    }

    static android.content.SharedPreferences keyMap(Context c) {
        return c.getSharedPreferences("keys", Context.MODE_PRIVATE);
    }

    /** Öğretilmiş bir tuşsa işi yapar ve true döner. */
    static boolean handleKey(Context c, int keyCode) {
        String a = keyMap(c).getString(String.valueOf(keyCode), null);
        if (a == null) return false;
        runKeyAction(c, a);
        return true;
    }
}
