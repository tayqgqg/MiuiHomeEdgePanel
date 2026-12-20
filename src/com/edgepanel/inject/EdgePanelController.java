package com.edgepanel.inject;

import android.app.ActivityManager;
import android.app.ActivityOptions;
import android.content.ComponentCallbacks;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Log;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Mengatur handle tepi, panel melengkung, jendela setelan, dan pemilih app. */
final class EdgePanelController {
    private static final String TAG = "EdgePanel";
    private static final int MAX_APPS = 8;
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private static EdgePanelController inst;

    static synchronized EdgePanelController peek() { return inst; }

    static synchronized EdgePanelController get(Context c) {
        if (inst == null) inst = new EdgePanelController(c);
        return inst;
    }

    private final Context app;
    private final WindowManager wm;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final SharedPreferences sp;
    private final PackageManager pm;
    private final float density;

    private boolean started;
    private boolean curRight = true;
    private int fingerOff = Integer.MIN_VALUE;
    private float gAnchorX, gAnchorY;
    private boolean gSideRight, gTriggered, gConsume;
    private final Runnable holdRun = new Runnable() {
        @Override public void run() { onHold(); }
    };
    private ArcPanelView panel;
    private WindowManager.LayoutParams panelLp;
    private View settings;
    private WindowManager.LayoutParams settingsLp;
    private View picker;

    private EdgePanelController(Context c) {
        app = c;
        wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        sp = c.getSharedPreferences("edge_panel_prefs", Context.MODE_PRIVATE);
        pm = c.getPackageManager();
        density = c.getResources().getDisplayMetrics().density;
    }

    // ---------- util ----------
    private int dp(float v) { return Math.round(v * density); }
    private Context ui() { return new ContextThemeWrapper(app, android.R.style.Theme_DeviceDefault); }
    private int gapDp() { return sp.getInt("gap", 8); }
    private int vPct() { return sp.getInt("v", 50); }
    private int iconDp() { return sp.getInt("icon", 44); }
    private boolean right() { return curRight; }
    private boolean enabled() { return sp.getBoolean("enabled", true); }
    private int holdMs() { return sp.getInt("hold", 350); }
    private int sideGravity(boolean r) { return r ? Gravity.RIGHT : Gravity.LEFT; }

    private int vOffsetPx(int panelH) {
        int sh = app.getResources().getDisplayMetrics().heightPixels;
        int y = (sp.getBoolean("follow", true) && fingerOff != Integer.MIN_VALUE)
                ? fingerOff : (int) ((vPct() - 50) / 100f * sh);
        int lim = Math.max(0, (sh - panelH) / 2);
        return Math.max(-lim, Math.min(lim, y));
    }

    private void removeQuiet(View v) {
        if (v == null) return;
        try { wm.removeViewImmediate(v); } catch (Throwable ignored) { }
    }

    private WindowManager.LayoutParams baseLp(int w, int hgt, int flags) {
        return new WindowManager.LayoutParams(w, hgt,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT);
    }

    // ---------- start ----------
    void start() {
        if (started) return;
        started = true;
        app.registerComponentCallbacks(new ComponentCallbacks() {
            @Override public void onConfigurationChanged(Configuration c) {
                h.post(new Runnable() { @Override public void run() { closePanelNow(); } });
            }
            @Override public void onLowMemory() { }
        });
    }

    // ---------- pemicu: tahan gesture back ----------
    /** Dipanggil dari GesturesBackController.onPointerEvent untuk setiap sentuhan di tepi layar. */
    void onBackEvent(MotionEvent e) {
        try {
            if (!enabled()) {
                gConsume = false;
                return;
            }
            float rx = e.getRawX();
            float ry = e.getRawY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    h.removeCallbacks(holdRun);
                    gTriggered = false;
                    gConsume = false;
                    gAnchorX = rx;
                    gAnchorY = ry;
                    gSideRight = rx > app.getResources().getDisplayMetrics().widthPixels / 2f;
                    h.postDelayed(holdRun, holdMs());
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (gTriggered) {
                        if (panel != null) panel.highlight(panel.hitScreen(rx, ry));
                    } else if (Math.hypot(rx - gAnchorX, ry - gAnchorY) > dp(12)) {
                        gAnchorX = rx;
                        gAnchorY = ry;
                        h.removeCallbacks(holdRun);
                        h.postDelayed(holdRun, holdMs());
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    h.removeCallbacks(holdRun);
                    if (gTriggered && panel != null) {
                        int idx = e.getActionMasked() == MotionEvent.ACTION_UP ? panel.hitScreen(rx, ry) : -1;
                        panel.highlight(-1);
                        if (idx >= 0) panel.fire(idx);
                    }
                    break;
                default:
                    break;
            }
        } catch (Throwable t) {
            Log.e(TAG, "onBackEvent", t);
        }
    }

