package com.jetta.launcher;

import android.app.Notification;
import android.app.PendingIntent;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Bildirim erişimi. İki işi var: çalan müziği okumak (MediaSession için izin kapısı) ve
 * ekranın telefon uygulamasının arama bildirimini yakalayıp ana sayfadaki arama kartına vermek.
 * Son bildirimler Araçlar > "Arama bildirimi testi" için kayıt altında tutulur.
 */
public class MediaListener extends NotificationListenerService {

    /** Arama kartının okuduğu durum. */
    static final class Call {
        String key, pkg, name = "", number = "";
        boolean incoming;
        long since;
        PendingIntent answer, decline, hangup, hold, open;
    }

    interface CallListener { void onCall(Call c); }

    private static Call current;
    private static CallListener listener;
    private static final List<String> log = new ArrayList<>();
    private static MediaListener instance;

    static Call current() { return current; }
    static void setListener(CallListener l) { listener = l; }
    static boolean connected() { return instance != null; }

    static synchronized String log() {
        if (log.isEmpty()) return "Henüz bildirim gelmedi. Kendini arat, sonra bu testi tekrar aç.";
        StringBuilder b = new StringBuilder();
        for (int i = log.size() - 1; i >= 0; i--) b.append(log.get(i)).append("\n");
        return b.toString();
    }

    @Override public void onListenerConnected() {
        instance = this;
        try {
            for (StatusBarNotification s : getActiveNotifications()) handle(s, false);
        } catch (Throwable ignored) {}
    }

    @Override public void onListenerDisconnected() { instance = null; }

    @Override public void onNotificationPosted(StatusBarNotification s) { handle(s, true); }

    @Override public void onNotificationRemoved(StatusBarNotification s) {
        if (current != null && s.getKey().equals(current.key)) {
            current = null;
            fire();
        }
    }

    private void handle(StatusBarNotification s, boolean record) {
        if (s == null || getPackageName().equals(s.getPackageName())) return;
        Notification n = s.getNotification();
        if (n == null) return;
        Bundle ex = n.extras;
        String title = ex == null ? "" : str(ex.getCharSequence(Notification.EXTRA_TITLE));
        String text = ex == null ? "" : str(ex.getCharSequence(Notification.EXTRA_TEXT));
        String cat = n.category == null ? "" : n.category;
        List<String> actNames = new ArrayList<>();
        if (n.actions != null) for (Notification.Action a : n.actions) actNames.add(str(a.title));

        if (record) {
            synchronized (MediaListener.class) {
                log.add(new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date()) + "  " + s.getPackageName()
                        + "\n   kategori: " + (cat.isEmpty() ? "-" : cat) + "   başlık: " + title
                        + "\n   metin: " + text + "\n   düğmeler: " + (actNames.isEmpty() ? "-" : actNames.toString()));
                while (log.size() > 25) log.remove(0);
            }
        }

        if (!looksLikeCall(s.getPackageName(), cat, title, text, actNames)) return;
        Call c = new Call();
        c.key = s.getKey();
        c.pkg = s.getPackageName();
        c.open = n.contentIntent;
        String low = (title + " " + text).toLowerCase(new Locale("tr"));
        boolean hasAnswer = false;
        if (n.actions != null) for (Notification.Action a : n.actions) {
            String t = str(a.title).toLowerCase(new Locale("tr"));
            if (has(t, "cevap", "yanıt", "answer", "accept", "kabul", "接听")) { c.answer = a.actionIntent; hasAnswer = true; }
            else if (has(t, "reddet", "decline", "reject", "ignore", "挂断", "拒")) c.decline = a.actionIntent;
            else if (has(t, "kapat", "bitir", "sonlandır", "hang", "end", "挂")) c.hangup = a.actionIntent;
            else if (has(t, "beklet", "hold")) c.hold = a.actionIntent;
        }
        c.incoming = hasAnswer || has(low, "gelen", "incoming", "arıyor", "çalıyor", "ringing", "来电");
        if (!c.incoming && c.hangup == null && c.decline != null) c.hangup = c.decline;
        c.name = title.isEmpty() ? text : title;
        c.number = title.isEmpty() ? "" : text;
        if (current != null && current.key.equals(c.key) && current.incoming == c.incoming) c.since = current.since;
        else c.since = System.currentTimeMillis();
        current = c;
        fire();
    }

    private static boolean looksLikeCall(String pkg, String cat, String title, String text, List<String> acts) {
        if (Notification.CATEGORY_CALL.equals(cat)) return true;
        String p = pkg.toLowerCase(Locale.ROOT);
        String all = (title + " " + text + " " + acts).toLowerCase(new Locale("tr"));
        boolean phoneApp = has(p, "dialer", "incallui", "telecom", "bluetooth", "btphone", "bt.phone", "phone", "fyt.bt", "syu");
        boolean callWords = has(all, "gelen arama", "arama", "görüşme", "incoming call", "calling", "ongoing call", "arıyor", "cevapla", "answer", "hang up", "来电", "通话");
        return phoneApp && callWords;
    }

    private static boolean has(String s, String... w) {
        for (String x : w) if (s.contains(x)) return true;
        return false;
    }

    private static String str(CharSequence c) { return c == null ? "" : c.toString(); }

    private static void fire() {
        if (listener != null) {
            try { listener.onCall(current); } catch (Throwable ignored) {}
        }
    }

    /** Kartın düğmeleri. Bildirimde düğme yoksa telefon uygulamasını açar. */
    static boolean send(PendingIntent p) {
        if (p == null) return false;
        try { p.send(); return true; } catch (Throwable e) { return false; }
    }
}
