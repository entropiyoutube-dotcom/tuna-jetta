package com.jetta.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.provider.MediaStore;
import android.provider.Settings;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Tuş -> uygulama eşlemesi. Önce kullanıcının seçtiği uygulama, yoksa ad/paket adında
 * anahtar kelime arar, o da yoksa Android'in genel niyetlerini dener.
 */
final class AppResolver {
    private AppResolver() {}

    static final String[] KEYS = {"maps", "music", "phone", "radio", "mirror", "camera", "video", "trip", "settings"};

    private static String[] words(String key) {
        switch (key) {
            case "maps": return new String[]{"com.google.android.apps.maps", "yandex.navi", "waze", "navi", "harita", "maps", "igo", "sygic"};
            case "eq": return new String[]{"equalizer", "ekolayzer", "eq", "dsp", "soundeffect", "audioeffect", "sound"};
            case "music": return new String[]{"music", "müzik", "muzik", "spotify", "audio", "player.music"};
            case "phone": return new String[]{"bluetooth", "btphone", "bt.phone", ".bt", "telefon", "phone", "dialer"};
            case "radio": return new String[]{"radio", "radyo", "fm"};
            case "mirror": return new String[]{"zlink", "autokit", "carlink", "tlink", "easyconn", "carplay", "phonelink", "mirror", "androidauto"};
            case "camera": return new String[]{"avin", "backcar", "reverse", "rear", "kamera", "camera", "dvr", "aux"};
            case "video": return new String[]{"video", "movie", "mxtech", "vlc", "player"};
            case "files": return new String[]{"documentsui", "filemanager", "file", "dosya", "explorer", "zhanghai.android.files"};
            default: return new String[0];
        }
    }

    static String title(String key) {
        switch (key) {
            case "maps": return "Harita";
            case "music": return "Müzik";
            case "phone": return "Telefon";
            case "radio": return "Radyo";
            case "mirror": return "CarPlay";
            case "camera": return "Geri Görüş";
            case "video": return "Video";
            case "files": return "Dosyalar";
            case "trip": return "Yolculuk";
            case "eq": return "Ekolayzer";
            default: return "Ayarlar";
        }
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("apps", Context.MODE_PRIVATE); }

    static List<ResolveInfo> launchables(Context c) {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> l = c.getPackageManager().queryIntentActivities(i, 0);
        List<ResolveInfo> out = new ArrayList<>();
        for (ResolveInfo r : l) if (!r.activityInfo.packageName.equals(c.getPackageName())) out.add(r);
        return out;
    }

    private static Intent byKeyword(Context c, String key) {
        PackageManager pm = c.getPackageManager();
        List<ResolveInfo> apps = launchables(c);
        for (String w : words(key)) {
            String lw = w.toLowerCase(Locale.ROOT);
            for (ResolveInfo r : apps) {
                String pkg = r.activityInfo.packageName.toLowerCase(Locale.ROOT);
                String name = String.valueOf(r.loadLabel(pm)).toLowerCase(new Locale("tr"));
                if (pkg.contains(lw) || name.contains(lw)) return launchIntent(r);
            }
        }
        return null;
    }

    private static Intent launchIntent(ResolveInfo r) {
        return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(new ComponentName(r.activityInfo.packageName, r.activityInfo.name))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
    }

    private static Intent generic(String key) {
        switch (key) {
            case "maps": return new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="));
            case "music": return Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC);
            case "phone": return new Intent(Intent.ACTION_DIAL);
            case "settings": return new Intent(Settings.ACTION_SETTINGS);
            case "camera": return new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
            default: return null;
        }
    }

    /** Bu tuş için açılacak uygulama (servisten de çağrılabilir). Bulamazsa null. */
    static Intent intentFor(Context a, String key, boolean withGeneric) {
        Intent i = null;
        String saved = prefs(a).getString(key, null);
        if (saved != null) {
            ComponentName cn = ComponentName.unflattenFromString(saved);
            if (cn != null) {
                i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                if (a.getPackageManager().resolveActivity(i, 0) == null) i = null;
            }
        }
        if (i == null && !"settings".equals(key)) i = byKeyword(a, key);
        if (i == null && withGeneric) i = generic(key);
        return i;
    }

    static String savedPackage(Context a, String key) {
        String saved = prefs(a).getString(key, null);
        ComponentName cn = saved == null ? null : ComponentName.unflattenFromString(saved);
        return cn == null ? null : cn.getPackageName();
    }

    static void save(Context a, String key, ComponentName cn) {
        prefs(a).edit().putString(key, cn.flattenToString()).apply();
    }

    /** Tuşa basılınca. Hiçbir şey bulunamazsa seçme penceresini açar. */
    static void launch(Activity a, String key) {
        Intent i = intentFor(a, key, true);
        if (i != null) {
            try { a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; } catch (Throwable ignored) {}
        }
        Toast.makeText(a, title(key) + " için uygulama bulunamadı, birini seç", Toast.LENGTH_SHORT).show();
        pick(a, key);
    }

    /** Basılı tutunca: listeden istediği uygulamayı bu tuşa atar. */
    static void pick(final Activity a, final String key) {
        final PackageManager pm = a.getPackageManager();
        final List<ResolveInfo> apps = launchables(a);
        final Collator col = Collator.getInstance(new Locale("tr"));
        Collections.sort(apps, new Comparator<ResolveInfo>() {
            @Override public int compare(ResolveInfo x, ResolveInfo y) {
                return col.compare(String.valueOf(x.loadLabel(pm)), String.valueOf(y.loadLabel(pm)));
            }
        });
        final String[] names = new String[apps.size() + 1];
        names[0] = "Otomatik bul (varsayılan)";
        for (int k = 0; k < apps.size(); k++) names[k + 1] = String.valueOf(apps.get(k).loadLabel(pm));
        new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(title(key) + " tuşu hangi uygulamayı açsın?")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        SharedPreferences.Editor e = prefs(a).edit();
                        if (w == 0) e.remove(key);
                        else {
                            ResolveInfo r = apps.get(w - 1);
                            e.putString(key, new ComponentName(r.activityInfo.packageName, r.activityInfo.name).flattenToString());
                        }
                        e.apply();
                        Toast.makeText(a, "Kaydedildi", Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }
}
