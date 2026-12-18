package com.jetta.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Tablet gibi uygulama sayfaları: 6 sütun x 3 satır. İlk sırada Jetta'nın kendi ekranları. */
final class AppPages {
    private AppPages() {}

    static final int COLS = 6, ROWS = 3, PER = COLS * ROWS;

    static final class Item {
        String label;
        Drawable icon;
        int iconRes, c1, c2;
        Runnable run;
        ComponentName cn;
    }

    /** Jetta'nın kendi kutucukları. */
    static List<Item> builtIns(final MainActivity a) {
        List<Item> l = new ArrayList<>();
        l.add(own("Jetta Ayarları", R.drawable.ic_gear, 0xFF9CA3AF, 0xFF4B5563, new Runnable() { public void run() { a.startActivity(new Intent(a, SettingsActivity.class)); } }));
        l.add(own("Yolculuk", R.drawable.ic_gauge, 0xFF5EEAD4, 0xFF0F766E, new Runnable() { public void run() { a.startActivity(new Intent(a, StatsActivity.class)); } }));
        l.add(own("Araçlar", R.drawable.ic_tool, 0xFFFFB547, 0xFFE06A00, new Runnable() { public void run() { a.startActivity(new Intent(a, ToolsActivity.class)); } }));
        l.add(own("Saat", R.drawable.ic_clock, 0xFF3A3A44, 0xFF0B0B0F, new Runnable() { public void run() { a.startActivity(new Intent(a, ClockActivity.class)); } }));
        l.add(own("Ekranı kapat", R.drawable.ic_power, 0xFF52525B, 0xFF18181B, new Runnable() { public void run() { Actions.screenOff(a); } }));
        l.add(own("Ekolayzer", R.drawable.ic_sliders, 0xFFD98BFF, 0xFF9333EA, new Runnable() { public void run() { Actions.equalizer(a); } }));
        l.add(own("Radyo", R.drawable.ic_radio, 0xFFFFB547, 0xFFE06A00, new Runnable() { public void run() { AppResolver.launch(a, "radio"); } }));
        l.add(own("Video", R.drawable.ic_video, 0xFF8B8AFF, 0xFF4338CA, new Runnable() { public void run() { AppResolver.launch(a, "video"); } }));
        return l;
    }

    private static Item own(String label, int res, int c1, int c2, Runnable r) {
        Item i = new Item();
        i.label = label; i.iconRes = res; i.c1 = c1; i.c2 = c2; i.run = r;
        return i;
    }

    /** Yüklü uygulamalar, Türkçe alfabeyle. Arka planda çağrılabilir. */
    static List<Item> installed(final Activity a) {
        final PackageManager pm = a.getPackageManager();
        List<ResolveInfo> rs = AppResolver.launchables(a);
        List<Item> out = new ArrayList<>();
        for (ResolveInfo r : rs) {
            Item i = new Item();
            i.label = String.valueOf(r.loadLabel(pm));
            try { i.icon = r.loadIcon(pm); } catch (Throwable e) { i.icon = null; }
            i.cn = new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
            out.add(i);
        }
        final Collator col = Collator.getInstance(new Locale("tr"));
        Collections.sort(out, new Comparator<Item>() {
            @Override public int compare(Item x, Item y) { return col.compare(x.label, y.label); }
        });
        return out;
    }

    static View page(final MainActivity a, List<Item> items, int from) {
        LinearLayout p = new LinearLayout(a);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(Ui.dp(a, 40), Ui.dp(a, 18), Ui.dp(a, 40), Ui.dp(a, 4));
        for (int r = 0; r < ROWS; r++) {
            LinearLayout row = new LinearLayout(a);
            p.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));
            for (int k = 0; k < COLS; k++) {
                int idx = from + r * COLS + k;
                View cell = idx < items.size() ? cell(a, items.get(idx)) : new View(a);
                row.addView(cell, new LinearLayout.LayoutParams(0, -1, 1));
            }
        }
        return p;
    }

    private static View cell(final MainActivity a, final Item it) {
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        t.setClipChildren(false);
        int s = Ui.dp(a, 68);
        FrameLayout box = new FrameLayout(a);
        ImageView iv = new ImageView(a);
        if (it.icon != null) {
            iv.setImageDrawable(it.icon);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        } else {
            iv.setImageDrawable(Ui.icon(a, it.iconRes != 0 ? it.iconRes : R.drawable.ic_grid, 0xFFFFFFFF));
            iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            int pd = Ui.dp(a, 19);
            iv.setPadding(pd, pd, pd, pd);
            iv.setBackground(Ui.tile(a, it.c1, it.c2, 18));
        }
        iv.setElevation(Ui.dp(a, 5));
        box.addView(iv, new FrameLayout.LayoutParams(s, s));
        t.addView(box, new LinearLayout.LayoutParams(s, s));
        TextView l = Ui.text(a, it.label, 13, 0xF2FFFFFF, Ui.medium());
        l.setGravity(Gravity.CENTER);
        l.setShadowLayer(Ui.dp(a, 4), 0, Ui.dp(a, 1), 0x99000000);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(a, 8);
        lp.leftMargin = lp.rightMargin = Ui.dp(a, 4);
        t.addView(l, lp);
        t.setContentDescription(it.label);
        t.setClickable(true);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(90).withEndAction(new Runnable() {
                    @Override public void run() {
                        t.setScaleX(1f); t.setScaleY(1f);
                        if (it.run != null) it.run.run();
                        else Actions.start(a, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(it.cn)
                                .addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
                    }
                }).start();
            }
        });
        if (it.cn != null) t.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { appMenu(a, it); return true; }
        });
        return t;
    }

    private static void appMenu(final MainActivity a, final Item it) {
        final String[] slots = MainActivity.DOCK_KEYS;
        String[] opts = new String[slots.length + 2];
        for (int i = 0; i < slots.length; i++) opts[i] = "Dock'ta " + AppResolver.title(slots[i]) + " yerine koy";
        opts[slots.length] = "Ekolayzer olarak kullan";
        opts[slots.length + 1] = "Uygulama bilgisi";
        new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(it.label)
                .setItems(opts, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        if (w < slots.length) { AppResolver.save(a, slots[w], it.cn); Ui.toast(a, AppResolver.title(slots[w]) + " tuşu artık " + it.label + " açacak"); }
                        else if (w == slots.length) { AppResolver.save(a, "eq", it.cn); Ui.toast(a, "Ekolayzer: " + it.label); }
                        else Actions.start(a, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + it.cn.getPackageName())));
                    }
                }).show();
    }
}
