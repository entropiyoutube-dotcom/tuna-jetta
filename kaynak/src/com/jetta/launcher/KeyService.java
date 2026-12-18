package com.jetta.launcher;

import android.accessibilityservice.AccessibilityService;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Erişilebilirlik servisi ("Jetta tuşlar"). Uygulama sistem uygulaması olmadığı için
 * geri / son uygulamalar / ana ekran hareketlerini ancak bu servisle yapabilir.
 * Öğretilmiş direksiyon tuşlarını da her uygulamanın içindeyken yakalar.
 */
public class KeyService extends AccessibilityService {
    private static KeyService instance;
    /** Ayarlar'daki "tuş öğret" penceresi açıkken basılan tuş buraya gider. */
    static volatile KeyLearner learner;

    interface KeyLearner { void onKey(int keyCode); }

    static boolean enabled() { return instance != null; }

    static boolean global(int action) {
        return instance != null && instance.performGlobalAction(action);
    }

    @Override protected void onServiceConnected() { instance = this; }

    @Override public boolean onUnbind(android.content.Intent i) { instance = null; return super.onUnbind(i); }

    @Override public void onDestroy() { instance = null; super.onDestroy(); }

    @Override protected boolean onKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        KeyLearner l = learner;
        if (l != null) {
            if (e.getAction() == KeyEvent.ACTION_UP) l.onKey(k);
            return true;
        }
        if (Actions.keyMap(this).contains(String.valueOf(k))) {
            if (e.getAction() == KeyEvent.ACTION_UP) Actions.handleKey(this, k);
            return true;
        }
        return false;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {}

    @Override public void onInterrupt() {}
}
