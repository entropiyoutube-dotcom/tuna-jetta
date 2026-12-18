package com.jetta.launcher;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Sola kaydırınca açılan sayfa: yüklü bütün uygulamalar, alfabetik. */
final class AppDrawer extends LinearLayout {
    private static final class App { String label; ComponentName cn; Drawable icon; }

    private final Activity a;
    private final List<App> apps = new ArrayList<>();
    private final Adapter adapter = new Adapter();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final TextView count;

    AppDrawer(Activity act) {
        super(act);
        a = act;
        setOrientation(VERTICAL);
        setBackground(Ui.glass(act, 26));
        int p = Ui.dp(act, 18);
        setPadding(p, Ui.dp(act, 16), p, Ui.dp(act, 8));

        LinearLayout head = new LinearLayout(act);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = Ui.text(act, "TÜM UYGULAMALAR", 13, 0xFFFFFFFF, Ui.brand(act));
        t.setLetterSpacing(0.3f);
        head.addView(t, new LayoutParams(0, -2, 1));
        count = Ui.text(act, "", 13, 0xA6FFFFFF, Ui.regular());
        head.addView(count);
        addView(head);

        GridView g = new GridView(act);
        g.setColumnWidth(Ui.dp(act, 112));
        g.setNumColumns(GridView.AUTO_FIT);
        g.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        g.setVerticalSpacing(Ui.dp(act, 6));
        g.setSelector(new android.graphics.drawable.ColorDrawable(0));
        g.setAdapter(adapter);
        g.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View v, int pos, long id) {
                App x = apps.get(pos);
                try {
                    a.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(x.cn)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
                } catch (Throwable ignored) {}
            }
        });
        g.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override public boolean onItemLongClick(AdapterView<?> parent, View v, int pos, long id) {
                try {
                    a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + apps.get(pos).cn.getPackageName())));
                } catch (Throwable ignored) {}
                return true;
            }
        });
        LayoutParams glp = new LayoutParams(-1, 0, 1);
        glp.topMargin = Ui.dp(act, 10);
        addView(g, glp);
        reload();
    }

    /** Listeyi arka planda yeniden okur (uygulama yüklenince/silinince de çağrılır). */
    void reload() {
        new Thread(new Runnable() {
            @Override public void run() {
                final PackageManager pm = a.getPackageManager();
                List<ResolveInfo> l = AppResolver.launchables(a);
                final List<App> out = new ArrayList<>();
                for (ResolveInfo r : l) {
                    App x = new App();
                    x.label = String.valueOf(r.loadLabel(pm));
                    x.cn = new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
                    try { x.icon = r.loadIcon(pm); } catch (Throwable e) { x.icon = null; }
                    out.add(x);
                }
                final Collator col = Collator.getInstance(new Locale("tr"));
                Collections.sort(out, new Comparator<App>() {
                    @Override public int compare(App p, App q) { return col.compare(p.label, q.label); }
                });
                main.post(new Runnable() {
                    @Override public void run() {
                        apps.clear();
                        apps.addAll(out);
                        count.setText(out.size() + " uygulama");
                        adapter.notifyDataSetChanged();
                    }
                });
            }
        }).start();
    }

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return apps.size(); }
        @Override public Object getItem(int i) { return apps.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View v, ViewGroup parent) {
            LinearLayout cell = (LinearLayout) v;
            if (cell == null) {
                cell = new LinearLayout(a);
                cell.setOrientation(VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 8));
                ImageView iv = new ImageView(a);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                cell.addView(iv, new LayoutParams(Ui.dp(a, 60), Ui.dp(a, 60)));
                TextView t = Ui.text(a, "", 13, 0xE6FFFFFF, Ui.medium());
                t.setGravity(Gravity.CENTER);
                LayoutParams lp = new LayoutParams(-1, -2);
                lp.topMargin = Ui.dp(a, 8);
                cell.addView(t, lp);
            }
            App x = apps.get(i);
            ((ImageView) cell.getChildAt(0)).setImageDrawable(x.icon);
            ((TextView) cell.getChildAt(1)).setText(x.label);
            cell.setContentDescription(x.label);
            return cell;
        }
    }
}
