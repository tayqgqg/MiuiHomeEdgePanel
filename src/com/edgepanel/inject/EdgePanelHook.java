package com.edgepanel.inject;

import android.app.Application;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.MotionEvent;

/** Dipanggil dari Application.onCreate MiuiHome (hasil patch smali). */
public final class EdgePanelHook {
    private static final String TAG = "EdgePanel";
    private static boolean started;

    private EdgePanelHook() {}

    public static void init(Context ctx) {
        try {
            if (started || ctx == null) return;
            // hanya jalan di proses utama launcher
            if (!ctx.getPackageName().equals(Application.getProcessName())) return;
            started = true;
            final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override public void run() {
                    try {
                        EdgePanelController.get(app).start();
                    } catch (Throwable t) {
                        Log.e(TAG, "start gagal", t);
                    }
                }
            }, 3000);
        } catch (Throwable t) {
            Log.e(TAG, "init gagal", t);
        }
    }

    /** Dipanggil dari GesturesBackController.onPointerEvent (hasil patch smali). */
    public static void onBackEvent(MotionEvent e) {
        try {
            if (!started || e == null) return;
            EdgePanelController c = EdgePanelController.peek();
            if (c != null) c.onBackEvent(e);
        } catch (Throwable t) {
            Log.e(TAG, "onBackEvent gagal", t);
        }
    }

    /** True kalau aksi back harus dibatalkan karena panel baru dibuka dengan tahan. */
    public static boolean consumeBack() {
        try {
            EdgePanelController c = EdgePanelController.peek();
            return c != null && c.consumeBack();
        } catch (Throwable t) {
            return false;
        }
    }

    /** Dipanggil dari MiuiHomeSettings.onCreatePreferences (hasil patch smali). */
    public static void addSettings(Object fragment) {
        try {
            EdgePanelSettings.add(fragment);
        } catch (Throwable t) {
            Log.e(TAG, "addSettings gagal", t);
        }
    }
}
