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

    /** MediaSession açmayan müzik uygulamaları (çoğu ekranın kendi BT müzik uygulaması) için bildirimden okunan şarkı. */
    static final class Song {
        String key, pkg, title = "", artist = "";
        android.graphics.Bitmap art;
        PendingIntent prev, play, next, open;
        boolean playing = true;
    }

    interface SongListener { void onSong(Song s); }
    private static Song song;
    private static SongListener songListener;
    static Song song() { return song; }
    static void setSongListener(SongListener l) { songListener = l; }

    private static boolean looksLikeMusic(String pkg, Notification n, String cat, List<String> acts) {
        if (Notification.CATEGORY_TRANSPORT.equals(cat)) return true;
        if (n.extras != null && n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return true;
        String p = pkg.toLowerCase(Locale.ROOT);
        boolean musicApp = has(p, "music", "btmusic", "bt.music", "a2dp", "bluetooth", "media", "player", "audio", "fyt", "syu", "microntek", "radio");
        String a = acts.toString().toLowerCase(new Locale("tr"));
        boolean transport = has(a, "play", "pause", "next", "prev", "oynat", "duraklat", "sonraki", "önceki", "播放", "暂停");
        return musicApp && (transport || n.actions == null || n.actions.length == 0) && !has(p, "dialer", "incall", "telecom");
    }

    private void handleSong(StatusBarNotification s, Notification n, String title, String text, String cat, List<String> acts) {
        if (!looksLikeMusic(s.getPackageName(), n, cat, acts) || (title.isEmpty() && text.isEmpty())) return;
        Song g = new Song();
        g.key = s.getKey(); g.pkg = s.getPackageName();
        g.title = title.isEmpty() ? text : title;
        g.artist = title.isEmpty() ? "" : text;
        g.open = n.contentIntent;
        try { g.art = (android.graphics.Bitmap) n.extras.getParcelable(Notification.EXTRA_LARGE_ICON); } catch (Throwable ignored) {}
        if (n.actions != null) for (Notification.Action a : n.actions) {
            String t = str(a.title).toLowerCase(new Locale("tr"));
            if (has(t, "prev", "önceki", "上一")) g.prev = a.actionIntent;
            else if (has(t, "next", "sonraki", "下一")) g.next = a.actionIntent;
            else if (has(t, "pause", "duraklat", "暂停")) { g.play = a.actionIntent; g.playing = true; }
            else if (has(t, "play", "oynat", "播放")) { g.play = a.actionIntent; g.playing = false; }
        }
        song = g;
        if (songListener != null) try { songListener.onSong(g); } catch (Throwable ignored) {}
    }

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
        if (song != null && s.getKey().equals(song.key)) {
            song = null;
            if (songListener != null) try { songListener.onSong(null); } catch (Throwable ignored) {}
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

        if (!looksLikeCall(s.getPackageName(), cat, title, text, actNames)) { handleSong(s, n, title, text, cat, actNames); return; }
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