    /** Dipanggil dari toggle di setelan Home screen. */
    void onEnabledChanged(boolean on) {
        if (on) return;
        h.removeCallbacks(holdRun);
        gTriggered = false;
        gConsume = false;
        closePanelNow();
    }

    /** True kalau tahan tadi sudah membuka panel, jadi aksi back harus dibatalkan. */
    boolean consumeBack() { return gConsume; }

    private void onHold() {
        try {
            if (gTriggered || panel != null) return;
            if (!Settings.canDrawOverlays(app)) {
                Log.w(TAG, "izin overlay belum aktif");
                return;
            }
            gTriggered = true;
            gConsume = true;
            curRight = gSideRight;
            fingerOff = (int) (gAnchorY - app.getResources().getDisplayMetrics().heightPixels / 2f);
            try {
                Vibrator vb = (Vibrator) app.getSystemService(Context.VIBRATOR_SERVICE);
                if (vb != null) vb.vibrate(25);
            } catch (Throwable ignored) { }
            openPanel();
        } catch (Throwable t) {
            Log.e(TAG, "onHold", t);
        }
    }

    // ---------- panel ----------
    private void openPanel() {
        if (panel != null) return;
        try {
            List<ArcPanelView.Item> items = loadItems();
            final boolean r = right();
            ArcPanelView v = new ArcPanelView(app, items, dp(iconDp()), r, new ArcPanelView.Listener() {
                @Override public void onItem(ArcPanelView.Item it) {
                    closePanel();
                    launch(it);
                }
                @Override public void onSettings() { openSettings(); }
                @Override public void onOutside() {
                    if (settings == null && picker == null) closePanel();
                }
            });
            WindowManager.LayoutParams lp = baseLp(v.contentW(), v.contentH(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH);
            lp.gravity = sideGravity(r) | Gravity.CENTER_VERTICAL;
            lp.x = dp(gapDp());
            lp.y = vOffsetPx(v.contentH());
            v.setAlpha(0f);
            v.setTranslationX((r ? 1 : -1) * dp(40));
            wm.addView(v, lp);
            v.animate().alpha(1f).translationX(0f).setDuration(180).start();
            panel = v;
            panelLp = lp;
        } catch (Throwable t) {
            Log.e(TAG, "openPanel", t);
        }
    }

    private void closePanel() {
        final ArcPanelView v = panel;
        if (v == null) return;
        panel = null;
        panelLp = null;
        closeSettings();
        closePicker();
        final int dir = right() ? 1 : -1;
        v.animate().alpha(0f).translationX(dir * dp(40)).setDuration(140)
                .withEndAction(new Runnable() { @Override public void run() { removeQuiet(v); } }).start();
    }

    private void closePanelNow() {
        removeQuiet(panel);
        panel = null;
        panelLp = null;
        closeSettings();
        closePicker();
    }

    private void relayoutPanel() {
        if (panel == null || panelLp == null) return;
        panelLp.x = dp(gapDp());
        panelLp.y = vOffsetPx(panel.contentH());
        try { wm.updateViewLayout(panel, panelLp); } catch (Throwable ignored) { }
    }

    private void reopenPanel() {
        removeQuiet(panel);
        panel = null;
        panelLp = null;
        openPanel();
    }

    // ---------- daftar app ----------
    private List<String> defaultKeys() {
        List<String> out = new ArrayList<String>();
        List<Intent> cands = new ArrayList<Intent>();
        cands.add(new Intent(Intent.ACTION_DIAL));
        cands.add(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));
        cands.add(new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")));
        cands.add(new Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com")));
        cands.add(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY));
        cands.add(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC));
        for (Intent i : cands) {
            Intent q = i.getSelector() != null ? i.getSelector() : i;
            List<ResolveInfo> l = pm.queryIntentActivities(q, 0);
            for (ResolveInfo ri : l) {
                if (ri.activityInfo == null || "android".equals(ri.activityInfo.packageName)) continue;
                String k = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name).flattenToString();
                if (!out.contains(k)) out.add(k);
                break;
            }
        }
        return out;
    }

    private List<String> currentKeys() {
        String saved = sp.getString("apps", null);
        if (saved == null) return defaultKeys();
        List<String> out = new ArrayList<String>();
        for (String s : saved.split(",")) if (s.length() > 0) out.add(s);
        return out;
    }

    private boolean useRecents() { return sp.getBoolean("recents", true); }
    private boolean hideCurrent() { return sp.getBoolean("hide_current", true); }

    private ArcPanelView.Item makeItem(ComponentName cn, Intent intent, int taskId) {
        try {
            ArcPanelView.Item it = new ArcPanelView.Item();
            it.key = cn.flattenToString();
            try {
                ActivityInfo ai = pm.getActivityInfo(cn, 0);
                it.label = ai.loadLabel(pm);
                it.icon = ai.loadIcon(pm);
            } catch (PackageManager.NameNotFoundException e) {
                it.label = cn.getPackageName();
                it.icon = pm.getApplicationIcon(cn.getPackageName());
            }
            it.intent = intent;
            it.taskId = taskId;
            return it;
        } catch (Throwable t) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private List<ActivityManager.RecentTaskInfo> recentTasks() {
        try {
            Class<?> c = Class.forName("com.android.systemui.shared.recents.system.ActivityManagerWrapper");
            Object inst = c.getMethod("getInstance").invoke(null);
            Object r = c.getMethod("getRecentTasks").invoke(inst);
            if (r != null) return (List<ActivityManager.RecentTaskInfo>) r;
        } catch (Throwable t) {
            Log.w(TAG, "getRecentTasks wrapper gagal, pakai ActivityManager", t);
        }
        try {
            ActivityManager am = (ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
            return am.getRecentTasks(20, 0);
        } catch (Throwable t) {
            Log.e(TAG, "getRecentTasks", t);
            return new ArrayList<ActivityManager.RecentTaskInfo>();
        }
    }

    /** Nama field id task beda antar versi Android, jadi dibaca lewat refleksi. */
    private static int taskIdOf(ActivityManager.RecentTaskInfo ti) {
        String[] names = { "taskId", "persistentId", "id" };
        for (String n : names) {
            try {
                int v = ti.getClass().getField(n).getInt(ti);
                if (v >= 0) return v;
            } catch (Throwable ignored) { }
        }
        return -1;
    }

    /** Daftar sama dengan recent apps: terbaru dulu, satu per app, tanpa launcher. */
    private List<ArcPanelView.Item> loadRecentItems() {
        List<ArcPanelView.Item> items = new ArrayList<ArcPanelView.Item>();
        List<ActivityManager.RecentTaskInfo> tasks = recentTasks();
        Set<String> seen = new LinkedHashSet<String>();
        boolean first = true;
        for (ActivityManager.RecentTaskInfo ti : tasks) {
            Intent bi = ti.baseIntent;
            ComponentName cn = ti.origActivity != null ? ti.origActivity
                    : (bi != null ? bi.getComponent() : null);
            if (cn == null) continue;
            String pkg = cn.getPackageName();
            boolean isHome = pkg.equals(app.getPackageName());
            if (first) {
                first = false;
                // task teratas = app yang sedang dibuka (kecuali sedang di home)
                if (!isHome && hideCurrent()) { seen.add(pkg); continue; }
            }
            if (isHome || !seen.add(pkg)) continue;
            Intent in = bi != null ? new Intent(bi) : new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn);
            in.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            ArcPanelView.Item it = makeItem(cn, in, taskIdOf(ti));
            if (it != null) items.add(it);
            if (items.size() >= MAX_APPS) break;
        }
        return items;
    }

    private List<ArcPanelView.Item> loadPickedItems() {
        List<ArcPanelView.Item> items = new ArrayList<ArcPanelView.Item>();
        for (String k : currentKeys()) {
            ComponentName cn = ComponentName.unflattenFromString(k);
            if (cn == null) continue;
            Intent in = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(cn)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            ArcPanelView.Item it = makeItem(cn, in, -1);
            if (it != null) items.add(it);
            if (items.size() >= MAX_APPS) break;
        }
        return items;
    }

    private List<ArcPanelView.Item> loadItems() {
        return useRecents() ? loadRecentItems() : loadPickedItems();
    }

    /** Buka app seperti dari recent apps: lanjutkan task yang masih hidup, kalau tidak mulai dari intent. */
    private void launch(ArcPanelView.Item it) {
        if (it.taskId >= 0) {
            try {
                Class<?> c = Class.forName("com.android.systemui.shared.recents.system.ActivityManagerWrapper");
                Object inst = c.getMethod("getInstance").invoke(null);
                Object ok = c.getMethod("startActivityFromRecents", int.class, ActivityOptions.class)
                        .invoke(inst, it.taskId, ActivityOptions.makeBasic());
                if (ok instanceof Boolean && (Boolean) ok) return;
            } catch (Throwable t) {
                Log.w(TAG, "startActivityFromRecents gagal, pakai intent", t);
            }
        }
        try {
            app.startActivity(it.intent);
        } catch (Throwable t) {
            Toast.makeText(app, "Gagal membuka app", Toast.LENGTH_SHORT).show();
        }
    }

    // ---------- setelan ----------
    private interface IntCb { void on(int value, boolean done); }

    private TextView label(String t, float sp, int color) {
        TextView tv = new TextView(ui());
        tv.setText(t);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        return tv;
    }

    private void addSeek(LinearLayout root, final String name, final int min, int max, int cur, final IntCb cb) {
        final TextView tv = label(name + ": " + cur, 13, 0xFFFFFFFF);
        tv.setPadding(0, dp(8), 0, 0);
        root.addView(tv);
        SeekBar sb = new SeekBar(ui());
        sb.setMax(max - min);
        sb.setProgress(cur - min);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (!user) return;
                tv.setText(name + ": " + (p + min));
                cb.on(p + min, false);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { cb.on(s.getProgress() + min, true); }
        });
        root.addView(sb, new LinearLayout.LayoutParams(MATCH, WRAP));
    }

    private GradientDrawable card() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xF2202028);
        g.setCornerRadius(dp(20));
        return g;
    }

    private void openSettings() {
        if (settings != null) return;
        try {
            LinearLayout root = new LinearLayout(ui());
            root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(dp(16), dp(14), dp(16), dp(14));
            TextView title = label("Panel Tepi", 17, 0xFFFFFFFF);
            root.addView(title);

            Switch rs = new Switch(ui());
            rs.setText("Isi panel = recent apps");
            rs.setTextColor(0xFFFFFFFF);
            rs.setChecked(useRecents());
            rs.setPadding(0, dp(8), 0, dp(4));
            rs.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                    sp.edit().putBoolean("recents", on).apply();
                    reopenPanel();
                }
            });
            root.addView(rs);

            Switch hc = new Switch(ui());
            hc.setText("Sembunyikan app yang sedang dibuka");
            hc.setTextColor(0xFFFFFFFF);
            hc.setChecked(hideCurrent());
            hc.setPadding(0, dp(4), 0, dp(4));
            hc.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                    sp.edit().putBoolean("hide_current", on).apply();
                    reopenPanel();
                }
            });
            root.addView(hc);

            addSeek(root, "Jarak panel tepi", 0, 100, gapDp(), new IntCb() {
                @Override public void on(int v, boolean done) {
                    sp.edit().putInt("gap", v).apply();
                    relayoutPanel();
                }
            });
            addSeek(root, "Posisi vertikal", 0, 100, vPct(), new IntCb() {
                @Override public void on(int v, boolean done) {
                    sp.edit().putInt("v", v).putBoolean("follow", false).apply();
                    relayoutPanel();
                }
            });
            addSeek(root, "Ukuran ikon", 32, 64, iconDp(), new IntCb() {
                @Override public void on(int v, boolean done) {
                    sp.edit().putInt("icon", v).apply();
                    if (done) reopenPanel();
                }
            });

            addSeek(root, "Waktu tahan (ms)", 200, 800, holdMs(), new IntCb() {
                @Override public void on(int v, boolean done) {
                    sp.edit().putInt("hold", v).apply();
                }
            });

            Switch sw = new Switch(ui());
            sw.setText("Muncul di posisi jari");
            sw.setTextColor(0xFFFFFFFF);
            sw.setChecked(sp.getBoolean("follow", true));
            sw.setPadding(0, dp(10), 0, dp(6));
            sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                    sp.edit().putBoolean("follow", on).apply();
                    relayoutPanel();
                }
            });
            root.addView(sw);

            Button pick = new Button(ui());
            pick.setText("Pilih aplikasi (mode manual)");
            pick.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openPicker(); }
            });
            root.addView(pick, new LinearLayout.LayoutParams(MATCH, WRAP));

            Button done = new Button(ui());
            done.setText("Selesai");
            done.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { closePanel(); }
            });
            root.addView(done, new LinearLayout.LayoutParams(MATCH, WRAP));

            ScrollView sv = new ScrollView(ui());
            sv.setBackground(card());
            sv.addView(root, new ViewGroup.LayoutParams(MATCH, WRAP));
            int shh = app.getResources().getDisplayMetrics().heightPixels;
            WindowManager.LayoutParams lp = baseLp(dp(300), (int) (shh * 0.8f),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
            lp.gravity = sideGravity(!right()) | Gravity.CENTER_VERTICAL;
            lp.x = dp(12);
            wm.addView(sv, lp);
            settings = sv;
            settingsLp = lp;
        } catch (Throwable t) {
            Log.e(TAG, "openSettings", t);
        }
    }

    private void closeSettings() {
        removeQuiet(settings);
        settings = null;
        settingsLp = null;
    }

    // ---------- pemilih app ----------
    private void openPicker() {
        if (picker != null) return;
        try {
            final Set<String> sel = new LinkedHashSet<String>(currentKeys());
            Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> apps = pm.queryIntentActivities(q, 0);
            Collections.sort(apps, new Comparator<ResolveInfo>() {
                @Override public int compare(ResolveInfo a, ResolveInfo b) {
                    return a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString());
                }
            });

            LinearLayout root = new LinearLayout(ui());
            root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(dp(14), dp(12), dp(14), dp(12));
            root.setBackground(card());
            root.addView(label("Pilih aplikasi (maks " + MAX_APPS + ")", 16, 0xFFFFFFFF));

            ScrollView sv = new ScrollView(ui());
            LinearLayout list = new LinearLayout(ui());
            list.setOrientation(LinearLayout.VERTICAL);
            sv.addView(list, new ViewGroup.LayoutParams(MATCH, WRAP));
            root.addView(sv, new LinearLayout.LayoutParams(MATCH, 0, 1f));

            for (ResolveInfo ri : apps) {
                if (ri.activityInfo == null) continue;
                final String key = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name).flattenToString();
                final CheckBox cb = new CheckBox(ui());
                cb.setText(ri.loadLabel(pm));
                cb.setTextColor(0xFFFFFFFF);
                Drawable ic = ri.loadIcon(pm);
                ic.setBounds(0, 0, dp(32), dp(32));
                cb.setCompoundDrawables(ic, null, null, null);
                cb.setCompoundDrawablePadding(dp(12));
                cb.setChecked(sel.contains(key));
                cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                        if (on) {
                            if (sel.size() >= MAX_APPS && !sel.contains(key)) {
                                b.setChecked(false);
                                Toast.makeText(app, "Maksimal " + MAX_APPS + " aplikasi", Toast.LENGTH_SHORT).show();
                                return;
                            }
                            sel.add(key);
                        } else {
                            sel.remove(key);
                        }
                    }
                });
                list.addView(cb, new LinearLayout.LayoutParams(MATCH, WRAP));
            }

            Button save = new Button(ui());
            save.setText("Simpan");
            save.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    StringBuilder sb = new StringBuilder();
                    for (String s : sel) {
                        if (sb.length() > 0) sb.append(',');
                        sb.append(s);
                    }
                    sp.edit().putString("apps", sb.toString()).apply();
                    closePicker();
                    reopenPanel();
                }
            });
            root.addView(save, new LinearLayout.LayoutParams(MATCH, WRAP));

            int sh = app.getResources().getDisplayMetrics().heightPixels;
            WindowManager.LayoutParams lp = baseLp(dp(320), (int) (sh * 0.7f),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
            lp.gravity = Gravity.CENTER;
            wm.addView(root, lp);
            picker = root;
        } catch (Throwable t) {
            Log.e(TAG, "openPicker", t);
        }
    }

    private void closePicker() {
        removeQuiet(picker);
        picker = null;
    }
}
