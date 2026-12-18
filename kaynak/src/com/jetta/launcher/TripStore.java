package com.jetta.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * GPS'ten yolculuk istatistikleri: bugünkü km (00:00'da sıfırlanır), sürüş süresi,
 * bugünkü en yüksek hız, rekor, toplam km ve son 7 gün.
 */
final class TripStore {
    private static TripStore inst;
    static synchronized TripStore get(Context c) {
        if (inst == null) inst = new TripStore(c.getApplicationContext());
        return inst;
    }

    /** Yedek geri yüklenince bellekteki eski değerler yazılmasın diye. */
    static synchronized void reload(Context c) { inst = null; }

    private static final float MAX_KMH = 260f;    // bunun üstü GPS hatası sayılır
    private static final float MOVING_KMH = 3f;   // bunun altında "duruyor"
    private static final float MAX_ACC_M = 35f;   // bundan kötü konumlar atlanır

    private final SharedPreferences p;
    private String day;
    private double todayM, totalM;
    private long todaySec, totalSince, lastSave;
    private float todayMax, recordMax, speedKmh;
    private String history; // "yyyyMMdd=metre;..." en eski önce
    private Location prev;
    private final long[] fixTimes = new long[20];
    private int fixN;
    long lastFixAt;
    float lastAccuracy = -1;

    private TripStore(Context c) {
        p = c.getSharedPreferences("trip", Context.MODE_PRIVATE);
        day = p.getString("day", today());
        todayM = Double.longBitsToDouble(p.getLong("todayM", Double.doubleToLongBits(0)));
        totalM = Double.longBitsToDouble(p.getLong("totalM", Double.doubleToLongBits(0)));
        todaySec = p.getLong("todaySec", 0);
        todayMax = p.getFloat("todayMax", 0);
        recordMax = p.getFloat("recordMax", 0);
        totalSince = p.getLong("totalSince", System.currentTimeMillis());
        history = p.getString("history", "");
        rollover();
    }

    private static String today() { return new SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(new Date()); }

    private synchronized void rollover() {
        String t = today();
        if (t.equals(day)) return;
        history = trimHistory(history + (history.isEmpty() ? "" : ";") + day + "=" + Math.round(todayM));
        day = t;
        todayM = 0; todaySec = 0; todayMax = 0;
        save(true);
    }

    private static String trimHistory(String h) {
        String[] parts = h.split(";");
        StringBuilder sb = new StringBuilder();
        for (int i = Math.max(0, parts.length - 6); i < parts.length; i++) {
            if (parts[i].isEmpty()) continue;
            if (sb.length() > 0) sb.append(';');
            sb.append(parts[i]);
        }
        return sb.toString();
    }

    synchronized void onLocation(Location l) {
        long now = System.currentTimeMillis();
        fixTimes[fixN % fixTimes.length] = now;
        fixN++;
        lastFixAt = now;
        lastAccuracy = l.hasAccuracy() ? l.getAccuracy() : -1;
        rollover();
        if (l.hasAccuracy() && l.getAccuracy() > MAX_ACC_M) { speedKmh = 0; prev = null; return; }
        float v = -1;
        if (l.hasSpeed()) v = l.getSpeed() * 3.6f;
        if (prev != null) {
            double dt = (l.getTime() - prev.getTime()) / 1000.0;
            if (dt > 0 && dt < 10) {
                float d = l.distanceTo(prev);
                float implied = (float) (d / dt * 3.6);
                if (v < 0) v = implied;
                if (implied < MAX_KMH && v >= MOVING_KMH) {
                    todayM += d; totalM += d;
                    todaySec += Math.round(dt);
                }
            }
        }
        speedKmh = Math.max(0, v);
        if (speedKmh < MAX_KMH && (!l.hasAccuracy() || l.getAccuracy() < 20)) {
            if (speedKmh > todayMax) todayMax = speedKmh;
            if (speedKmh > recordMax) recordMax = speedKmh;
        }
        prev = l;
        save(false);
    }

    private void save(boolean force) {
        long now = System.currentTimeMillis();
        if (!force && now - lastSave < 15000) return;
        lastSave = now;
        p.edit().putString("day", day)
                .putLong("todayM", Double.doubleToLongBits(todayM))
                .putLong("totalM", Double.doubleToLongBits(totalM))
                .putLong("todaySec", todaySec).putFloat("todayMax", todayMax)
                .putFloat("recordMax", recordMax).putLong("totalSince", totalSince)
                .putString("history", history).apply();
    }

    synchronized void flush() { save(true); }

    synchronized void reset() {
        todayM = 0; totalM = 0; todaySec = 0; todayMax = 0; recordMax = 0;
        history = ""; totalSince = System.currentTimeMillis(); prev = null;
        save(true);
    }

    synchronized double todayKm() { rollover(); return todayM / 1000.0; }
    synchronized double totalKm() { return totalM / 1000.0; }
    synchronized long todaySeconds() { rollover(); return todaySec; }
    synchronized float todayMaxKmh() { rollover(); return todayMax; }
    synchronized float recordKmh() { return recordMax; }
    synchronized long totalSinceMs() { return totalSince; }
    synchronized float speedNow() { return System.currentTimeMillis() - lastFixAt > 4000 ? 0 : speedKmh; }

    synchronized double avgKmh() {
        return todaySec > 30 ? (todayM / 1000.0) / (todaySec / 3600.0) : 0;
    }

    /** GPS saniyede kaç ölçüm veriyor (son ölçümlere göre). */
    synchronized float fixRateHz() {
        int n = Math.min(fixN, fixTimes.length);
        if (n < 3) return 0;
        long newest = fixTimes[(fixN - 1) % fixTimes.length];
        long oldest = fixTimes[(fixN - n) % fixTimes.length];
        if (System.currentTimeMillis() - newest > 5000 || newest == oldest) return 0;
        return (n - 1) * 1000f / (newest - oldest);
    }

    /** Son 7 gün, en eski önce; son eleman bugün. km cinsinden. */
    synchronized List<double[]> last7() {
        rollover();
        Calendar c = Calendar.getInstance();
        SimpleDateFormat f = new SimpleDateFormat("yyyyMMdd", Locale.ROOT);
        List<double[]> out = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            Calendar d = (Calendar) c.clone();
            d.add(Calendar.DAY_OF_YEAR, -i);
            String key = f.format(d.getTime());
            double km = 0;
            if (i == 0) km = todayM / 1000.0;
            else for (String part : history.split(";")) {
                int eq = part.indexOf('=');
                if (eq > 0 && part.substring(0, eq).equals(key)) {
                    try { km = Long.parseLong(part.substring(eq + 1)) / 1000.0; } catch (Throwable ignored) {}
                }
            }
            out.add(new double[]{km, d.get(Calendar.DAY_OF_WEEK)});
        }
        return out;
    }
}
