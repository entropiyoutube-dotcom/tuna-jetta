package com.jetta.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/** Ayarlar, tuş eşlemeleri, Yolculuk kayıtları ve duvar kağıdı tek bir .json dosyasına. */
final class Backup {
    private Backup() {}

    static final String[] FILES = {"main", "apps", "keys", "trip"};

    static void write(Context c, Uri u) throws Exception {
        JSONObject root = new JSONObject();
        root.put("app", "jetta");
        root.put("v", 1);
        for (String f : FILES) {
            JSONObject o = new JSONObject();
            for (Map.Entry<String, ?> e : c.getSharedPreferences(f, Context.MODE_PRIVATE).getAll().entrySet()) {
                Object v = e.getValue();
                JSONArray t = new JSONArray();
                if (v instanceof Boolean) t.put("b").put(v);
                else if (v instanceof Integer) t.put("i").put(v);
                else if (v instanceof Long) t.put("l").put(v);
                else if (v instanceof Float) t.put("f").put(((Float) v).doubleValue());
                else if (v instanceof String) t.put("s").put(v);
                else if (v instanceof Set) { JSONArray a = new JSONArray(); for (Object x : (Set<?>) v) a.put(String.valueOf(x)); t.put("set").put(a); }
                else continue;
                o.put(e.getKey(), t);
            }
            root.put(f, o);
        }
        File w = new File(c.getFilesDir(), "wallpaper.img");
        if (w.exists() && w.length() < 12 * 1024 * 1024) root.put("wallpaper", Base64.encodeToString(read(new FileInputStream(w)), Base64.NO_WRAP));
        try (OutputStream out = c.getContentResolver().openOutputStream(u)) {
            out.write(root.toString().getBytes("UTF-8"));
        }
    }

    static void restore(Context c, Uri u) throws Exception {
        JSONObject root;
        try (InputStream in = c.getContentResolver().openInputStream(u)) {
            root = new JSONObject(new String(read(in), "UTF-8"));
        }
        if (!"jetta".equals(root.optString("app"))) throw new Exception("Bu dosya bir Jetta yedeği değil");
        for (String f : FILES) {
            JSONObject o = root.optJSONObject(f);
            if (o == null) continue;
            SharedPreferences.Editor ed = c.getSharedPreferences(f, Context.MODE_PRIVATE).edit().clear();
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                JSONArray t = o.getJSONArray(k);
                String ty = t.getString(0);
                if ("b".equals(ty)) ed.putBoolean(k, t.getBoolean(1));
                else if ("i".equals(ty)) ed.putInt(k, t.getInt(1));
                else if ("l".equals(ty)) ed.putLong(k, t.getLong(1));
                else if ("f".equals(ty)) ed.putFloat(k, (float) t.getDouble(1));
                else if ("s".equals(ty)) ed.putString(k, t.getString(1));
                else if ("set".equals(ty)) {
                    JSONArray a = t.getJSONArray(1);
                    java.util.HashSet<String> s = new java.util.HashSet<>();
                    for (int i = 0; i < a.length(); i++) s.add(a.getString(i));
                    ed.putStringSet(k, s);
                }
            }
            ed.commit(); // geri yüklemeden hemen sonra okunuyor, bilerek senkron
        }
        String wp = root.optString("wallpaper", "");
        if (!wp.isEmpty()) {
            try (FileOutputStream out = new FileOutputStream(new File(c.getFilesDir(), "wallpaper.img"))) {
                out.write(Base64.decode(wp, Base64.NO_WRAP));
            }
        }
        TripStore.reload(c);
    }

    private static byte[] read(InputStream in) throws Exception {
        try (InputStream i = in) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            int n;
            while ((n = i.read(buf)) > 0) b.write(buf, 0, n);
            return b.toByteArray();
        }
    }
}
