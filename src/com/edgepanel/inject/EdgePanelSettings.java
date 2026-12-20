package com.edgepanel.inject;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Menambahkan toggle "Edge Panel" ke layar setelan Home screen MiuiHome.
 * Memakai refleksi karena androidx.preference tidak ada saat kompilasi.
 */
final class EdgePanelSettings {
    private static final String TAG = "EdgePanel";
    private static final String KEY = "edge_panel_enabled";

    private EdgePanelSettings() {}

    static void add(Object fragment) {
        try {
            final Class<?> prefCls = Class.forName("androidx.preference.Preference");
            Object sibling = fragment.getClass().getMethod("findPreference", CharSequence.class)
                    .invoke(fragment, "remove_cringe_layout");
            if (sibling == null) {
                Log.w(TAG, "setelan: preferensi acuan tidak ditemukan");
                return;
            }
            Context ctx = (Context) prefCls.getMethod("getContext").invoke(sibling);
            Object group = prefCls.getMethod("getParent").invoke(sibling);
            if (ctx == null || group == null) return;
            Class<?> groupCls = Class.forName("androidx.preference.PreferenceGroup");
            if (groupCls.getMethod("findPreference", CharSequence.class).invoke(group, KEY) != null) return;

            final SharedPreferences sp = ctx.getApplicationContext()
                    .getSharedPreferences("edge_panel_prefs", Context.MODE_PRIVATE);

            Class<?> cb = Class.forName("com.miui.home.settings.preference.CheckBoxPreference");
            Object p = cb.getConstructor(Context.class).newInstance(ctx);
            cb.getMethod("setKey", String.class).invoke(p, KEY);
            cb.getMethod("setPersistent", boolean.class).invoke(p, false);
            cb.getMethod("setTitle", CharSequence.class).invoke(p, "Edge Panel");
            cb.getMethod("setSummary", CharSequence.class)
                    .invoke(p, "Tahan gesture back untuk membuka panel recent apps");
            int lay = (Integer) prefCls.getMethod("getLayoutResource").invoke(sibling);
            if (lay != 0) cb.getMethod("setLayoutResource", int.class).invoke(p, lay);
            if (prefCls.getMethod("getIcon").invoke(sibling) != null) {
                int ic = ctx.getResources().getIdentifier("edge_ic", "drawable", ctx.getPackageName());
                if (ic != 0) cb.getMethod("setIcon", int.class).invoke(p, ic);
            }
            cb.getMethod("setOrder", int.class).invoke(p, -100);
            cb.getMethod("setChecked", boolean.class).invoke(p, sp.getBoolean("enabled", true));

            Class<?> li = Class.forName("androidx.preference.Preference$OnPreferenceChangeListener");
            Object listener = Proxy.newProxyInstance(li.getClassLoader(), new Class<?>[] { li },
                    new InvocationHandler() {
                        @Override public Object invoke(Object proxy, Method m, Object[] a) {
                            String n = m.getName();
                            if (n.equals("onPreferenceChange")) {
                                boolean on = a != null && a.length > 1 && Boolean.TRUE.equals(a[1]);
                                sp.edit().putBoolean("enabled", on).apply();
                                EdgePanelController c = EdgePanelController.peek();
                                if (c != null) c.onEnabledChanged(on);
                                return Boolean.TRUE;
                            }
                            if (n.equals("hashCode")) return System.identityHashCode(proxy);
                            if (n.equals("equals")) return a != null && a.length > 0 && proxy == a[0];
                            if (n.equals("toString")) return "EdgePanelToggle";
                            return null;
                        }
                    });
            cb.getMethod("setOnPreferenceChangeListener", li).invoke(p, listener);
            groupCls.getMethod("addPreference", prefCls).invoke(group, p);
        } catch (Throwable t) {
            Log.e(TAG, "setelan: gagal menambah toggle", t);
        }
    }
}
