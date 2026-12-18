package com.jetta.launcher;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

/** İzin ekranlarını açan kısayollar. */
final class Perms {
    private Perms() {}

    static void overlay(Context c) {
        if (Build.VERSION.SDK_INT < 23) return;
        if (!Actions.start(c, new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + c.getPackageName()))))
            Actions.start(c, new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
    }

    static void listener(Context c) {
        if (!Actions.start(c, new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")))
            Actions.start(c, new Intent(Settings.ACTION_SETTINGS));
    }

    static void accessibility(Context c) {
        if (!Actions.start(c, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
            Actions.start(c, new Intent(Settings.ACTION_SETTINGS));
    }

    static void home(Context c) {
        if (!Actions.start(c, new Intent(Settings.ACTION_HOME_SETTINGS)))
            Actions.start(c, new Intent(Settings.ACTION_SETTINGS));
    }

    static boolean location(Context c) {
        return Build.VERSION.SDK_INT < 23 || c.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }
}
